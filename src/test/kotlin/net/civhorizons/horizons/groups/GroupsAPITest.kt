package net.civhorizons.horizons.groups

import net.civhorizons.horizons.database.DatabaseWriter
import net.civhorizons.horizons.database.TestDatabase
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupsAPITest {

    private val alice = UUID.randomUUID()
    private val bob = UUID.randomUUID()

    private lateinit var writer: DatabaseWriter
    private lateinit var api: GroupsAPI

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, TestDatabase::logSevere)
        api = GroupsAPI(
            GroupRepository(TestDatabase.dataSource),
            writer.register(GroupWriteDomain),
            writer.register(GroupInviteWriteDomain),
        )
    }

    private fun create(creator: UUID, name: String): CreateGroupResult = api.createNewGroup(creator, "Player", name)

    @Test
    fun `a group name can only be taken once, ignoring case`() {
        assertIs<CreateGroupResult.Created>(create(alice, "Icenia"))

        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.NAME_TAKEN), create(bob, "icenia"))
        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.NAME_TAKEN), create(alice, " ICENIA "))
        assertEquals(1, api.getGroups().size)
    }

    @Test
    fun `invalid group names are refused`() {
        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.INVALID_NAME), create(alice, "Icenia/Vault"))
        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.INVALID_NAME), create(alice, " "))
    }

    @Test
    fun `a deleted group's name is free again and both save`() {
        val old = assertIs<CreateGroupResult.Created>(create(alice, "Pavia")).group
        assertEquals(GroupActionResult.Success, api.deleteGroup(alice, old.uuid))

        val reused = assertIs<CreateGroupResult.Created>(create(bob, "Pavia")).group
        assertTrue(writer.flushOnce())

        val loaded = GroupRepository(TestDatabase.dataSource).loadAll()
        assertTrue(loaded.getValue(old.uuid).deleted)
        assertEquals("Pavia", loaded.getValue(reused.uuid).name)
    }

    // --- hierarchy ---

    private fun subgroup(parent: Group, name: String): CreateGroupResult =
        api.addGroup(Group(name = name, parent = parent.uuid))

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
        assertTrue(api.isNameTaken(icenia.uuid, "roads"))
        assertEquals(listOf(roads), api.getChildren(icenia.uuid))
    }

    @Test
    fun `a subgroup needs an active parent`() {
        val icenia = created(create(alice, "Icenia"))
        api.deleteGroup(alice, icenia.uuid)

        assertEquals(CreateGroupResult.Failed(GroupActionResult.Error.NOT_FOUND), subgroup(icenia, "Roads"))
        assertEquals(
            CreateGroupResult.Failed(GroupActionResult.Error.NOT_FOUND),
            api.addGroup(Group(name = "Orphan", parent = UUID.randomUUID())),
        )
    }

    @Test
    fun `groups are found by path and know their path`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        val doors = created(subgroup(vault, "Doors"))

        assertEquals(doors, api.findByPath("icenia/Vault/DOORS"))
        assertEquals(icenia, api.findByPath("Icenia"))
        assertNull(api.findByPath("Icenia/Doors"))
        assertNull(api.findByPath("Vault"))
        assertNull(api.findByPath("Icenia/Vault/"))
        assertEquals("Icenia/Vault/Doors", api.pathOf(doors))
        assertEquals("Icenia", api.pathOf(icenia))
    }

    @Test
    fun `the tree saves and loads`() {
        val icenia = created(create(alice, "Icenia"))
        val vault = created(subgroup(icenia, "Vault"))
        created(subgroup(vault, "Doors"))
        assertTrue(writer.flushOnce())

        val other = DatabaseWriter(TestDatabase.dataSource, 1000, TestDatabase::logSevere)
        val reloaded = GroupsAPI(
            GroupRepository(TestDatabase.dataSource),
            other.register(GroupWriteDomain),
            other.register(GroupInviteWriteDomain),
        )
        reloaded.load()
        assertEquals(vault.uuid, reloaded.findByPath("Icenia/Vault/Doors")?.parent)
        assertTrue(reloaded.isNameTaken(vault.uuid, "Doors"))
    }
}
