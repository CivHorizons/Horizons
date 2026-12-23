package net.civhorizons.horizons.metrics

import com.hypixel.hytale.server.core.universe.world.World
import net.civhorizons.horizons.metrics.ServerMetrics.Companion.worldLabel
import java.util.concurrent.TimeUnit

/**
 * How long the Horizons systems take.
 */
class SystemMetrics(metricsApi: MetricsAPI) {

    private val times = metricsApi.timing(
        "horizons_system_seconds",
        "Time a Horizons system took, for each tick it ran or event it handled",
        "world",
        "system",
    )

    fun record(system: Any, world: World, nanos: Long) = record(system, worldLabel(world), nanos)

    internal fun record(system: Any, world: String, nanos: Long) =
        times.labelValues(world, system.javaClass.simpleName)
            .observe(nanos.toDouble() / TimeUnit.SECONDS.toNanos(1))
}
