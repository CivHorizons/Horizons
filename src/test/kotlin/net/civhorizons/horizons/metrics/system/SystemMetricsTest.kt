package net.civhorizons.horizons.metrics.system

import net.civhorizons.horizons.metrics.readOverHttp
import net.civhorizons.horizons.metrics.testMetrics
import kotlin.test.Test
import kotlin.test.assertContains

private class BorderSystem

class SystemMetricsTest {

    private class BreakSystem

    @Test
    fun `times are kept apart by world and system, nested or not`() {
        val metricsService = testMetrics()
        val metrics = SystemMetrics(metricsService)
        val border = BorderSystem()

        metrics.record(border, "default", 2_000_000)
        metrics.record(border, "default", 3_000_000)
        metrics.record(border, "temporary", 1_000_000)
        metrics.record(BreakSystem(), "default", 4_000_000)

        val served = metricsService.readOverHttp()
        assertContains(served, """horizons_system_seconds_count{system="BorderSystem",world="default"} 2""")
        assertContains(served, """horizons_system_seconds_sum{system="BorderSystem",world="default"} 0.005""")
        assertContains(served, """horizons_system_seconds_count{system="BorderSystem",world="temporary"} 1""")
        val nested = "SystemMetricsTest.BreakSystem"
        assertContains(served, """horizons_system_seconds_sum{system="$nested",world="default"} 0.004""")
    }
}
