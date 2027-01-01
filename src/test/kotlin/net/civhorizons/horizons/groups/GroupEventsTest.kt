package net.civhorizons.horizons.groups

import com.hypixel.hytale.event.EventBus
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.groups.data.GroupEventLog
import net.civhorizons.horizons.groups.data.GroupEventWriteDomain
import net.civhorizons.horizons.groups.data.GroupInviteWriteDomain
import net.civhorizons.horizons.groups.data.GroupRepository
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.data.PlayerGroupSettingsWriteDomain
import net.civhorizons.horizons.groups.event.PlayerJoinGroupEvent
import net.civhorizons.horizons.groups.model.CreateGroupResult
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.groups.model.GroupPermission
import net.civhorizons.horizons.groups.model.PermissionSection
import net.civhorizons.horizons.groups.ui.groupsTranslation
import net.civhorizons.horizons.metrics.testMetrics
import org.junit.jupiter.api.Tag
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Tag("integration")
class GroupEventsTest {

    private val alice = UUID.randomUUID()
    private val bob = UUID.randomUUID()
    private val names = mapOf(alice to "Alice", bob to "Bob")

    private val eventBus = EventBus(false)

    private lateinit var writer: DatabaseWriter
    private lateinit var service: GroupsService
    private lateinit var town: Group

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        service = GroupsService(
            GroupRepository(TestDatabase.dataSource),
            writer.register(GroupWriteDomain),
            writer.register(GroupInviteWriteDomain),
            GroupEventLog(writer.register(GroupEventWriteDomain)),
            writer.register(PlayerGroupSettingsWriteDomain),
            eventBus,
        )
        service.permissions.register(PermissionSection("groups", GroupPermission.entries, ::groupsTranslation))
        town = assertIs<CreateGroupResult.Created>(service.createNewGroup(alice, "Alice", "Town")).group
    }

    private fun subgroup(name: String, parent: Group = town): Group =
        assertIs<CreateGroupResult.Created>(service.createSubgroup(alice, parent.uuid, name)).group

    private fun join(player: UUID, group: Group) {
        group.invites[player] = Group.GroupInviteData(alice, names.getValue(player))
        succeeds(service.acceptInvite(player, names.getValue(player), group.uuid))
    }

    private fun role(name: String) = town.roles.first { it.name == name }.uuid

    private fun succeeds(result: GroupActionResult) = assertEquals<GroupActionResult>(GroupActionResult.Success, result)

    /**
     * What was saved since the founding, in order, as "group kind member previous role > role by actor".
     */
    private fun events(): List<String> {
        assertTrue(writer.flushOnce())
        val events = mutableListOf<String>()
        TestDatabase.dataSource.connection.use { connection ->
            connection.query(
                """
                SELECT g.name, e.kind, e.username, e.previous_role, e.role, e.actor_id
                FROM group_event e JOIN horizons_group g ON g.id = e.group_id
                ORDER BY e.at, g.name
                """.trimIndent(),
            ) { row ->
                val member = row.getString("username")
                    ?.let { " $it ${row.getString("previous_role")} > ${row.getString("role")}" }.orEmpty()
                val actor = names[row.getObject("actor_id", UUID::class.java)]
                events += "${row.getString("name")} ${row.getString("kind")}$member by $actor"
            }
        }
        assertTrue(events.remove("Town JOINED Alice null > Owner by Alice"))
        return events
    }

    @Test
    fun `creating and joining a group each fire an event once the lock is released, and refusals don't`() {
        val fired = mutableListOf<Triple<UUID, UUID, Boolean>>()
        eventBus.registerGlobal(PlayerJoinGroupEvent::class.java) {
            fired += Triple(it.player, it.group.uuid, Thread.holdsLock(it.group.topLevel))
        }

        val city = assertIs<CreateGroupResult.Created>(service.createNewGroup(alice, "Alice", "City")).group
        assertIs<CreateGroupResult.Failed>(service.createNewGroup(alice, "Alice", "City"))
        assertEquals<GroupActionResult>(
            GroupActionResult.Error.NOT_INVITED,
            service.acceptInvite(bob, names.getValue(bob), city.uuid),
        )
        join(bob, city)

        assertEquals(listOf(Triple(alice, city.uuid, false), Triple(bob, city.uuid, false)), fired)
    }

    @Test
    fun `joining, changing role and being removed`() {
        join(bob, town)
        Thread.sleep(2)
        succeeds(service.setMemberRole(alice, town.uuid, bob, role("Admin")))
        Thread.sleep(2)
        succeeds(service.removeMember(alice, town.uuid, bob))

        assertEquals(
            listOf(
                "Town JOINED Bob null > Member by Bob",
                "Town ROLE_CHANGED Bob Member > Admin by Alice",
                "Town REMOVED Bob Admin > null by Alice",
            ),
            events(),
        )
    }

    @Test
    fun `leaving also ends memberships on subgroups`() {
        val farm = subgroup("Farm")
        join(bob, town)
        succeeds(service.setMemberRole(alice, farm.uuid, bob, role("Admin")))
        assertEquals(2, events().size)
        succeeds(service.leaveGroup(bob, town.uuid))

        assertEquals(
            setOf("Town LEFT Bob Member > null by Bob", "Farm LEFT Bob Admin > null by Bob"),
            events().drop(2).toSet(),
        )
    }

    @Test
    fun `a role on a subgroup changes from the one a parent grants, and back`() {
        val farm = subgroup("Farm")
        join(bob, town)
        Thread.sleep(2)
        succeeds(service.setMemberRole(alice, farm.uuid, bob, role("Admin")))
        Thread.sleep(2)
        succeeds(service.setMemberRole(alice, farm.uuid, bob, role("Member")))

        assertEquals(
            listOf(
                "Farm ROLE_CHANGED Bob Member > Admin by Alice",
                "Farm ROLE_CHANGED Bob Admin > Member by Alice",
            ),
            events().drop(1),
        )
    }

    /**
     * The groups Bob has a membership of his own on, going by his last event on each.
     */
    private fun recordedMemberships(): Set<String> {
        assertTrue(writer.flushOnce())
        val groups = mutableSetOf<String>()
        TestDatabase.dataSource.connection.use { connection ->
            connection.query(
                """
                SELECT DISTINCT ON (e.group_id) g.name, e.is_member
                FROM group_event e JOIN horizons_group g ON g.id = e.group_id
                WHERE e.username = 'Bob' ORDER BY e.group_id, e.at DESC
                """.trimIndent(),
            ) { row -> if (row.getBoolean("is_member")) groups += row.getString("name") }
        }
        return groups
    }

    @Test
    fun `a membership that a role change ends isn't left open`() {
        val farm = subgroup("Farm")
        join(bob, town)
        succeeds(service.setMemberRole(alice, farm.uuid, bob, role("Admin")))
        assertEquals(setOf("Town", "Farm"), recordedMemberships())
        Thread.sleep(2)
        succeeds(service.setMemberRole(alice, farm.uuid, bob, role("Member")))
        assertEquals(setOf("Town"), recordedMemberships())
        Thread.sleep(2)
        succeeds(service.leaveGroup(bob, town.uuid))

        assertEquals(emptySet(), recordedMemberships())
    }

    @Test
    fun `a membership that a role change starts outlasts the parent's`() {
        val farm = subgroup("Farm")
        join(bob, town)
        succeeds(service.setMemberRole(alice, farm.uuid, bob, role("Admin")))
        Thread.sleep(2)
        succeeds(service.removeMember(alice, town.uuid, bob))

        assertTrue(farm.isDirectMember(bob))
        assertEquals(setOf("Farm"), recordedMemberships())
    }

    @Test
    fun `joining a parent replaces the membership on its subgroup`() {
        join(bob, subgroup("Farm"))
        join(bob, town)

        assertEquals(
            setOf(
                "Farm JOINED Bob null > Member by Bob",
                "Town JOINED Bob null > Member by Bob",
                "Farm SUPERSEDED Bob Member > null by Bob",
            ),
            events().toSet(),
        )
    }

    @Test
    fun `a promotion on a parent replaces the membership on its subgroup`() {
        val farm = subgroup("Farm")
        join(bob, town)
        succeeds(service.setMemberRole(alice, farm.uuid, bob, role("Admin")))
        assertEquals(2, events().size)
        succeeds(service.setMemberRole(alice, town.uuid, bob, role("Admin")))

        assertEquals(
            setOf("Town ROLE_CHANGED Bob Member > Admin by Alice", "Farm SUPERSEDED Bob Admin > null by Alice"),
            events().drop(2).toSet(),
        )
        assertEquals(setOf("Town"), recordedMemberships())
    }

    @Test
    fun `deleting a role ends the membership on a subgroup that then adds nothing`() {
        val farm = subgroup("Farm")
        succeeds(town.createRole(alice, "Guard"))
        join(bob, town)
        succeeds(service.setMemberRole(alice, farm.uuid, bob, role("Guard")))
        assertEquals(2, events().size)
        Thread.sleep(2)
        succeeds(service.deleteRole(alice, town.uuid, role("Guard")))

        assertEquals(listOf("Farm ROLE_CHANGED Bob Guard > Member by Alice"), events().drop(2))
        assertEquals(setOf("Town"), recordedMemberships())
    }

    @Test
    fun `moving a group replaces memberships its new parent grants`() {
        val farm = subgroup("Farm")
        val barn = subgroup("Barn")
        join(bob, farm)
        join(bob, barn)
        assertEquals(2, events().size)
        succeeds(service.moveGroup(alice, barn.uuid, farm.uuid))

        assertEquals(listOf("Barn SUPERSEDED Bob Member > null by Alice"), events().drop(2))
    }

    @Test
    fun `deleting a role moves its members across the tree`() {
        val farm = subgroup("Farm")
        join(bob, farm)
        succeeds(service.setMemberRole(alice, farm.uuid, bob, role("Admin")))
        assertEquals(2, events().size)
        succeeds(service.deleteRole(alice, town.uuid, role("Admin")))

        assertEquals(listOf("Farm ROLE_CHANGED Bob Admin > Member by Alice"), events().drop(2))
    }

    @Test
    fun `deleting a group records its subgroups too`() {
        subgroup("Farm")
        succeeds(service.deleteGroup(alice, town.uuid))

        assertEquals(setOf("Town DELETED by Alice", "Farm DELETED by Alice"), events().toSet())
    }

    @Test
    fun `a refused change records nothing`() {
        join(bob, town)
        assertIs<GroupActionResult.Error>(service.removeMember(bob, town.uuid, alice))
        assertIs<GroupActionResult.Error>(service.setMemberRole(bob, town.uuid, alice, role("Member")))
        assertIs<GroupActionResult.Error>(service.leaveGroup(alice, town.uuid))
        assertIs<GroupActionResult.Error>(service.deleteGroup(bob, town.uuid))

        assertEquals(1, events().size)
    }
}
