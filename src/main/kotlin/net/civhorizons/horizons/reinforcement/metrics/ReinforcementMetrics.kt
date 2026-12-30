package net.civhorizons.horizons.reinforcement.metrics

import net.civhorizons.horizons.metrics.MetricsService

/**
 * Metrics of what happens to reinforcements, labeled by the item id of their material.
 *
 * @param materials the materials to report as 0 until their first use
 */
class ReinforcementMetrics(metricsService: MetricsService, materials: Iterable<String>) {

    private val placed = metricsService.counter(
        "horizons_reinforcements_placed_total",
        "Reinforcements placed, including those that replaced another",
        "material",
    )
    private val hits = metricsService.counter(
        "horizons_reinforcement_hits_total",
        "Hits and explosions that damaged a reinforcement",
        "material",
    )
    private val broken = metricsService.counter(
        "horizons_reinforcements_broken_total",
        "Reinforcements broken through by damage, not those members took away",
        "material",
    )

    init {
        for (material in materials) {
            placed.initLabelValues(material)
            hits.initLabelValues(material)
            broken.initLabelValues(material)
        }
    }

    fun placed(material: String) = placed.labelValues(material).inc()

    /**
     * @param brokenThrough whether that was the last of its strength
     */
    fun damaged(material: String, brokenThrough: Boolean) {
        hits.labelValues(material).inc()
        if (brokenThrough) broken.labelValues(material).inc()
    }
}
