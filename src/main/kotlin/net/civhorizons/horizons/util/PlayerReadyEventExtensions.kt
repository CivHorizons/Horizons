package net.civhorizons.horizons.util

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import com.hypixel.hytale.server.core.universe.PlayerRef

/**
 * Run [action] on the world thread for the player who finished joining, unless they have left by then.
 */
fun PlayerReadyEvent.onWorldThread(action: (PlayerRef) -> Unit) {
    val ref = playerRef
    val store = ref.store

    // Store access must happen on the world thread
    store.externalData.world.execute {
        if (!ref.isValid) return@execute
        store.getComponent(ref, PlayerRef.getComponentType())?.let(action)
    }
}
