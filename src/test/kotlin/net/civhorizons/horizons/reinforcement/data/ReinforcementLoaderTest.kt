package net.civhorizons.horizons.reinforcement.data

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.ResourceType
import com.hypixel.hytale.logger.HytaleLogger
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.metrics.SectionLoadMetrics
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.BlockPos
import net.civhorizons.horizons.util.SectionPos
import org.junit.jupiter.api.Tag
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/**
 * What a chunk section is given when it loads while changes to it are still waiting to be saved.
 */
@Tag("integration")
class ReinforcementLoaderTest {

    private val world = UUID.randomUUID()
    private val group = Group.createDefault("Owners", UUID.randomUUID(), "Alice")
    private val executor = Executors.newSingleThreadExecutor()
    private val section = SectionPos(0, 0, 0)

    private lateinit var writer: DatabaseWriter
    private lateinit var writes: DatabaseWriter.Channel<BlockKey, ReinforcementChange>
    private lateinit var loader: ReinforcementLoader

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        writer.register(GroupWriteDomain).enqueue(group.uuid, group.deepCopy())
        writes = writer.register(ReinforcementWriteDomain)
        loader = ReinforcementLoader(
            ReinforcementRepository(TestDatabase.dataSource),
            writes,
            executor,
            ComponentType(),
            ResourceType(),
            HytaleLogger.get("ReinforcementLoaderTest"),
            SectionLoadMetrics(testMetrics()),
        )
    }

    @AfterTest
    fun tearDown() {
        loader.close()
        executor.shutdownNow()
    }

    private fun reinforcement(health: Float) =
        BlockReinforcement(group.uuid, "Iron", health, 10f, "Rock_Stone", 1_700_000_000_000L)

    private fun upsert(x: Int, health: Float, world: UUID = this.world) =
        ReinforcementChange.Upsert(reinforcement(health)).also { writes.enqueue(BlockKey(world, x, 0, 0), it) }

    @Test
    fun `changes not yet saved win over the database`() {
        upsert(0, 10f)
        upsert(1, 10f)
        upsert(2, 10f)
        assertTrue(writer.flushOnce())
        upsert(0, 3f)
        writes.enqueue(BlockKey(world, 1, 0, 0), ReinforcementChange.Delete)
        upsert(5, 7f)

        assertEquals(
            mapOf(
                BlockPos(0, 0, 0) to reinforcement(3f),
                BlockPos(2, 0, 0) to reinforcement(10f),
                BlockPos(5, 0, 0) to reinforcement(7f),
            ),
            loader.read(world, listOf(section)).getValue(section),
        )
    }

    @Test
    fun `changes go only to their own section and world`() {
        val next = SectionPos(1, 0, 0)
        upsert(0, 1f)
        upsert(32, 2f)
        upsert(64, 3f)
        upsert(1, 4f, world = UUID.randomUUID())

        assertEquals(
            mapOf(
                section to mapOf(BlockPos(0, 0, 0) to reinforcement(1f)),
                next to mapOf(BlockPos(32, 0, 0) to reinforcement(2f)),
            ),
            loader.read(world, listOf(section, next)),
        )
    }

    @Test
    fun `a section with nothing saved is still read, so it can be marked ready`() {
        assertEquals(mapOf(section to emptyMap()), loader.read(world, listOf(section)))
    }

    @Test
    fun `a section gets its own copy of a change waiting to be saved`() {
        val waiting = upsert(0, 5f).reinforcement

        val loaded = loader.read(world, listOf(section)).getValue(section).getValue(BlockPos(0, 0, 0))

        assertEquals(waiting, loaded)
        assertNotSame(waiting, loaded)
    }
}
