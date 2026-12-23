package net.civhorizons.horizons.database.metrics

import net.civhorizons.horizons.metrics.readOverHttp
import kotlin.test.Test
import kotlin.test.assertContains
import net.civhorizons.horizons.metrics.testMetrics

class SectionLoadMetricsTest {

    @Test
    fun `loaders share metrics, each under its own label`() {
        val metrics = testMetrics()
        val loads = SectionLoadMetrics(metrics)
        val reinforcement = loads.of("Reinforcement")
        loads.of("Surveillance")
        repeat(3) { reinforcement.requested() }
        reinforcement.retried(3)
        reinforcement.received(2)
        reinforcement.applied(requestedAtNanos = 0, nowNanos = 2_000_000_000)

        val body = metrics.readOverHttp()

        assertContains(body, "horizons_sections_waiting{data=\"Reinforcement\"} 1.0")
        assertContains(body, "horizons_sections_waiting{data=\"Surveillance\"} 0.0")
        assertContains(body, "horizons_section_load_retries_total{data=\"Reinforcement\"} 3.0")
        assertContains(body, "horizons_section_load_seconds_sum{data=\"Reinforcement\"} 2.0")
        assertContains(body, "horizons_section_load_seconds_count{data=\"Surveillance\"} 0")
    }
}
