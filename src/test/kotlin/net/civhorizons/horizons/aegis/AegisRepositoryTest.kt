package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.database.DatabaseWriter
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.groups.GroupWriteDomain
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AegisRepositoryTest {

    private val world = UUID.randomUUID()
    private val group = Group.createDefault("Keepers", UUID.randomUUID(), "Alice")
    private val repository = AegisRepository(TestDatabase.dataSource)

    private lateinit var writer: DatabaseWriter
    private lateinit var writes: DatabaseWriter.Channel<AegisKey, AegisChange>

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, TestDatabase::logSevere)
        writer.register(GroupWriteDomain).enqueue(group.uuid, group.deepCopy())
        writes = writer.register(AegisWriteDomain)
    }

    private fun aegis(strength: Float = 200f) =
        Aegis(UUID.randomUUID(), AegisConfig.CITADEL, group.uuid, strength, 1_800_000_000_000L)

    private fun flush() = assertTrue(writer.flushOnce())

    @Test
    fun `an Aegis and its strength round-trip`() {
        val key = AegisKey(world, 10, 64, -10)
        val aegis = aegis()
        writes.enqueue(key, AegisChange.Upsert(aegis.copy()))
        flush()
        writes.enqueue(key, AegisChange.Upsert(aegis.copy(strength = 150f)))
        flush()

        assertEquals(mapOf(key to aegis.copy(strength = 150f)), repository.loadAll())
    }

    @Test
    fun `a new Aegis replaces the one at its position, and a delete removes it`() {
        val key = AegisKey(world, 0, 0, 0)
        writes.enqueue(key, AegisChange.Upsert(aegis()))
        flush()
        val replacement = aegis(50f)
        writes.enqueue(key, AegisChange.Upsert(replacement))
        flush()

        assertEquals(mapOf(key to replacement), repository.loadAll())

        writes.enqueue(key, AegisChange.Delete)
        flush()
        assertTrue(repository.loadAll().isEmpty())
    }
}
