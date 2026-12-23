package net.civhorizons.horizons.metrics

import kotlin.test.Test
import kotlin.test.assertContains

class SystemMetricsTest {

    private class BorderSystem
    private class BreakSystem

    @Test
    fun `times are kept apart by world and system`() {
        val metricsApi = testMetrics()
        val metrics = SystemMetrics(metricsApi)
        val border = BorderSystem()

        metrics.record(border, "default", 2_000_000)
        metrics.record(border, "default", 3_000_000)
        metrics.record(border, "temporary", 1_000_000)
        metrics.record(BreakSystem(), "default", 4_000_000)

        val served = metricsApi.readOverHttp()
        assertContains(served, """horizons_system_seconds_count{system="BorderSystem",world="default"} 2""")
        assertContains(served, """horizons_system_seconds_sum{system="BorderSystem",world="default"} 0.005""")
        assertContains(served, """horizons_system_seconds_count{system="BorderSystem",world="temporary"} 1""")
        assertContains(served, """horizons_system_seconds_sum{system="BreakSystem",world="default"} 0.004""")
    }
}
