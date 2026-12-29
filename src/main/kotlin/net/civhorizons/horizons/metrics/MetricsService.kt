package net.civhorizons.horizons.metrics

import io.prometheus.metrics.core.metrics.Counter
import io.prometheus.metrics.core.metrics.CounterWithCallback
import io.prometheus.metrics.core.metrics.GaugeWithCallback
import io.prometheus.metrics.core.metrics.Histogram
import io.prometheus.metrics.core.metrics.Info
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
class MetricsService(private val logSevere: (message: String, cause: Throwable) -> Unit) {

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
     *
     * [read] reports it each time the metrics are read, for each combination of
     * label values.
     *
     * It runs off the world threads, only touch what is safe to read.
     */
    fun gauge(name: String, help: String, vararg labels: String, read: (GaugeWithCallback.Callback) -> Unit) {
        val guard = ReadGuard(name)
        val gauge = GaugeWithCallback.builder().name(name).help(help).labelNames(*labels)
            .callback { callback -> guard.run { read(callback) } }
            .build()
        register(name, gauge)
    }

    /**
     * A count something else already keeps, which only goes up while the server runs. [read] works like in [gauge].
     */
    fun runningTotal(name: String, help: String, vararg labels: String, read: (CounterWithCallback.Callback) -> Unit) {
        val guard = ReadGuard(name)
        val counter = CounterWithCallback.builder().name(name).help(help).labelNames(*labels)
            .callback { callback -> guard.run { read(callback) } }
            .build()
        register(name, counter)
    }

    /**
     * Fixed facts, such as versions, by label.
     */
    fun info(name: String, help: String, facts: Map<String, String>) {
        val info = Info.builder().name(name).help(help).labelNames(*facts.keys.toTypedArray()).build()
        info.setLabelValues(*facts.values.toTypedArray())
        register(name, info)
    }

    /**
     * Add ready-made metrics that register themselves.
     */
    fun include(name: String, register: (PrometheusRegistry) -> Unit) = registering(name) { register(registry) }

    private fun register(name: String, collector: Collector) = registering(name) { registry.register(collector) }

    @Suppress("TooGenericExceptionCaught")
    private fun registering(name: String, register: () -> Unit) {
        try {
            register()
        } catch (e: Exception) {
            logSevere("The metric $name can't be registered, leaving it out", e)
        }
    }

    /**
     * Keeps a value that can't be read from taking the others down with it.
     */
    private inner class ReadGuard(private val name: String) {
        private val failed = AtomicBoolean()

        @Suppress("TooGenericExceptionCaught")
        fun run(read: () -> Unit) {
            try {
                read()
                failed.set(false)
            } catch (e: Exception) {
                if (!failed.getAndSet(true)) logSevere("Reading the metric $name failed", e)
            }
        }
    }

    private companion object {
        // Upper bounds in seconds
        val TIMING_BUCKETS =
            doubleArrayOf(0.001, 0.0025, 0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1.0, 2.5, 5.0, 10.0)
    }
}
