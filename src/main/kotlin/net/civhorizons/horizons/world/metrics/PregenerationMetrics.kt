package net.civhorizons.horizons.world.metrics

import net.civhorizons.horizons.metrics.MetricsService
import net.civhorizons.horizons.world.pregeneration.PregenerationService

/**
 * Metrics of [PregenerationService]. The chunks of a finished run stay until the next one or a restart.
 */
class PregenerationMetrics(metricsService: MetricsService, service: PregenerationService) {

    init {
        metricsService.gauge("horizons_pregeneration_running", "Whether the world is being pregenerated") {
            it.call(if (service.run?.paused == false) 1.0 else 0.0)
        }
        metricsService.gauge("horizons_pregeneration_chunks", "Chunks of the area being pregenerated", "state") {
            val progress = service.run?.queue?.progress() ?: service.finished ?: return@gauge
            it.call(progress.existing.toDouble(), "existing")
            it.call(progress.generated.toDouble(), "generated")
            it.call(progress.failed.toDouble(), "failed")
            it.call(progress.remaining.toDouble(), "remaining")
        }
    }
}
