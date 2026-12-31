package net.civhorizons.horizons.reinforcement.data

import com.hypixel.hytale.math.util.ChunkUtil
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.database.writer.DeletedWorldDomain
import net.civhorizons.horizons.database.writer.WriteDomain
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.BlockPos
import net.civhorizons.horizons.util.SectionPos
import org.junit.jupiter.api.Tag
import java.sql.Connection
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Tag("integration")
class ReinforcementRepositoryTest {

    private val world = UUID.randomUUID()
    private val otherWorld = UUID.randomUUID()
    private val group = defaultGroup("Owners", UUID.randomUUID(), "Alice")
    private val repository = ReinforcementRepository(TestDatabase.dataSource)

    private lateinit var writer: DatabaseWriter
    private lateinit var writes: DatabaseWriter.Channel<BlockKey, ReinforcementChange>
    private lateinit var deletedWorlds: DatabaseWriter.Channel<UUID, Unit>

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        writer.register(GroupWriteDomain).enqueue(group.uuid, group.deepCopy())
        writes = writer.register(ReinforcementWriteDomain)
        deletedWorlds = writer.register(DeletedWorldDomain("reinforcement"))
    }

    private fun reinforcement(health: Float = 10f) =
        BlockReinforcement(group.uuid, "Iron", health, 10f, "Rock_Stone", 1_700_000_000_000L)

    private fun upsert(world: UUID, x: Int, y: Int, z: Int, health: Float = 10f) =
        writes.enqueue(BlockKey(world, x, y, z), ReinforcementChange.Upsert(reinforcement(health)))

    private fun flush() = assertTrue(writer.flushOnce())

    @Test
    fun `upsert, update and delete`() {
        upsert(world, 1, 2, 3)
        flush()
        upsert(world, 1, 2, 3, health = 4f)
        flush()

        val section = SectionPos.of(1, 2, 3)
        val loaded = repository.loadSections(world, listOf(section)).getValue(section)
        assertEquals(reinforcement(4f), loaded[BlockPos(1, 2, 3)])

        writes.enqueue(BlockKey(world, 1, 2, 3), ReinforcementChange.Delete)
        flush()
        assertTrue(repository.loadSections(world, listOf(section)).isEmpty())
    }

    @Test
    fun `loads only the requested sections of the requested world`() {
        upsert(world, 0, 0, 0)
        upsert(world, 31, 31, 31)
        upsert(world, 32, 0, 0)
        upsert(world, -1, 0, 0)
        upsert(otherWorld, 0, 0, 0)
        flush()

        val loaded = repository.loadSections(world, listOf(SectionPos(0, 0, 0), SectionPos(-1, 0, 0)))
        assertEquals(setOf(BlockPos(0, 0, 0), BlockPos(31, 31, 31)), loaded.getValue(SectionPos(0, 0, 0)).keys)
        assertEquals(setOf(BlockPos(-1, 0, 0)), loaded.getValue(SectionPos(-1, 0, 0)).keys)
        assertEquals(2, loaded.size)
    }

    @Test
    fun `database section columns agree with ChunkUtil, negatives included`() {
        val positions = listOf(-65, -33, -32, -31, -1, 0, 31, 32, 63, 64)
        positions.forEach { upsert(world, it, it, it) }
        flush()

        positions.forEach { coordinate ->
            val section = SectionPos(
                ChunkUtil.chunkCoordinate(coordinate),
                ChunkUtil.chunkCoordinate(coordinate),
                ChunkUtil.chunkCoordinate(coordinate),
            )
            assertEquals(section, SectionPos.of(coordinate, coordinate, coordinate))
            val loaded = repository.loadSections(world, listOf(section)).getValue(section)
            assertTrue(BlockPos(coordinate, coordinate, coordinate) in loaded, "block at $coordinate")
        }
    }

    @Test
    fun `a deleted world's reinforcements go, saved or still pending, and other worlds keep theirs`() {
        val section = SectionPos(0, 0, 0)
        upsert(world, 0, 0, 0)
        upsert(otherWorld, 0, 0, 0)
        flush()

        upsert(world, 0, 0, 0, health = 4f)
        upsert(world, 1, 0, 0)
        upsert(otherWorld, 1, 0, 0)
        deletedWorlds.enqueue(world, Unit)
        flush()

        assertTrue(repository.loadSections(world, listOf(section)).isEmpty())
        val kept = repository.loadSections(otherWorld, listOf(section)).getValue(section)
        assertEquals(setOf(BlockPos(0, 0, 0), BlockPos(1, 0, 0)), kept.keys)
    }

    @Test
    fun `a deleted world's reinforcements still go when saving fails the first time`() {
        val section = SectionPos(0, 0, 0)
        var isDown = true
        val failing = writer.register(object : WriteDomain<Int, Unit> {
            override val name = "failing"
            override fun flush(connection: Connection, batch: Map<Int, Unit>) {
                if (isDown) error("database down")
            }
        })
        upsert(world, 0, 0, 0)
        upsert(otherWorld, 0, 0, 0)
        flush()

        upsert(world, 1, 0, 0)
        deletedWorlds.enqueue(world, Unit)
        failing.enqueue(1, Unit)
        assertFalse(writer.flushOnce())
        assertEquals(1, repository.loadSections(world, listOf(section)).getValue(section).size)

        isDown = false
        flush()
        assertTrue(repository.loadSections(world, listOf(section)).isEmpty())
        assertEquals(1, repository.loadSections(otherWorld, listOf(section)).getValue(section).size)
    }
}
