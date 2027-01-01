package net.civhorizons.horizons.menu.data

import java.util.concurrent.ConcurrentHashMap

/**
 * Who is being told how to open the menu, once each time they join the server.
 *
 * Each prompt belongs to a connection, not a player. Hytale can report an old connection closing after the player is
 * back on a new one.
 */
class MenuPrompts {

    // When each prompt ends. Kept once it has, so changing worlds doesn't bring it back.
    private val ends = ConcurrentHashMap<Any, Long>()

    /**
     * Start telling the player on [connection], unless they have been told since they joined.
     */
    fun start(connection: Any, now: Long = System.currentTimeMillis()) {
        ends.putIfAbsent(connection, now + DURATION_MILLIS)
    }

    fun isShown(connection: Any, now: Long = System.currentTimeMillis()): Boolean =
        ends[connection]?.let { now < it } == true

    /**
     * Stop telling a player who has found the menu.
     */
    fun dismiss(connection: Any) {
        ends.replace(connection, 0)
    }

    /**
     * Forget a connection that has closed.
     */
    fun forget(connection: Any) {
        ends.remove(connection)
    }

    companion object {
        const val DURATION_MILLIS = 30_000L
    }
}
