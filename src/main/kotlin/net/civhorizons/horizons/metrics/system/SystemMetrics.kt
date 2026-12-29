package net.civhorizons.horizons.metrics.system

import com.hypixel.hytale.server.core.universe.world.World
import net.civhorizons.horizons.metrics.MetricsService
import net.civhorizons.horizons.metrics.server.ServerMetrics.Companion.worldLabel
import java.util.concurrent.TimeUnit

/**
 * How long the Horizons systems take.
 */
class SystemMetrics(metricsService: MetricsService) {

    private val times = metricsService.timing(
        "horizons_system_seconds",
        "Time a Horizons system took, for each tick it ran or event it handled",
        "world",
        "system",
    )

    fun record(system: Any, world: World, nanos: Long) = record(system, worldLabel(world), nanos)

    internal fun record(system: Any, world: String, nanos: Long) =
        times.labelValues(world, nameOf(system)).observe(nanos.toDouble() / TimeUnit.SECONDS.toNanos(1))

    /**
     * The name of the system's class, with the one it is nested in, if any. By itself, that could be just "Ticking".
     */
    private fun nameOf(system: Any): String = system.javaClass.name.substringAfterLast('.').replace('$', '.')
}
