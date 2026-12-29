package net.civhorizons.horizons.database.metrics

import net.civhorizons.horizons.database.section.SectionLoader
import net.civhorizons.horizons.metrics.MetricsService
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Metrics of every [SectionLoader], labeled by the data it loads.
 */
class SectionLoadMetrics(metricsService: MetricsService) {

    private val times = metricsService.timing(
        "horizons_section_load_seconds",
        "Time from asking for a chunk section's data until it is in the world",
        "data",
    )
    private val retries = metricsService.counter(
        "horizons_section_load_retries_total",
        "Chunk sections whose data failed to load and was asked for again",
        "data",
    )
    private val waiting = ConcurrentHashMap<String, AtomicInteger>()

    init {
        metricsService.gauge("horizons_sections_waiting", "Chunk sections waiting for data from the database", "data") {
            waiting.forEach { (data, count) -> it.call(count.get().toDouble(), data) }
        }
    }

    fun of(data: String) = Loader(data)

    inner class Loader internal constructor(data: String) {
        private val time = times.labelValues(data)
        private val retry = retries.labelValues(data)
        private val count = waiting.computeIfAbsent(data) { AtomicInteger() }

        fun requested() {
            count.incrementAndGet()
        }

        fun received(sections: Int) {
            count.addAndGet(-sections)
        }

        fun applied(requestedAtNanos: Long, nowNanos: Long) =
            time.observe((nowNanos - requestedAtNanos).toDouble() / TimeUnit.SECONDS.toNanos(1))

        fun retried(sections: Int) = retry.inc(sections.toLong())
    }
}
