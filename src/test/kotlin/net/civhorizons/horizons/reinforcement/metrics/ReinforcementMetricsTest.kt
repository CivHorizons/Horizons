package net.civhorizons.horizons.reinforcement.metrics

import net.civhorizons.horizons.metrics.readOverHttp
import net.civhorizons.horizons.metrics.testMetrics
import kotlin.test.Test
import kotlin.test.assertContains

class ReinforcementMetricsTest {

    private val service = testMetrics()
    private val metrics = ReinforcementMetrics(service, listOf("Basic", "Fortified"))

    @Test
    fun `counts by material`() {
        metrics.placed("Basic")
        metrics.placed("Basic")
        metrics.damaged("Basic", brokenThrough = false)
        metrics.damaged("Basic", brokenThrough = true)

        val read = service.readOverHttp()

        assertContains(read, """horizons_reinforcements_placed_total{material="Basic"} 2.0""")
        assertContains(read, """horizons_reinforcement_hits_total{material="Basic"} 2.0""")
        assertContains(read, """horizons_reinforcements_broken_total{material="Basic"} 1.0""")
    }

    @Test
    fun `reports unused materials as 0`() {
        val read = service.readOverHttp()

        assertContains(read, """horizons_reinforcements_placed_total{material="Fortified"} 0.0""")
        assertContains(read, """horizons_reinforcement_hits_total{material="Fortified"} 0.0""")
        assertContains(read, """horizons_reinforcements_broken_total{material="Fortified"} 0.0""")
    }
}
