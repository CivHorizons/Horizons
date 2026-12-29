package net.civhorizons.horizons.metrics.server

import net.civhorizons.horizons.metrics.server.ServerMetrics.Companion.TEMPORARY_WORLDS
import net.civhorizons.horizons.metrics.server.ServerMetrics.Companion.combineByLabel
import net.civhorizons.horizons.metrics.server.ServerMetrics.Companion.worldLabel
import kotlin.test.Test
import kotlin.test.assertEquals

class ServerMetricsTest {

    @Test
    fun `lasting worlds are labelled by name, and temporary ones share a label`() {
        assertEquals("default", worldLabel("default", deletedAfterUse = false))
        assertEquals(TEMPORARY_WORLDS, worldLabel("portal", deletedAfterUse = true))
        assertEquals(TEMPORARY_WORLDS, worldLabel("instance-Dungeon-2f6e2acb", deletedAfterUse = false))
    }

    @Test
    fun `worlds sharing a label are combined into one value`() {
        val values = listOf("default" to 1.0, TEMPORARY_WORLDS to 2.0, TEMPORARY_WORLDS to 5.0)

        assertEquals(mapOf("default" to 1.0, TEMPORARY_WORLDS to 7.0), values.combineByLabel(Double::plus))
        assertEquals(mapOf("default" to 1.0, TEMPORARY_WORLDS to 5.0), values.combineByLabel(::maxOf))
    }
}
