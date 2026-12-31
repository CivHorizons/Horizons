package net.civhorizons.horizons.surveillance.data

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.logger.HytaleLogger
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.metrics.SectionLoadMetrics
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.database.writer.DeletedWorldDomain
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.surveillance.model.LogAction
import net.civhorizons.horizons.surveillance.model.LogEntry
import net.civhorizons.horizons.surveillance.model.SurveillanceBlock
import net.civhorizons.horizons.surveillance.model.SurveillanceChange
import net.civhorizons.horizons.surveillance.model.SurveillanceKind
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.BlockPos
import net.civhorizons.horizons.util.SectionPos
import org.junit.jupiter.api.Tag
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Tag("integration")
class SurveillanceRepositoryTest {

    private val world = UUID.randomUUID()
    private val group = defaultGroup("Watchers", UUID.randomUUID(), "Alice")
    private val repository = SurveillanceRepository(TestDatabase.dataSource)
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_800_000_000_000L

    private lateinit var writer: DatabaseWriter
    private lateinit var blocks: DatabaseWriter.Channel<BlockKey, SurveillanceChange>
    private lateinit var logs: DatabaseWriter.Channel<UUID, LogEntry>
    private lateinit var deletedWorlds: DatabaseWriter.Channel<UUID, Unit>

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        writer.register(GroupWriteDomain).enqueue(group.uuid, group.deepCopy())
        blocks = writer.register(SurveillanceBlockWriteDomain)
        logs = writer.register(SurveillanceLogWriteDomain)
        deletedWorlds = writer.register(DeletedWorldDomain("surveillance_block"))
    }

    private fun block(name: String = "Gate", lastVisit: Long = now) = SurveillanceBlock(
        id = UUID.randomUUID(),
        kind = SurveillanceKind.SENTINEL,
        group = group.uuid,
        name = name,
        lastMemberVisit = lastVisit,
        createdAt = now,
    )

    private fun place(x: Int, y: Int, z: Int, block: SurveillanceBlock = block()): SurveillanceBlock {
        blocks.enqueue(BlockKey(world, x, y, z), SurveillanceChange.Upsert(block))
        return block
    }

    private fun log(block: SurveillanceBlock, at: Long) = LogEntry(
        UUID.randomUUID(), block.id, at, UUID.randomUUID(), "Bob", LogAction.ENTER, 0, 0, 0, null,
    ).also { logs.enqueue(it.id, it) }

    private fun flush() = assertTrue(writer.flushOnce())

    private fun loadAt(x: Int, y: Int, z: Int): SurveillanceBlock? {
        val section = SectionPos.of(x, y, z)
        return repository.loadSections(world, listOf(section))[section]?.get(BlockPos(x, y, z))
    }

    @Test
    fun `changes not yet saved win over the database when a section loads`() {
        place(0, 0, 0, block("Row"))
        place(1, 0, 0, block("Deleted"))
        flush()
        place(0, 0, 0, block("Pending"))
        blocks.enqueue(BlockKey(world, 1, 0, 0), SurveillanceChange.Delete)

        val executor = Executors.newSingleThreadExecutor()
        val loaded = SurveillanceLoader(
            repository,
            blocks,
            executor,
            ComponentType(),
            HytaleLogger.get("SurveillanceRepositoryTest"),
            SectionLoadMetrics(testMetrics()),
        ).use { it.read(world, listOf(SectionPos(0, 0, 0))) }
        executor.shutdownNow()

        val names = loaded.getValue(SectionPos(0, 0, 0)).mapValues { it.value.name }
        assertEquals(mapOf(BlockPos(0, 0, 0) to "Pending"), names)
    }

    @Test
    fun `blocks save, update and load by section`() {
        val block = place(1, 2, 3)
        place(40, 2, 3)
        place(-1, 2, 3)
        flush()

        block.name = "Renamed"
        place(1, 2, 3, block.copy())
        flush()

        assertEquals(block.copy(lastSavedVisit = block.lastMemberVisit), loadAt(1, 2, 3))
        val loaded = repository.loadSections(world, listOf(SectionPos(0, 0, 0), SectionPos(-1, 0, 0)))
        assertEquals(setOf(BlockPos(1, 2, 3)), loaded.getValue(SectionPos(0, 0, 0)).keys)
        assertEquals(setOf(BlockPos(-1, 2, 3)), loaded.getValue(SectionPos(-1, 0, 0)).keys)
        assertEquals(2, loaded.size)
    }

    @Test
    fun `a new block replaces the old one at its position, and its log goes with it`() {
        val old = place(5, 5, 5)
        flush()
        log(old, now)
        flush()
        assertEquals(1, repository.loadLog(old.id, 10).size)

        val replacement = place(5, 5, 5, block("Captured"))
        flush()

        assertEquals(replacement.id, loadAt(5, 5, 5)?.id)
        assertTrue(repository.loadLog(old.id, 10).isEmpty())
    }

    @Test
    fun `removing a block deletes it and its log`() {
        val block = place(5, 5, 5)
        flush()
        log(block, now)
        blocks.enqueue(BlockKey(world, 5, 5, 5), SurveillanceChange.Delete)
        flush()

        assertEquals(null, loadAt(5, 5, 5))
        assertTrue(repository.loadLog(block.id, 10).isEmpty())
    }

    @Test
    fun `log entries of a block removed in the same flush are skipped`() {
        val block = place(5, 5, 5)
        flush()
        log(block, now)
        blocks.enqueue(BlockKey(world, 5, 5, 5), SurveillanceChange.Delete)
        val unrelated = place(9, 9, 9)
        log(unrelated, now)
        flush()

        assertEquals(1, repository.loadLog(unrelated.id, 10).size)
        assertEquals(0, writer.pendingCount)
    }

    @Test
    fun `cleanup trims by age, by count, and wipes abandoned blocks`() {
        val busy = place(0, 0, 0)
        val abandoned = place(1, 0, 0, block(lastVisit = now - 50 * day))
        flush()
        log(busy, now - 20 * day)
        repeat(5) { log(busy, now - it) }
        log(abandoned, now)
        flush()

        val result = repository.cleanup(expireBefore = now - 14 * day, maxEntries = 3, abandonedBefore = now - 42 * day)

        assertEquals(CleanupResult(expired = 1, overflow = 2, abandoned = 1), result)
        assertEquals(listOf(now, now - 1, now - 2), repository.loadLog(busy.id, 10).map { it.at })
        assertTrue(repository.loadLog(abandoned.id, 10).isEmpty())
    }

    @Test
    fun `blocks are listed for their groups only`() {
        place(0, 0, 0, block("B"))
        place(1, 0, 0, block("A"))
        flush()

        assertEquals(listOf("A", "B"), repository.listForGroups(listOf(group.uuid)).map { it.block.name })
        assertTrue(repository.listForGroups(listOf(UUID.randomUUID())).isEmpty())
    }

    @Test
    fun `a deleted world's blocks and logs go, saved or still pending, and other worlds keep theirs`() {
        val saved = place(0, 0, 0)
        val kept = block("Elsewhere")
        val keptKey = BlockKey(UUID.randomUUID(), 0, 0, 0)
        blocks.enqueue(keptKey, SurveillanceChange.Upsert(kept))
        log(saved, now)
        log(kept, now)
        flush()
        assertEquals(1, repository.loadLog(saved.id, 10).size)

        place(0, 0, 0, saved.copy(name = "Renamed"))
        val pending = place(1, 0, 0)
        log(saved, now + 1)
        log(pending, now + 1)
        log(kept, now + 1)
        deletedWorlds.enqueue(world, Unit)
        flush()

        assertEquals(listOf(keptKey.world), repository.listForGroups(listOf(group.uuid)).map { it.world })
        assertTrue(repository.loadLog(saved.id, 10).isEmpty())
        assertTrue(repository.loadLog(pending.id, 10).isEmpty())
        assertEquals(2, repository.loadLog(kept.id, 10).size)
    }
}
