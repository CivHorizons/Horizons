package net.civhorizons.horizons.player.task

import com.hypixel.hytale.server.core.task.TaskRegistry
import net.civhorizons.horizons.player.PlayerModule
import net.civhorizons.horizons.player.data.PlayerSessions
import java.util.concurrent.TimeUnit

/**
 * Regularly records everyone online as seen.
 */
class LastSeenTask(private val sessions: PlayerSessions) {

    fun start(tasks: TaskRegistry) {
        tasks.scheduleWithFixedDelay(::tick, INTERVAL_SECONDS, INTERVAL_SECONDS, TimeUnit.SECONDS)
    }

    // A task that throws is never run again
    @Suppress("TooGenericExceptionCaught")
    private fun tick() {
        try {
            sessions.markSeen()
        } catch (e: Exception) {
            PlayerModule.LOGGER.atSevere().withCause(e).log("Recording who is online failed")
        }
    }

    private companion object {
        const val INTERVAL_SECONDS = 60L
    }
}
