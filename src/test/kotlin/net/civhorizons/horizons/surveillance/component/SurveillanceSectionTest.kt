package net.civhorizons.horizons.surveillance.component

import net.civhorizons.horizons.surveillance.model.SurveillanceBlock
import net.civhorizons.horizons.surveillance.model.SurveillanceKind
import net.civhorizons.horizons.util.BlockPos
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
}
