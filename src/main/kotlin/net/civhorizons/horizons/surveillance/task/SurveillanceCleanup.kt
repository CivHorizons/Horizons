package net.civhorizons.horizons.surveillance.task

import net.civhorizons.horizons.surveillance.SurveillanceConfig
import net.civhorizons.horizons.surveillance.SurveillanceModule
import net.civhorizons.horizons.surveillance.data.SurveillanceRepository
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Regularly trims old and excess log entries, and wipes the logs of blocks left alone too long.
 */
class SurveillanceCleanup(
    private val repository: SurveillanceRepository,
    private val config: SurveillanceConfig,
) : AutoCloseable {

    private val executor = Executors.newSingleThreadScheduledExecutor {
        Thread(it, "Horizons-SurveillanceCleanup").apply { isDaemon = true }
    }

    fun start() {
        val interval = config.cleanupIntervalMinutes.toLong().coerceAtLeast(1)
        executor.scheduleWithFixedDelay(::cleanUp, interval, interval, TimeUnit.MINUTES)
    }

    // An exception would end the schedule
    @Suppress("TooGenericExceptionCaught")
    private fun cleanUp() {
        try {
            val now = System.currentTimeMillis()
            val result = repository.cleanup(
                expireBefore = now - config.retentionDays * DAY_MS,
                maxEntries = config.maxLogEntries,
                abandonedBefore = now - (config.dormantAfterDays + config.deactivateAfterDays) * DAY_MS,
            )
            if (result.total > 0) {
                SurveillanceModule.LOGGER.atInfo().log(
                    "Removed %d surveillance log entries: %d expired, %d over the limit, %d of abandoned blocks",
                    result.total, result.expired, result.overflow, result.abandoned,
                )
            }
        } catch (e: Exception) {
            SurveillanceModule.LOGGER.atSevere().withCause(e).log("Cleaning up surveillance logs failed")
        }
    }

    override fun close() {
        executor.shutdownNow()
    }

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
