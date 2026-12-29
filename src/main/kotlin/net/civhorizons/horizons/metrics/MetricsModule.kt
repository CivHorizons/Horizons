package net.civhorizons.horizons.metrics

import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.metrics.server.MetricsEndpoint
import net.civhorizons.horizons.metrics.server.ServerMetrics
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TickTimeSystem

/**
 * Prometheus Metrics Module
 */
class MetricsModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: MetricsConfig by configFile("Config/Metrics", MetricsConfig.CODEC)

    val service = MetricsService { message, cause -> LOGGER.atSevere().withCause(cause).log(message) }

    val systemMetrics = SystemMetrics(service)

    private var endpoint: MetricsEndpoint? = null

    @Suppress("TooGenericExceptionCaught")
    override fun setup() {
        try {
            val config = config
            if (!config.enabled) return

            ServerMetrics(service).register(horizons.manifest.version.toString())
            horizons.entityStoreRegistry.registerSystem(TickTimeSystem(systemMetrics, EntityStore::getWorld))
            horizons.chunkStoreRegistry.registerSystem(TickTimeSystem(systemMetrics, ChunkStore::getWorld))

            endpoint = MetricsEndpoint(service, config.address, config.port)
            LOGGER.atInfo().log("Serving metrics at http://${config.address}:${config.port}/metrics")
        } catch (e: Exception) {
            LOGGER.atSevere().withCause(e).log("Metrics can't be served")
        }
    }

    override fun shutdown() {
        endpoint?.close()
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("MetricsModule")
    }
}
