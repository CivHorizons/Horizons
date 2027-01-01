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
import net.civhorizons.horizons.groups.listener.MapVisibilityListener
import net.civhorizons.horizons.groups.model.CreateGroupResult
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.groups.model.GroupPermission
import net.civhorizons.horizons.groups.model.PermissionSection
import net.civhorizons.horizons.groups.model.PlayerGroupSettings
import net.civhorizons.horizons.groups.ui.groupsTranslation
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.reinforcement.model.ReinforcementPermission
import net.civhorizons.horizons.reinforcement.ui.reinforcementTranslation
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

@Tag("integration")
class GroupsServiceTest {

    private val alice = UUID.randomUUID()
    private val bob = UUID.randomUUID()

    private lateinit var writer: DatabaseWriter
    private lateinit var service: GroupsService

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
            EventBus(false),
        )
        service.permissions.register(PermissionSection("groups", GroupPermission.entries, ::groupsTranslation))
    }

    /**
     * A fresh service loaded from the database.
     */
    private fun reload(): GroupsService {
        val other = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        return GroupsService(
            GroupRepository(TestDatabase.dataSource),
            other.register(GroupWriteDomain),
            other.register(GroupInviteWriteDomain),
            GroupEventLog(other.register(GroupEventWriteDomain)),
            other.register(PlayerGroupSettingsWriteDomain),
            EventBus(false),
        ).also { it.load() }
    }

    private fun create(creator: UUID, name: String): CreateGroupResult = service.createNewGroup(creator, "Player", name)

    @Test
    fun `a group name can only be taken once, ignoring case`() {
        assertIs<CreateGroupResult.Created>(create(alice, "Icenia"))

        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.NAME_TAKEN), create(bob, "icenia"))
        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.NAME_TAKEN), create(alice, " ICENIA "))
        assertEquals(1, service.getGroups().size)
    }

    @Test
    fun `new groups get the defaults of what is registered`() {
        service.permissions.register(
            PermissionSection("reinforcement", ReinforcementPermission.entries, ::reinforcementTranslation),
        )

        val icenia = created(create(alice, "Icenia"))

        assertEquals(
            setOf(
                "INVITE_MEMBERS",
                "REMOVE_MEMBERS",
                "ASSIGN_ROLES",
                "SEE_MEMBERS_ON_MAP",
                "REINFORCE",
                "BYPASS",
                "ACCESS",
            ),
            icenia.roles.first { it.name == "Admin" }.permissions,
        )
        assertEquals(setOf("SEE_MEMBERS_ON_MAP", "REINFORCE", "ACCESS"), icenia.memberRole()!!.permissions)
    }

    @Test
    fun `invalid group names are refused`() {
        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.INVALID_NAME), create(alice, "Icenia/Vault"))
        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.INVALID_NAME), create(alice, " "))
        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.INVALID_NAME), create(alice, "New Icenia"))
    }

    @Test
    fun `a deleted group's name is free again and both save`() {
        val old = assertIs<CreateGroupResult.Created>(create(alice, "Pavia")).group
        assertEquals(GroupActionResult.Success, service.deleteGroup(alice, old.uuid))

        val reused = assertIs<CreateGroupResult.Created>(create(bob, "Pavia")).group
        assertTrue(writer.flushOnce())

        val loaded = GroupRepository(TestDatabase.dataSource).loadAll()
        assertTrue(loaded.getValue(old.uuid).deleted)
        assertEquals("Pavia", loaded.getValue(reused.uuid).name)
    }

    // --- limit on top-level groups ---

    private val limitReached = CreateGroupResult.Failed(GroupActionResult.Error.TOO_MANY_GROUPS)

    /**
     * Create top-level groups owned by [player] until they have as many as they can create.
     */
    private fun fillLimit(player: UUID): List<Group> =
        List(service.maxTopLevelGroups) { created(create(player, "Town$it")) }

    @Test
    fun `a player at the limit can't create more top-level groups, but can create subgroups`() {
        val towns = fillLimit(alice)

        assertEquals(limitReached, create(alice, "Icenia"))
        assertFalse(service.isNameTaken(null, "Icenia"))
        assertIs<CreateGroupResult.Created>(service.createSubgroup(alice, towns.first().uuid, "Vault"))
        assertIs<CreateGroupResult.Created>(create(bob, "Icenia"))
    }

    @Test
    fun `subgroups and deleted groups don't count towards the limit`() {
        val towns = fillLimit(alice)
        created(service.createSubgroup(alice, towns.first().uuid, "Vault"))

        assertEquals(GroupActionResult.Success, service.deleteGroup(alice, towns.last().uuid))

        assertIs<CreateGroupResult.Created>(create(alice, "Icenia"))
        assertEquals(limitReached, create(alice, "Pavia"))
    }

    @Test
    fun `groups a player was made Owner of count, and other memberships don't`() {
        val icenia = created(create(bob, "Icenia"))
        join(icenia, alice, "Admin")
        val towns = fillLimit(alice)

        assertEquals(GroupActionResult.Success, service.deleteGroup(alice, towns.last().uuid))
        assertEquals(GroupActionResult.Success, icenia.setRole(bob, alice, icenia.roles.first().uuid))

        assertEquals(limitReached, create(alice, "Pavia"))
    }

    @Test
    fun `a player over the limit keeps their groups`() {
        val towns = fillLimit(alice)
        val icenia = created(create(bob, "Icenia"))
        join(icenia, alice, "Owner")

        assertEquals(limitReached, create(alice, "Pavia"))
        assertEquals((towns + icenia).toSet(), service.getGroups(alice).values.toSet())
    }

    // --- hierarchy ---

    private fun subgroup(parent: Group, name: String): CreateGroupResult =
        service.addGroup(Group(name = name, parent = parent.uuid))

    private fun created(result: CreateGroupResult): Group = assertIs<CreateGroupResult.Created>(result).group

    @Test
    fun `subgroup names are unique among siblings only`() {
        val icenia = created(create(alice, "Icenia"))
        val pavia = created(create(bob, "Pavia"))
        val roads = created(subgroup(icenia, "Roads"))

        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.NAME_TAKEN), subgroup(icenia, "ROADS"))
        assertIs<CreateGroupResult.Created>(subgroup(pavia, "Roads"))
        // A subgroup's name doesn't claim the top-level name
        assertIs<CreateGroupResult.Created>(create(bob, "Roads"))
        assertTrue(service.isNameTaken(icenia.uuid, "roads"))
        assertEquals(listOf(roads), service.getChildren(icenia.uuid))
    }

    @Test
    fun `a subgroup needs an active parent`() {
        val icenia = created(create(alice, "Icenia"))
        service.deleteGroup(alice, icenia.uuid)

        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.NOT_FOUND), subgroup(icenia, "Roads"))
        assertEquals(
            CreateGroupResult.Failed(GroupActionResult.Error.NOT_FOUND),
            service.addGroup(Group(name = "Orphan", parent = UUID.randomUUID())),
        )
    }

    @Test
    fun `groups are found by path and know their path`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        val doors = created(subgroup(vault, "Doors"))

        assertEquals(doors, service.findByPath("icenia/Vault/DOORS"))
        assertEquals(icenia, service.findByPath("Icenia"))
        assertNull(service.findByPath("Icenia/Doors"))
        assertNull(service.findByPath("Vault"))
        assertNull(service.findByPath("Icenia/Vault/"))
        assertEquals("Icenia/Vault/Doors", doors.path)
        assertEquals("Icenia", icenia.path)
    }

    @Test
    fun `the tree saves and loads`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        created(subgroup(vault, "Doors"))
        assertTrue(writer.flushOnce())

        val reloaded = reload()
        assertEquals(vault.uuid, reloaded.findByPath("Icenia/Vault/Doors")?.parent)
        assertTrue(reloaded.isNameTaken(vault.uuid, "Doors"))
    }

    // --- shared roles ---

    @Test
    fun `a subgroup saves no roles and shares its top-level group's after loading`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        val doors = created(subgroup(vault, "Doors"))
        assertSame(icenia, doors.topLevel)
        assertTrue(writer.flushOnce())

        val roleRows = TestDatabase.dataSource.connection.use { connection ->
            connection.prepareStatement("SELECT count(*) FROM group_role WHERE group_id = ANY(?)").use {
                it.setArray(1, connection.createArrayOf("uuid", arrayOf(vault.uuid, doors.uuid)))
                it.executeQuery().use { rows -> rows.next(); rows.getInt(1) }
            }
        }
        assertEquals(0, roleRows)

        val reloaded = reload()
        val loadedDoors = reloaded.findByPath("Icenia/Vault/Doors")!!
        assertSame(reloaded.findByPath("Icenia"), loadedDoors.topLevel)
        assertEquals(listOf("Owner", "Admin", "Member"), loadedDoors.roles.map { it.name })
    }

    @Test
    fun `a role's holders are counted across the tree`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        val roads = created(subgroup(icenia, "Roads"))
        val pavia = created(create(bob, "Pavia"))
        assertEquals(GroupActionResult.Success, icenia.createRole(alice, "Guard"))
        val guard = icenia.roles.first { it.name == "Guard" }
        val carol = UUID.randomUUID()
        val asGuard = { name: String -> Group.GroupMembershipData(roles = setOf(guard.uuid), username = name) }
        icenia.membership[bob] = asGuard("Bob")
        vault.membership[bob] = asGuard("Bob")
        vault.membership[carol] = asGuard("Carol")
        roads.membership[alice] = asGuard("Alice")

        // Bob counts once, and Roads is left out once it's deleted
        assertEquals(3, service.membersWithRole(vault, guard.uuid))
        assertEquals(GroupActionResult.Success, service.deleteGroup(alice, roads.uuid))
        assertEquals(2, service.membersWithRole(icenia, guard.uuid))
        assertEquals(0, service.membersWithRole(pavia, guard.uuid))
    }

    @Test
    fun `deleting a role moves its holders across the tree to Member`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        assertEquals(GroupActionResult.Success, icenia.createRole(alice, "Guard"))
        val guard = icenia.roles.first { it.name == "Guard" }
        vault.membership[bob] = Group.GroupMembershipData(roles = setOf(guard.uuid), username = "Bob")
        assertTrue(writer.flushOnce())

        assertEquals(GroupActionResult.Success, service.deleteRole(alice, icenia.uuid, guard.uuid))
        assertEquals(icenia.memberRole(), vault.roleOf(bob))
        assertTrue(writer.flushOnce())

        val loadedVault = reload().findByPath("Icenia/Vault")!!
        assertEquals(loadedVault.memberRole(), loadedVault.roleOf(bob))
    }

    @Test
    fun `deleting a role drops memberships below that then add nothing, so they don't outlast the parent's`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        assertEquals(GroupActionResult.Success, icenia.createRole(alice, "Guard"))
        join(icenia, bob)
        join(vault, bob, "Guard")

        val guard = icenia.roles.first { it.name == "Guard" }
        assertEquals(GroupActionResult.Success, service.deleteRole(alice, icenia.uuid, guard.uuid))
        assertFalse(vault.isDirectMember(bob))
        assertEquals("Member", vault.roleOf(bob)?.name)
        assertTrue(writer.flushOnce())
        assertFalse(reload().findByPath("Icenia/Vault")!!.isDirectMember(bob))

        assertEquals(GroupActionResult.Success, service.removeMember(alice, icenia.uuid, bob))
        assertFalse(vault.isMember(bob))
    }

    @Test
    fun `deleting a role keeps the highest membership of those who don't belong through a parent`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        val doors = created(subgroup(vault, "Doors"))
        val roads = created(subgroup(icenia, "Roads"))
        assertEquals(GroupActionResult.Success, icenia.createRole(alice, "Guard"))
        join(vault, bob, "Guard")
        join(doors, bob, "Guard")
        join(roads, bob, "Admin")

        val guard = icenia.roles.first { it.name == "Guard" }
        assertEquals(GroupActionResult.Success, service.deleteRole(alice, icenia.uuid, guard.uuid))
        assertEquals("Member", vault.directRoleOf(bob)?.name)
        assertFalse(doors.isDirectMember(bob))
        assertEquals("Admin", roads.directRoleOf(bob)?.name)
    }

    // --- inherited memberships ---

    @Test
    fun `a player's groups include the subgroups they inherit, after loading too`() {
        val icenia = created(create(alice, "Icenia"))
        val bobAsMember = Group.GroupMembershipData(roles = setOf(icenia.memberRole()!!.uuid), username = "Bob")
        val vault = Group(name = "Vault", parent = icenia.uuid).apply { membership[bob] = bobAsMember }
        created(service.addGroup(vault))
        val doors = created(subgroup(vault, "Doors"))
        val roads = created(subgroup(icenia, "Roads"))
        created(create(bob, "Pavia"))
        assertTrue(writer.flushOnce())

        val paths = { groups: GroupsService, player: UUID -> groups.getGroups(player).values.map { it.path }.toSet() }
        assertEquals(setOf(icenia, vault, doors, roads), service.getGroups(alice).values.toSet())
        assertEquals(setOf("Icenia/Vault", "Icenia/Vault/Doors", "Pavia"), paths(service, bob))
        assertEquals(setOf("Icenia/Vault", "Icenia/Vault/Doors", "Pavia"), paths(reload(), bob))
    }

    @Test
    fun `joining a group closes invites to the subgroups below it`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        val doors = created(subgroup(vault, "Doors"))
        val roads = created(subgroup(icenia, "Roads"))
        vault.invite(alice, bob, "Bob")
        doors.invite(alice, bob, "Bob")
        icenia.invite(alice, bob, "Bob")
        roads.invite(alice, bob, "Bob")

        assertEquals(GroupActionResult.Success, service.acceptInvite(bob, "Bob", vault.uuid))

        assertTrue(vault.isDirectMember(bob))
        assertFalse(doors.invites.containsKey(bob))
        // Invites to the group itself, its parents and its siblings stay pending
        assertTrue(icenia.invites.containsKey(bob))
        assertTrue(roads.invites.containsKey(bob))
    }

    @Test
    fun `joining a group drops memberships below it that add nothing, and keeps higher roles`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        val doors = created(subgroup(vault, "Doors"))
        val roads = created(subgroup(icenia, "Roads"))
        val asRole = { name: String ->
            Group.GroupMembershipData(roles = setOf(icenia.roles.first { it.name == name }.uuid), username = "Bob")
        }
        vault.membership[bob] = asRole("Member")
        doors.membership[bob] = asRole("Member")
        roads.membership[bob] = asRole("Admin")
        icenia.invite(alice, bob, "Bob")

        assertEquals(GroupActionResult.Success, service.acceptInvite(bob, "Bob", icenia.uuid))

        assertFalse(vault.isDirectMember(bob))
        assertFalse(doors.isDirectMember(bob))
        assertTrue(roads.isDirectMember(bob))
        assertEquals("Admin", roads.roleOf(bob)?.name)
        assertTrue(writer.flushOnce())
        assertFalse(reload().findByPath("Icenia/Vault")!!.isDirectMember(bob))
    }

    private fun setRole(service: GroupsService, group: Group, role: String): GroupActionResult =
        service.setMemberRole(alice, group.uuid, bob, group.roles.first { it.name == role }.uuid)

    @Test
    fun `a promotion drops memberships below it that add nothing, so a demotion doesn't bring them back`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        join(icenia, bob)
        assertEquals(GroupActionResult.Success, setRole(service, vault, "Admin"))
        assertTrue(writer.flushOnce())

        assertEquals(GroupActionResult.Success, setRole(service, icenia, "Admin"))
        assertFalse(vault.isDirectMember(bob))
        assertEquals("Admin", vault.roleOf(bob)?.name)
        assertTrue(writer.flushOnce())

        val reloaded = reload()
        for ((groups, name) in listOf(service to "running", reloaded to "reloaded")) {
            assertEquals(GroupActionResult.Success, setRole(groups, groups.findByPath("Icenia")!!, "Member"), name)
            assertEquals("Member", groups.findByPath("Icenia/Vault")!!.roleOf(bob)?.name, name)
        }
    }

    @Test
    fun `a promotion keeps higher roles below it, and a refused one drops nothing`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        val roads = created(subgroup(icenia, "Roads"))
        join(icenia, bob)
        join(vault, bob, "Owner")
        // Already adds nothing, as joining Icenia would have dropped it
        join(roads, bob)

        assertEquals(
            GroupActionResult.Error.ROLE_NOT_FOUND,
            service.setMemberRole(alice, icenia.uuid, bob, UUID.randomUUID()),
        )
        assertTrue(roads.isDirectMember(bob))

        assertEquals(GroupActionResult.Success, setRole(service, icenia, "Admin"))
        assertEquals("Owner", vault.directRoleOf(bob)?.name)
        assertFalse(roads.isDirectMember(bob))
    }

    @Test
    fun `a promotion on a subgroup drops nested memberships, but not those above or beside it`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        val doors = created(subgroup(vault, "Doors"))
        val roads = created(subgroup(icenia, "Roads"))
        join(icenia, bob)
        join(doors, bob, "Admin")
        join(roads, bob, "Admin")

        assertEquals(GroupActionResult.Success, setRole(service, vault, "Admin"))
        assertFalse(doors.isDirectMember(bob))
        assertTrue(icenia.isDirectMember(bob))
        assertTrue(roads.isDirectMember(bob))

        // Now Vault's adds nothing either
        assertEquals(GroupActionResult.Success, setRole(service, icenia, "Admin"))
        assertFalse(vault.isDirectMember(bob))
        assertFalse(roads.isDirectMember(bob))
        assertEquals("Admin", doors.roleOf(bob)?.name)
    }

    @Test
    fun `a demotion keeps roles below it that are still higher, and drops those it now matches`() {
        val icenia = created(create(alice, "Icenia"))
        assertEquals(GroupActionResult.Success, icenia.createRole(alice, "Guard"))
        val vault = created(subgroup(icenia, "Vault"))
        val roads = created(subgroup(icenia, "Roads"))
        join(icenia, bob, "Admin")
        join(vault, bob, "Owner")
        join(roads, bob, "Guard")

        assertEquals(GroupActionResult.Success, setRole(service, icenia, "Guard"))
        assertEquals("Owner", vault.directRoleOf(bob)?.name)
        assertFalse(roads.isDirectMember(bob))
        assertEquals("Guard", roads.roleOf(bob)?.name)
    }

    // --- creating and deleting subgroups ---

    private fun join(group: Group, player: UUID, roleName: String = "Member") {
        group.membership[player] = Group.GroupMembershipData(
            roles = setOf(group.roles.first { it.name == roleName }.uuid),
            username = "Player",
        )
    }

    @Test
    fun `creating a subgroup takes Manage Subgroups on the parent`() {
        val icenia = created(create(alice, "Icenia"))
        val carol = UUID.randomUUID()
        join(icenia, bob)

        assertEquals(
            CreateGroupResult.Failed(GroupActionResult.Error.NO_PERMISSION),
            service.createSubgroup(bob, icenia.uuid, "Roads"),
        )
        assertEquals(
            CreateGroupResult.Failed(GroupActionResult.Error.NOT_FOUND),
            service.createSubgroup(carol, icenia.uuid, "Roads"),
        )
        assertEquals(
            CreateGroupResult.Failed(GroupActionResult.Error.INVALID_NAME),
            service.createSubgroup(alice, icenia.uuid, "Roads/East"),
        )

        val roads = created(service.createSubgroup(alice, icenia.uuid, "Roads"))
        assertEquals(icenia, roads.parentGroup)
        assertTrue(roads.membership.isEmpty())
        assertTrue(roads.isMember(bob))
    }

    @Test
    fun `subgroups nest two levels below the top-level group`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(service.createSubgroup(alice, icenia.uuid, "Vault"))
        val doors = created(service.createSubgroup(alice, vault.uuid, "Doors"))

        assertEquals(2, doors.depth)
        assertEquals(
            CreateGroupResult.Failed(GroupActionResult.Error.TOO_DEEP),
            service.createSubgroup(alice, doors.uuid, "Hinges"),
        )
    }

    @Test
    fun `deleting a group deletes the subgroups below it and frees their names`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(service.createSubgroup(alice, icenia.uuid, "Vault"))
        val doors = created(service.createSubgroup(alice, vault.uuid, "Doors"))
        val roads = created(service.createSubgroup(alice, icenia.uuid, "Roads"))

        assertEquals(GroupActionResult.Success, service.deleteGroup(alice, vault.uuid))
        assertTrue(vault.deleted && doors.deleted)
        assertFalse(icenia.deleted || roads.deleted)
        assertNull(service.findByPath("Icenia/Vault/Doors"))
        assertIs<CreateGroupResult.Created>(service.createSubgroup(alice, icenia.uuid, "Vault"))
        assertTrue(writer.flushOnce())

        val reloaded = reload()
        assertTrue(reloaded.getGroup(doors.uuid)!!.deleted)
        val paths = reloaded.getGroups(alice).values.map { it.path }.toSet()
        assertEquals(setOf("Icenia", "Icenia/Roads", "Icenia/Vault"), paths)
    }

    @Test
    fun `a subgroup is deleted by whoever manages subgroups on its parent`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(service.createSubgroup(alice, icenia.uuid, "Vault"))
        val doors = created(service.createSubgroup(alice, vault.uuid, "Doors"))
        icenia.createRole(alice, "Keeper")
        val keeper = icenia.roles.first { it.name == "Keeper" }
        icenia.setRolePermission(alice, keeper.uuid, GroupPermission.MANAGE_SUBGROUPS, true)
        join(vault, bob, "Keeper")

        assertEquals(GroupActionResult.Error.NO_PERMISSION, service.deleteGroup(bob, vault.uuid))
        assertEquals(GroupActionResult.Success, service.deleteGroup(bob, doors.uuid))
        assertFalse(vault.deleted)
    }

    // --- who is seen on the map ---

    private fun Group.add(player: UUID) {
        invites[player] = Group.GroupInviteData(alice, "Player")
        assertEquals(GroupActionResult.Success, service.acceptInvite(player, "Player", uuid))
    }

    private fun setHidden(player: UUID, group: UUID, hidden: Boolean): GroupActionResult =
        service.changeSettings(player, group) { it.copy(hiddenOnMap = hidden) }

    @Test
    fun `members of a group and guests of its subgroup see each other, but guests of siblings don't`() {
        val farmer = UUID.randomUUID()
        val icenia = created(create(alice, "Icenia"))
        created(service.createSubgroup(alice, icenia.uuid, "Vault")).add(bob)
        created(service.createSubgroup(alice, icenia.uuid, "Farm")).add(farmer)

        assertEquals(setOf(alice, bob, farmer), service.getMembersSeenBy(alice))
        assertEquals(setOf(alice, bob), service.getMembersSeenBy(bob))
        assertEquals(setOf(alice, farmer), service.getMembersSeenBy(farmer))
    }

    @Test
    fun `a player's hidden players follow every change to their groups`() {
        val isHidden = MapVisibilityListener(service).hiddenFrom(bob)
        assertTrue(isHidden(alice))

        val icenia = created(create(alice, "Icenia"))
        icenia.add(bob)
        assertFalse(isHidden(alice))

        assertEquals(GroupActionResult.Success, service.deleteGroup(alice, icenia.uuid))
        assertTrue(isHidden(alice))
    }

    @Test
    fun `hiding from a group covers its subgroups, but not its parent or other groups`() {
        val icenia = created(create(alice, "Icenia"))
        icenia.add(bob)
        val vault = created(service.createSubgroup(alice, icenia.uuid, "Vault"))
        val isHidden = MapVisibilityListener(service).hiddenFrom(alice)

        // Alice still sees Bob through Icenia
        assertEquals(GroupActionResult.Success, setHidden(bob, vault.uuid, true))
        assertFalse(isHidden(bob))

        assertEquals(GroupActionResult.Success, setHidden(bob, icenia.uuid, true))
        assertTrue(isHidden(bob))
        assertTrue(alice in service.getMembersSeenBy(bob))

        val other = created(create(alice, "Other"))
        other.add(bob)
        assertFalse(isHidden(bob))
    }

    @Test
    fun `hiding from a group is saved, and so is showing again`() {
        val icenia = created(create(alice, "Icenia"))
        icenia.add(bob)

        setHidden(bob, icenia.uuid, true)
        assertTrue(writer.flushOnce())
        assertFalse(bob in reload().getMembersSeenBy(alice))

        setHidden(bob, icenia.uuid, false)
        assertTrue(writer.flushOnce())
        assertTrue(bob in reload().getMembersSeenBy(alice))
    }

    @Test
    fun `only members can hide from a group`() {
        val icenia = created(create(alice, "Icenia"))

        assertEquals(
            GroupActionResult.Error.NOT_FOUND,
            setHidden(bob, icenia.uuid, true),
        )
    }

    @Test
    fun `hiding from a parent stops counting once the player no longer belongs to it`() {
        val icenia = created(create(alice, "Icenia"))
        icenia.add(bob)
        val vault = created(service.createSubgroup(alice, icenia.uuid, "Vault"))
        // A higher role of his own on the Vault, which he keeps when he's removed from Icenia
        vault.membership[bob] = Group.GroupMembershipData(setOf(icenia.roles.first { it.name == "Admin" }.uuid), "Bob")
        setHidden(bob, icenia.uuid, true)
        assertFalse(bob in service.getMembersSeenBy(alice))

        icenia.membership.remove(bob)
        assertTrue(bob in service.getMembersSeenBy(alice))
        setHidden(bob, vault.uuid, true)
        assertFalse(bob in service.getMembersSeenBy(alice))
        setHidden(bob, vault.uuid, false)
        assertTrue(bob in service.getMembersSeenBy(alice))
    }

    @Test
    fun `a player's settings for a group are their own, and changing one keeps the others`() {
        val icenia = created(create(alice, "Icenia"))
        icenia.add(bob)
        service.changeSettings(bob, icenia.uuid) { it.copy(alertsMuted = true) }
        assertTrue(writer.flushOnce())
        setHidden(bob, icenia.uuid, true)
        assertTrue(writer.flushOnce())

        val loaded = reload()
        assertEquals(PlayerGroupSettings(alertsMuted = true, hiddenOnMap = true), loaded.getSettings(bob, icenia.uuid))
        assertEquals(PlayerGroupSettings(), loaded.getSettings(alice, icenia.uuid))
    }
}
