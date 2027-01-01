package net.civhorizons.horizons.tasks.data

import net.civhorizons.horizons.tasks.model.TaskTitle
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * The titles each player is still to be shown, one after another. Can be used from any thread.
 *
 * They belong to a connection, not a player. Hytale can report an old connection closing after the player is back on a
 * new one.
 */
class TaskTitles {

    private class Waiting {
        val titles = ConcurrentLinkedQueue<TaskTitle>()

        @Volatile
        var nextAt = 0L
    }

    private val waiting = ConcurrentHashMap<Any, Waiting>()

    fun add(connection: Any, title: TaskTitle) {
        waiting.computeIfAbsent(connection) { Waiting() }.titles += title
    }

    /**
     * Take the next title to show, or null if there is none or the last one is still on screen.
     */
    fun next(connection: Any, now: Long = System.currentTimeMillis()): TaskTitle? {
        val player = waiting[connection]?.takeIf { now >= it.nextAt } ?: return null
        return player.titles.poll()?.also { player.nextAt = now + SHOWN_MILLIS }
    }

    /**
     * Forget a connection that has closed.
     */
    fun forget(connection: Any) {
        waiting.remove(connection)
    }

    companion object {
        /**
         * How long each title has the screen to itself.
         */
        const val SHOWN_MILLIS = 4000L
    }
}
