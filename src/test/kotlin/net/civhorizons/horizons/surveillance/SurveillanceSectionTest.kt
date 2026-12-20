package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.reinforcement.component.BlockPos
import net.civhorizons.horizons.surveillance.component.SurveillanceSection
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SurveillanceSectionTest {

    private val group = UUID.randomUUID()

    private fun block(name: String) = SurveillanceBlock(
        UUID.randomUUID(), SurveillanceKind.SENTRY, group, name, 0L, 0L,
    )

    @Test
    fun `changes made while loading win over what loads`() {
        val section = SurveillanceSection()
        val added = BlockPos(1, 2, 3)
        val removed = BlockPos(4, 5, 6)
        val untouched = BlockPos(7, 8, 9)
        val newer = block("Newer")
        section.put(added, newer)
        section.remove(removed)

        section.fill(mapOf(added to block("Older"), removed to block("Removed"), untouched to block("Kept")))

        assertFalse(section.isLoading)
        assertEquals(newer, section[added])
        assertNull(section[removed])
        assertEquals("Kept", section[untouched]?.name)
    }

    @Test
    fun `unsaved changes win over database rows when loading`() {
        val rows = mapOf(BlockPos(0, 0, 0) to block("Row"), BlockPos(1, 0, 0) to block("Deleted"))
        val pending = mapOf(
            BlockPos(0, 0, 0) to SurveillanceChange.Upsert(block("Pending")),
            BlockPos(1, 0, 0) to SurveillanceChange.Delete,
        )
        val merged = SurveillanceLoader.merge(rows, pending)
        assertEquals(setOf(BlockPos(0, 0, 0)), merged.keys)
        assertEquals("Pending", merged.getValue(BlockPos(0, 0, 0)).name)
    }
}
