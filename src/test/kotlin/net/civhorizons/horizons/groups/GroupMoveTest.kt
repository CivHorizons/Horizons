package net.civhorizons.horizons.groups

import com.hypixel.hytale.event.EventBus
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.groups.data.GroupEventLog
import net.civhorizons.horizons.groups.data.GroupEventWriteDomain
import net.civhorizons.horizons.groups.data.GroupInviteWriteDomain
import net.civhorizons.horizons.groups.data.GroupRepository
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.data.PlayerGroupSettingsWriteDomain
import net.civhorizons.horizons.groups.model.CreateGroupResult
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupInviteData
import net.civhorizons.horizons.groups.model.Group.GroupMembershipData
import net.civhorizons.horizons.groups.model.Group.GroupRole
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.groups.model.GroupPermission
import net.civhorizons.horizons.groups.model.MovePreview
import net.civhorizons.horizons.metrics.testMetrics
import org.junit.jupiter.api.Tag
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Moving groups within their tree: who may, and what happens to their members and names.
 */
@Tag("integration")
class GroupMoveTest {

    private val alice = UUID.randomUUID()
    private val bob = UUID.randomUUID()
    private val carol = UUID.randomUUID()

    private lateinit var writer: DatabaseWriter
    private lateinit var service: GroupsService

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        service = serviceOn(writer)
    }

    private fun serviceOn(writer: DatabaseWriter) = GroupsService(
        GroupRepository(TestDatabase.dataSource),
        writer.register(GroupWriteDomain),
        writer.register(GroupInviteWriteDomain),
        GroupEventLog(writer.register(GroupEventWriteDomain)),
        writer.register(PlayerGroupSettingsWriteDomain),
        EventBus(false),
    )

    /**
     * Save everything, then load it into a fresh service.
     */
    private fun saveAndReload(): GroupsService {
        assertTrue(writer.flushOnce())
        return serviceOn(DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere))
            .also { it.load() }
    }

    private fun top(name: String, owner: UUID = alice): Group =
        assertIs<CreateGroupResult.Created>(service.addGroup(defaultGroup(name, owner, "Owner"))).group

    private fun sub(parent: Group, name: String): Group =
        assertIs<CreateGroupResult.Created>(service.addGroup(Group(name = name, parent = parent.uuid))).group

    private fun Group.role(name: String): GroupRole = roles.first { it.name == name }

    private fun Group.add(player: UUID, role: String) {
        membership[player] = GroupMembershipData(roles = setOf(role(role).uuid), username = "Player")
    }

    private fun Group.addRole(name: String, vararg permissions: GroupPermission) {
        val role = GroupRole(name = name, permissions = permissions.map { it.name }.toSet())
        roles = roles.toMutableList().apply { add(lastIndex, role) }.toTypedArray()
    }

    private fun move(actor: UUID, group: Group, destination: Group) =
        service.moveGroup(actor, group.uuid, destination.uuid)

    private fun assertMoved(actor: UUID, group: Group, destination: Group) =
        assertEquals(GroupActionResult.Success, move(actor, group, destination))

    @Test
    fun `within a tree, members keep their roles and inherit from the new parent instead`() {
        val icenia = top("Icenia")
        val roads = sub(icenia, "Roads")
        val keep = sub(icenia, "Keep")
        val vault = sub(roads, "Vault")
        roads.add(bob, "Admin")
        keep.add(carol, "Member")
        val dave = UUID.randomUUID()
        vault.add(dave, "Admin")

        assertMoved(alice, vault, keep)

        assertEquals("Icenia/Keep/Vault", vault.path)
        assertSame(vault, service.findByPath("icenia/keep/vault"))
        assertNull(service.findByPath("Icenia/Roads/Vault"))
        assertFalse(vault.isMember(bob))
        assertEquals("Member", vault.roleOf(carol)?.name)
        assertEquals("Admin", vault.roleOf(dave)?.name)

        val loaded = saveAndReload().findByPath("Icenia/Keep/Vault")
        assertEquals(vault.uuid, loaded?.uuid)
        assertEquals("Admin", loaded?.roleOf(dave)?.name)
    }

    @Test
    fun `only an Owner of the top-level group can move a group`() {
        val icenia = top("Icenia")
        icenia.addRole("Builder", GroupPermission.MANAGE_SUBGROUPS)
        val roads = sub(icenia, "Roads")
        val vault = sub(icenia, "Vault")
        val doors = sub(vault, "Doors")
        icenia.add(bob, "Builder")
        roads.add(bob, "Owner")
        vault.add(bob, "Owner")

        assertEquals(GroupActionResult.Error.NO_PERMISSION, move(bob, doors, roads))
        assertTrue(service.moveDestinations(bob, doors).isEmpty())
        assertEquals(setOf(icenia, roads), service.moveDestinations(alice, doors).toSet())
        assertMoved(alice, doors, roads)
    }

    @Test
    fun `a group can't leave its top-level group, or be moved below another`() {
        val icenia = top("Icenia")
        val vault = sub(icenia, "Vault")
        val pavia = top("Pavia")
        val roads = sub(pavia, "Roads")

        assertEquals(GroupActionResult.Error.OTHER_TOP_LEVEL, move(alice, vault, roads))
        assertEquals(GroupActionResult.Error.OTHER_TOP_LEVEL, move(alice, icenia, pavia))
        assertTrue(service.moveDestinations(alice, vault).isEmpty())
        // Not a member, so it's as good as gone
        assertEquals(GroupActionResult.Error.NOT_FOUND, move(alice, vault, top("Carson", owner = bob)))
    }

    @Test
    fun `moves that would break the tree are refused`() {
        val icenia = top("Icenia")
        val vault = sub(icenia, "Vault")
        val doors = sub(vault, "Doors")
        val roads = sub(icenia, "Roads")

        assertEquals(GroupActionResult.Error.ALREADY_THERE, move(alice, vault, icenia))
        assertEquals(GroupActionResult.Error.MOVED_INTO_ITSELF, move(alice, vault, vault))
        assertEquals(GroupActionResult.Error.MOVED_INTO_ITSELF, move(alice, vault, doors))
        assertEquals(GroupActionResult.Error.MOVED_INTO_ITSELF, move(alice, icenia, doors))
        assertEquals(GroupActionResult.Error.TOO_DEEP, move(alice, vault, roads))
        sub(roads, "doors")
        assertEquals(GroupActionResult.Error.NAME_TAKEN, move(alice, doors, roads))
        assertEquals("Icenia/Vault/Doors", doors.path)
        assertSame(doors, service.findByPath("Icenia/Vault/Doors"))
    }

    @Test
    fun `subgroups move along, and deleted ones don't count towards the depth`() {
        val icenia = top("Icenia")
        val roads = sub(icenia, "Roads")
        val keep = sub(icenia, "Keep")
        val vault = sub(icenia, "Vault")
        val doors = sub(vault, "Doors")
        doors.add(bob, "Admin")
        val hall = sub(keep, "Hall")

        assertMoved(alice, hall, icenia)
        assertEquals("Icenia/Hall", hall.path)
        assertEquals(GroupActionResult.Error.TOO_DEEP, move(alice, vault, roads))
        assertEquals(GroupActionResult.Success, service.deleteGroup(alice, doors.uuid))
        assertMoved(alice, vault, roads)

        assertEquals("Admin", saveAndReload().getGroup(doors.uuid)?.roleOf(bob)?.name)
    }

    @Test
    fun `groups that swap names in the same save are both kept`() {
        val icenia = top("Icenia")
        val roads = sub(icenia, "Roads")
        val keep = sub(icenia, "Keep")
        val first = sub(keep, "Vault")
        val second = sub(roads, "Vault")
        assertTrue(writer.flushOnce())

        assertMoved(alice, first, icenia)
        assertMoved(alice, second, keep)
        assertMoved(alice, first, roads)

        val loaded = saveAndReload()
        assertEquals(first.uuid, loaded.findByPath("Icenia/Roads/Vault")?.uuid)
        assertEquals(second.uuid, loaded.findByPath("Icenia/Keep/Vault")?.uuid)
    }

    @Test
    fun `a group can take the name of one deleted in the same save`() {
        val icenia = top("Icenia")
        val roads = sub(icenia, "Roads")
        val keep = sub(icenia, "Keep")
        val moved = sub(roads, "Vault")
        val deleted = sub(keep, "Vault")
        assertTrue(writer.flushOnce())

        assertEquals(GroupActionResult.Error.NAME_TAKEN, move(alice, moved, keep))
        assertEquals(GroupActionResult.Success, service.deleteGroup(alice, deleted.uuid))
        assertMoved(alice, moved, keep)

        val loaded = saveAndReload()
        assertEquals(moved.uuid, loaded.findByPath("Icenia/Keep/Vault")?.uuid)
        val stillDeleted = loaded.getGroup(deleted.uuid)
        assertEquals(true, stillDeleted?.deleted)
        assertEquals("Icenia/Keep/Vault", stillDeleted?.path)
    }

    @Test
    fun `memberships and invites the new parent covers are dropped`() {
        val icenia = top("Icenia")
        val keep = sub(icenia, "Keep")
        val vault = sub(icenia, "Vault")
        keep.add(bob, "Admin")
        keep.add(carol, "Member")
        vault.add(bob, "Member")
        vault.add(carol, "Admin")
        val dave = UUID.randomUUID()
        keep.add(dave, "Member")
        vault.invites[dave] = GroupInviteData(alice, "Dave")

        assertMoved(alice, vault, keep)

        assertFalse(vault.isDirectMember(bob))
        assertEquals("Admin", vault.roleOf(bob)?.name)
        assertEquals("Admin", vault.roleOf(carol)?.name)
        assertTrue(vault.invites.isEmpty())
        assertEquals(setOf(carol), saveAndReload().getGroup(vault.uuid)?.membership?.keys?.toSet())
    }

    @Test
    fun `a player hidden by a parent's setting stays hidden once the group leaves it`() {
        val icenia = top("Icenia")
        val keep = sub(icenia, "Keep")
        val vault = sub(keep, "Vault")
        keep.add(bob, "Member")
        vault.add(bob, "Admin")
        vault.add(carol, "Member")
        service.changeSettings(bob, keep.uuid) { it.copy(hiddenOnMap = true) }

        assertMoved(alice, vault, icenia)

        assertTrue(vault.isMember(bob))
        assertFalse(bob in service.getMembersSeenBy(carol))
        assertTrue(saveAndReload().getSettings(bob, vault.uuid).hiddenOnMap)
    }

    @Test
    fun `a player who belongs through the top-level group stays hidden once the group leaves the parent they hid on`() {
        val icenia = top("Icenia")
        val roads = sub(icenia, "Roads")
        val keep = sub(icenia, "Keep")
        val vault = sub(roads, "Vault")
        icenia.add(bob, "Member")
        vault.add(carol, "Member")
        val dave = UUID.randomUUID()
        roads.add(dave, "Member")
        service.changeSettings(bob, roads.uuid) { it.copy(hiddenOnMap = true) }
        service.changeSettings(dave, roads.uuid) { it.copy(hiddenOnMap = true) }

        assertMoved(alice, vault, keep)

        assertFalse(bob in service.getMembersSeenBy(carol))
        val loaded = saveAndReload()
        assertTrue(loaded.getSettings(bob, vault.uuid).hiddenOnMap)
        // Dave no longer belongs to the group, so there's nothing to carry over
        assertFalse(loaded.getSettings(dave, vault.uuid).hiddenOnMap)
    }

    @Test
    fun `the preview counts who loses and gains access`() {
        val icenia = top("Icenia")
        val roads = sub(icenia, "Roads")
        val keep = sub(icenia, "Keep")
        val vault = sub(roads, "Vault")
        roads.add(bob, "Member")
        keep.add(carol, "Member")
        keep.add(UUID.randomUUID(), "Member")

        val preview = service.previewMove(alice, vault.uuid, keep.uuid)
        assertEquals(MovePreview.Allowed(losing = 1, gaining = 2), preview)
        assertEquals("Icenia/Roads/Vault", vault.path)
    }
}
