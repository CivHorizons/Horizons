package net.civhorizons.horizons.database.metrics

import com.zaxxer.hikari.metrics.IMetricsTracker
import com.zaxxer.hikari.metrics.MetricsTrackerFactory
import com.zaxxer.hikari.metrics.PoolStats
import net.civhorizons.horizons.metrics.MetricsService
import java.util.concurrent.TimeUnit

/**
 * Metrics of the connection pool.
 */
class PoolMetrics(private val metricsService: MetricsService) : MetricsTrackerFactory {

    private val wait =
        metricsService.timing("horizons_database_connection_wait_seconds", "Time taken to get a database connection")
    private val timeouts = metricsService.counter(
        "horizons_database_connection_timeouts_total",
        "Times no database connection came free in time",
    )

    override fun create(poolName: String, stats: PoolStats): IMetricsTracker {
        metricsService.gauge("horizons_database_connections", "Open database connections", "state") {
            it.call(stats.activeConnections.toDouble(), "active")
            it.call(stats.idleConnections.toDouble(), "idle")
        }
        return object : IMetricsTracker {
            override fun recordConnectionAcquiredNanos(elapsedAcquiredNanos: Long) =
                wait.observe(elapsedAcquiredNanos.toDouble() / TimeUnit.SECONDS.toNanos(1))

            override fun recordConnectionTimeout() = timeouts.inc()
        }
    }
}
