package net.civhorizons.horizons.aegis.data

import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.horizons.aegis.model.AegisChange
import net.civhorizons.horizons.aegis.model.AegisKind
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.database.writer.DeletedWorldDomain
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.util.BlockKey
import org.junit.jupiter.api.Tag
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Tag("integration")
class AegisRepositoryTest {

    private val world = UUID.randomUUID()
    private val group = defaultGroup("Keepers", UUID.randomUUID(), "Alice")
    private val repository = AegisRepository(TestDatabase.dataSource)

    private lateinit var writer: DatabaseWriter
    private lateinit var writes: DatabaseWriter.Channel<BlockKey, AegisChange>
    private lateinit var deletedWorlds: DatabaseWriter.Channel<UUID, Unit>

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        writer.register(GroupWriteDomain).enqueue(group.uuid, group.deepCopy())
        writes = writer.register(AegisWriteDomain)
        deletedWorlds = writer.register(DeletedWorldDomain("aegis"))
    }

    private fun aegis(damage: Float = 0f) =
        Aegis(UUID.randomUUID(), AegisKind.CITADEL, group.uuid, damage, 1_800_000_000_000L)

    private fun flush() = assertTrue(writer.flushOnce())

    @Test
    fun `an Aegis and its damage round-trip`() {
        val key = BlockKey(world, 10, 64, -10)
        val aegis = aegis()
        writes.enqueue(key, AegisChange.Upsert(aegis.copy()))
        flush()
        writes.enqueue(key, AegisChange.Upsert(aegis.copy(damage = 50f)))
        flush()

        assertEquals(mapOf(key to aegis.copy(damage = 50f)), repository.loadAll())
    }

    @Test
    fun `a new Aegis replaces the one at its position, and a delete removes it`() {
        val key = BlockKey(world, 0, 0, 0)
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

    @Test
    fun `a deleted world's Aegis go, saved or still pending, and other worlds keep theirs`() {
        val otherWorld = UUID.randomUUID()
        val saved = BlockKey(world, 0, 0, 0)
        val worn = aegis()
        val kept = mapOf(BlockKey(otherWorld, 0, 0, 0) to aegis(), BlockKey(otherWorld, 1, 0, 0) to aegis())
        writes.enqueue(saved, AegisChange.Upsert(worn))
        writes.enqueue(kept.keys.first(), AegisChange.Upsert(kept.values.first()))
        flush()

        writes.enqueue(saved, AegisChange.Upsert(worn.copy(damage = 50f)))
        writes.enqueue(BlockKey(world, 9, 0, 0), AegisChange.Upsert(aegis()))
        writes.enqueue(kept.keys.last(), AegisChange.Upsert(kept.values.last()))
        deletedWorlds.enqueue(world, Unit)
        flush()

        assertEquals(kept, repository.loadAll())
    }
}
