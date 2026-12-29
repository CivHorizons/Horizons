package net.civhorizons.horizons.database.metrics

import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.metrics.MetricsService
import java.util.concurrent.TimeUnit

/**
 * Metrics of [DatabaseWriter], with changes labeled by domain.
 *
 * @param pending how many changes of each domain are not yet saved
 */
class WriterMetrics(metricsService: MetricsService, pending: () -> Map<String, Int>) {

    private val flushes =
        metricsService.timing("horizons_database_flush_seconds", "Time taken to save pending changes")
    private val failures =
        metricsService.counter("horizons_database_flush_failures_total", "Times saving pending changes failed")
    private val rejections = metricsService.counter(
        "horizons_database_rejected_changes_total",
        "Changes the database refused, now lost",
        "domain",
    )

    init {
        metricsService.gauge("horizons_database_pending_changes", "Changes not yet saved", "domain") {
            pending().forEach { (domain, count) -> it.call(count.toDouble(), domain) }
        }
    }

    /**
     * Report [domain]'s rejected changes as 0 until the first one.
     */
    fun registered(domain: String) {
        rejections.labelValues(domain)
    }

    fun flushed(nanos: Long) = flushes.observe(nanos.toDouble() / TimeUnit.SECONDS.toNanos(1))

    fun failed() = failures.inc()

    fun rejected(domain: String, changes: Int) = rejections.labelValues(domain).inc(changes.toLong())
}
