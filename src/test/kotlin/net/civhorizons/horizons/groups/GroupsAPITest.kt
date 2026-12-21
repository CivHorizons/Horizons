package net.civhorizons.horizons.groups

import net.civhorizons.horizons.database.DatabaseWriter
import net.civhorizons.horizons.database.TestDatabase
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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
        old.deleted = true
        api.createOrUpdateGroup(old)

        val reused = assertIs<CreateGroupResult.Created>(create(bob, "Pavia")).group
        assertTrue(writer.flushOnce())

        val loaded = GroupRepository(TestDatabase.dataSource).loadAll()
        assertTrue(loaded.getValue(old.uuid).deleted)
        assertEquals("Pavia", loaded.getValue(reused.uuid).name)
    }
}
