package net.civhorizons.horizons.database

import net.civhorizons.horizons.groups.GroupRepository
import net.civhorizons.horizons.groups.GroupWriteDomain
import net.civhorizons.horizons.groups.resource.GroupComponent
import net.civhorizons.horizons.reinforcement.ReinforcementChange
import net.civhorizons.horizons.reinforcement.ReinforcementKey
import net.civhorizons.horizons.reinforcement.ReinforcementRepository
import net.civhorizons.horizons.reinforcement.ReinforcementWriteDomain
import net.civhorizons.horizons.reinforcement.SectionPos
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import java.sql.Connection
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DatabaseWriterTest {

        private val world = UUID.randomUUID()

    @BeforeTest
    fun reset() = TestDatabase.reset()

    private fun writer() = DatabaseWriter(TestDatabase.dataSource, 1000, TestDatabase::logSevere)

    private fun reinforcement(group: UUID, health: Float) =
        BlockReinforcement(group, "Stone", health, 10f, "Rock_Stone", 1_000L)

    @Test
    fun `changes to one key collapse into the latest`() {
        val writer = writer()
        val groups = writer.register(GroupWriteDomain)
        val group = GroupComponent.createDefault("First", UUID.randomUUID(), "Alice")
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
        val group = GroupComponent.createDefault("Owners", UUID.randomUUID(), "Alice")

        // Queued in the opposite order to registration, in the same batch
        val key = ReinforcementKey(world, 1, 2, 3)
        reinforcements.enqueue(key, ReinforcementChange.Upsert(reinforcement(group.uuid, 5f)))
        groups.enqueue(group.uuid, group.deepCopy())

        assertTrue(writer.flushOnce())
        val loaded = ReinforcementRepository(TestDatabase.dataSource).loadSections(world, listOf(SectionPos(0, 0, 0)))
        assertEquals(5f, loaded.getValue(SectionPos(0, 0, 0)).values.single().health)
    }

    @Test
    fun `a failed flush is put back without overwriting newer changes`() {
        val writer = DatabaseWriter(TestDatabase.dataSource, 1000, TestDatabase::logSevere)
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
            val group = GroupComponent.createDefault("Group $it", UUID.randomUUID(), "Alice")
            groups.enqueue(group.uuid, group)
        }
        writer.start()

        assertTrue(writer.flushNow(5_000))
        assertEquals(3, GroupRepository(TestDatabase.dataSource).loadAll().size)
        writer.close()
    }
}
