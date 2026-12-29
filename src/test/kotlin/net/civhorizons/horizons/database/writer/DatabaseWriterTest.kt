package net.civhorizons.horizons.database.writer

import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.groups.data.GroupInviteWriteDomain
import net.civhorizons.horizons.groups.data.GroupRepository
import net.civhorizons.horizons.groups.data.GroupWriteDomain
import net.civhorizons.horizons.groups.data.InviteRecord
import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupInviteData
import net.civhorizons.horizons.metrics.readOverHttp
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.data.ReinforcementChange
import net.civhorizons.horizons.reinforcement.data.ReinforcementRepository
import net.civhorizons.horizons.reinforcement.data.ReinforcementWriteDomain
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.SectionPos
import org.junit.jupiter.api.Tag
import java.sql.Connection
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Tag("integration")
class DatabaseWriterTest {

    private val world = UUID.randomUUID()

    @BeforeTest
    fun reset() = TestDatabase.reset()

    private fun writer() = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)

    private fun reinforcement(group: UUID, health: Float) =
        BlockReinforcement(group, "Stone", health, 10f, "Rock_Stone", 1_000L)

    @Test
    fun `changes to one key collapse into the latest`() {
        val writer = writer()
        val groups = writer.register(GroupWriteDomain)
        val group = defaultGroup("First", UUID.randomUUID(), "Alice")
        groups.enqueue(group.uuid, group.deepCopy())
        group.name = "Second"
        groups.enqueue(group.uuid, group.deepCopy())

        assertEquals(1, groups.pendingCount)
        assertTrue(writer.flushOnce())
        assertEquals(0, writer.pendingCount)
        assertEquals("Second", GroupRepository(TestDatabase.dataSource).loadAll().getValue(group.uuid).name)
    }

    @Test
    fun `groups flush before the reinforcements that reference them`() {
        val writer = writer()
        val groups = writer.register(GroupWriteDomain)
        val reinforcements = writer.register(ReinforcementWriteDomain)
        val group = defaultGroup("Owners", UUID.randomUUID(), "Alice")

        // Queued in the opposite order to registration, in the same batch
        val key = BlockKey(world, 1, 2, 3)
        reinforcements.enqueue(key, ReinforcementChange.Upsert(reinforcement(group.uuid, 5f)))
        groups.enqueue(group.uuid, group.deepCopy())

        assertTrue(writer.flushOnce())
        val loaded = ReinforcementRepository(TestDatabase.dataSource).loadSections(world, listOf(SectionPos(0, 0, 0)))
        assertEquals(5f, loaded.getValue(SectionPos(0, 0, 0)).values.single().health)
    }

    @Test
    fun `a failed flush is put back without overwriting newer changes`() {
        val writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        var fail = true
        var written: Map<String, Int> = emptyMap()
        lateinit var channel: DatabaseWriter.Channel<String, Int>
        channel = writer.register(object : WriteDomain<String, Int> {
            override val name = "test"
            override fun flush(connection: Connection, batch: Map<String, Int>) {
                // A change arriving while this flush runs
                channel.enqueue("b", 20)
                if (fail) error("database down")
                written = batch
            }
        })
        channel.enqueue("a", 1)
        channel.enqueue("b", 2)

        assertFalse(writer.flushOnce())
        assertEquals(mapOf("a" to 1, "b" to 20), channel.snapshot())

        fail = false
        assertTrue(writer.flushOnce())
        assertEquals(mapOf("a" to 1, "b" to 20), written)
    }

    @Test
    fun `snapshot includes changes being flushed`() {
        val writer = writer()
        lateinit var channel: DatabaseWriter.Channel<String, Int>
        var seen: Map<String, Int> = emptyMap()
        channel = writer.register(object : WriteDomain<String, Int> {
            override val name = "test"
            override fun flush(connection: Connection, batch: Map<String, Int>) {
                seen = channel.snapshot()
            }
        })
        channel.enqueue("a", 1)

        assertTrue(writer.flushOnce())
        assertEquals(mapOf("a" to 1), seen)
        assertEquals(emptyMap(), channel.snapshot())
    }

    @Test
    fun `flushNow drains everything`() {
        val writer = writer()
        val groups = writer.register(GroupWriteDomain)
        repeat(3) {
            val group = defaultGroup("Group $it", UUID.randomUUID(), "Alice")
            groups.enqueue(group.uuid, group)
        }
        writer.start()

        assertTrue(writer.flushNow(5_000))
        assertEquals(3, GroupRepository(TestDatabase.dataSource).loadAll().size)
        writer.close()
    }

    /**
     * A test domain that records what it wrote, and refuses [rejected] keys the way a constraint would.
     */
    private class RecordingDomain(
        private val rejected: Set<String>,
        private val sqlState: String = "23505",
        override val name: String = "test",
    ) : WriteDomain<String, Int> {
        val written = HashMap<String, Int>()

        override fun flush(connection: Connection, batch: Map<String, Int>) {
            batch.keys.firstOrNull { it in rejected }?.let { throw SQLException("refused $it", sqlState) }
            written.putAll(batch)
        }
    }

    @Test
    fun `a rejected change is dropped and the rest are saved`() {
        val logged = mutableListOf<String>()
        val writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics()) { message, _ -> logged += message }
        val domain = RecordingDomain(rejected = setOf("bad"))
        val channel = writer.register(domain)
        channel.enqueue("a", 1)
        channel.enqueue("bad", 2)
        channel.enqueue("c", 3)

        assertTrue(writer.flushOnce())
        assertEquals(mapOf("a" to 1, "c" to 3), domain.written)
        assertEquals(0, writer.pendingCount)
        assertTrue(logged.single().contains("bad"))
    }

    @Test
    fun `flushes, failures, rejections and pending changes are measured`() {
        val metrics = testMetrics()
        val writer = DatabaseWriter(TestDatabase.dataSource, 1000, metrics) { _, _ -> }
        val rejecting = writer.register(RecordingDomain(rejected = setOf("bad")))
        rejecting.enqueue("bad", 1)
        rejecting.enqueue("good", 2)
        writer.flushOnce()

        val afterRejection = metrics.readOverHttp()
        assertContains(afterRejection, "horizons_database_flush_seconds_count 1")
        assertContains(afterRejection, "horizons_database_flush_failures_total 0.0")
        assertContains(afterRejection, "horizons_database_rejected_changes_total{domain=\"test\"} 1.0")
        assertContains(afterRejection, "horizons_database_pending_changes{domain=\"test\"} 0.0")

        val failing = writer.register(RecordingDomain(rejected = setOf("a"), sqlState = "08006", name = "failing"))
        failing.enqueue("a", 1)
        writer.flushOnce()

        val afterFailure = metrics.readOverHttp()
        assertContains(afterFailure, "horizons_database_flush_failures_total 1.0")
        assertContains(afterFailure, "horizons_database_pending_changes{domain=\"failing\"} 1.0")
        assertContains(afterFailure, "horizons_database_rejected_changes_total{domain=\"failing\"} 0.0")
    }

    @Test
    fun `a connection failure keeps every change`() {
        val writer = writer()
        val channel = writer.register(RecordingDomain(rejected = setOf("a"), sqlState = "08006"))
        channel.enqueue("a", 1)
        channel.enqueue("b", 2)

        assertFalse(writer.flushOnce())
        assertEquals(mapOf("a" to 1, "b" to 2), channel.snapshot())
    }

    @Test
    fun `a reinforcement of a missing group is dropped without blocking its group`() {
        val writer = writer()
        val groups = writer.register(GroupWriteDomain)
        val reinforcements = writer.register(ReinforcementWriteDomain)
        val group = defaultGroup("Owners", UUID.randomUUID(), "Alice")
        groups.enqueue(group.uuid, group.deepCopy())
        val good = ReinforcementChange.Upsert(reinforcement(group.uuid, 5f))
        // References a group that was never saved: a foreign key violation
        val orphan = ReinforcementChange.Upsert(reinforcement(UUID.randomUUID(), 5f))
        reinforcements.enqueue(BlockKey(world, 1, 2, 3), good)
        reinforcements.enqueue(BlockKey(world, 4, 5, 6), orphan)

        assertTrue(writer.flushOnce())
        assertEquals(0, writer.pendingCount)
        assertTrue(group.uuid in GroupRepository(TestDatabase.dataSource).loadAll())
        val loaded = ReinforcementRepository(TestDatabase.dataSource).loadSections(world, listOf(SectionPos(0, 0, 0)))
        assertEquals(listOf(group.uuid), loaded.getValue(SectionPos(0, 0, 0)).values.map { it.group })
    }

    @Test
    fun `changes that depend on each other survive a rejection in the same batch`() {
        val writer = writer()
        val groups = writer.register(GroupWriteDomain)
        val invites = writer.register(GroupInviteWriteDomain)
        val group = defaultGroup("Owners", UUID.randomUUID(), "Alice")
        val player = UUID.randomUUID()
        val first = GroupInviteData(group.uuid, "Bob")
        groups.enqueue(group.uuid, group.deepCopy())
        invites.enqueue(first.id, InviteRecord(group.uuid, player, first))
        assertTrue(writer.flushOnce())

        // Revoked and re-sent in one batch: the new invite needs the old one closed first. The stray invite to a
        // missing group forces the change-by-change path.
        val second = GroupInviteData(group.uuid, "Bob")
        val stray = GroupInviteData(group.uuid, "Eve")
        invites.enqueue(first.id, InviteRecord(group.uuid, player, first, revokedAt = 2_000L, revokedBy = group.uuid))
        invites.enqueue(second.id, InviteRecord(group.uuid, player, second))
        invites.enqueue(stray.id, InviteRecord(UUID.randomUUID(), UUID.randomUUID(), stray))

        assertTrue(writer.flushOnce())
        val loaded = GroupRepository(TestDatabase.dataSource).loadAll().getValue(group.uuid)
        assertEquals(mapOf(player to second), loaded.invites)
    }

    @Test
    fun `changes after the shutdown flush are reported as lost`() {
        val logged = mutableListOf<String>()
        val writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics()) { message, _ -> logged += message }
        val channel = writer.register(RecordingDomain(rejected = emptySet()))
        writer.start()
        channel.enqueue("before", 1)

        assertTrue(writer.flushNow(5_000))
        assertTrue(logged.isEmpty())
        channel.enqueue("after", 2)
        writer.close()

        assertTrue(logged.single().contains("after"))
    }

    @Test
    fun `snapshot never misses a change moving to the flush`() {
        val writer = writer()
        val channel = writer.register(RecordingDomain(rejected = emptySet()))
        // The value the database would hold, updated before the flush commits, like a real commit
        val saved = AtomicInteger(0)
        val enqueued = AtomicInteger(0)
        val iterations = 200_000

        val flusher = thread {
            for (i in 1..iterations) {
                channel.enqueue("k", i)
                enqueued.set(i)
                val batch = channel.take()
                saved.set(batch.getValue("k"))
                channel.committed(batch)
            }
        }
        // A loader: take the snapshot, then query. Together they must show the latest change made before it began.
        var misses = 0
        while (flusher.isAlive) {
            val before = enqueued.get()
            val pending = channel.snapshot()["k"] ?: 0
            if (maxOf(pending, saved.get()) < before) misses++
        }
        flusher.join()

        assertEquals(0, misses)
    }
}
