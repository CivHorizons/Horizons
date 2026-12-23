package net.civhorizons.horizons.metrics

import io.prometheus.metrics.core.metrics.Counter
import io.prometheus.metrics.core.metrics.GaugeWithCallback
import io.prometheus.metrics.core.metrics.Histogram
import io.prometheus.metrics.model.registry.Collector
import io.prometheus.metrics.model.registry.PrometheusRegistry
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Prometheus Metrics
 *
 * Standard naming convention for labels: `horizons_` or `hytale_` e.g. `horizons_database_flush_seconds`.
 *
 * Use labels with low cardinality.
 */
class Metrics(private val logSevere: (message: String, cause: Throwable) -> Unit) {

    internal val registry = PrometheusRegistry()

    /**
     * Counts how often something happens.
     */
    fun counter(name: String, help: String, vararg labels: String): Counter =
        Counter.builder().name(name).help(help).labelNames(*labels)
            .withoutExemplars()
            .build()
            .also { register(name, it) }

    /**
     * Records how long something takes, in seconds.
     */
    fun timing(name: String, help: String, vararg labels: String): Histogram =
        Histogram.builder().name(name).help(help).labelNames(*labels)
            .classicOnly()
            .classicUpperBounds(*TIMING_BUCKETS)
            .withoutExemplars()
            .build()
            .also { register(name, it) }

    /**
     * A value that goes up and down.
     */
    @Suppress("TooGenericExceptionCaught")
    fun gauge(name: String, help: String, vararg labels: String, read: (GaugeWithCallback.Callback) -> Unit) {
        val failed = AtomicBoolean()
        val gauge = GaugeWithCallback.builder().name(name).help(help).labelNames(*labels)
            .callback { callback ->
                // One failing value must not take the others down with it
                try {
                    read(callback)
                    failed.set(false)
                } catch (e: Exception) {
                    if (!failed.getAndSet(true)) logSevere("Reading the metric $name failed", e)
                }
            }
            .build()
        register(name, gauge)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun register(name: String, collector: Collector) {
        try {
            registry.register(collector)
        } catch (e: Exception) {
            logSevere("The metric $name can't be registered, leaving it out", e)
        }
    }

    private companion object {
        // Upper bounds in seconds
        val TIMING_BUCKETS =
            doubleArrayOf(0.001, 0.0025, 0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1.0, 2.5, 5.0, 10.0)
    }
}
