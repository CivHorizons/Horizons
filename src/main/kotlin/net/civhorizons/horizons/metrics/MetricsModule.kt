package net.civhorizons.horizons.metrics

import com.hypixel.hytale.server.core.util.Config
import net.civhorizons.horizons.Horizons

/**
 * Prometheus Metrics Module
 */
class MetricsModule(private val horizons: Horizons, private val configHandle: Config<MetricsConfig>) {

    val config: MetricsConfig get() = configHandle.get()

    val metrics = Metrics { message, cause -> LOGGER.atSevere().withCause(cause).log(message) }

    private var endpoint: MetricsEndpoint? = null

    @Suppress("TooGenericExceptionCaught")
    fun setup() {
        LOGGER.atInfo().log("Metrics module starting...")
        try {
            configHandle.save()

            val config = config
            if (!config.enabled) return

            ServerMetrics(metrics).register(horizons.manifest.version.toString())

            endpoint = MetricsEndpoint(metrics, config.address, config.port)
            LOGGER.atInfo().log("Serving metrics at http://${config.address}:${config.port}/metrics")
        } catch (e: Exception) {
            LOGGER.atSevere().withCause(e).log("Metrics can't be served")
        }
    }

    fun shutdown() {
        endpoint?.close()
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("MetricsModule")
    }
}
