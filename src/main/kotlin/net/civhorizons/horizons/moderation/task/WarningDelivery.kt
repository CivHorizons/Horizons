package net.civhorizons.horizons.moderation.task

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent
import com.hypixel.hytale.server.core.task.TaskRegistry
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.Universe
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.moderation.ModerationModule
import net.civhorizons.horizons.moderation.ModerationService
import net.civhorizons.horizons.moderation.ui.WarningPage
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Shows players the warnings they haven't confirmed yet, as soon as nothing else is on their screen.
 */
class WarningDelivery(private val service: ModerationService) {

    private val waiting: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    fun start(tasks: TaskRegistry) {
        tasks.scheduleWithFixedDelay(::tick, INTERVAL_SECONDS, INTERVAL_SECONDS, TimeUnit.SECONDS)
    }

    /**
     * Show [player] their unconfirmed warnings now, or once they can see them. Does nothing if they are offline, so
     * call it again when they join.
     */
    fun deliver(player: UUID) = deliver(player, reopen = false)

    /**
     * [deliver] to a player who joined or changed worlds. One who had their warnings open is shown them again, as
     * the page may not have stayed on their screen.
     */
    fun deliverAfterReady(player: UUID) = deliver(player, reopen = true)

    private fun deliver(player: UUID, reopen: Boolean) {
        if (service.getRecord(player).unconfirmedWarnings().isEmpty()) return
        waiting += player
        tryShow(player, reopen)
    }

    private fun tick() = waiting.forEach { tryShow(it, reopen = false) }

    // A task that throws is never run again, and one player's world closing mustn't keep the others waiting
    @Suppress("TooGenericExceptionCaught")
    private fun tryShow(player: UUID, reopen: Boolean) {
        try {
            val playerRef = Universe.get().getPlayer(player)
            if (playerRef == null) {
                waiting -= player
                return
            }
            // Not there while they change worlds
            val ref = playerRef.reference ?: return
            ref.store.externalData.world.execute { if (ref.isValid && player in waiting) show(ref, playerRef, reopen) }
        } catch (e: Exception) {
            ModerationModule.LOGGER.atSevere().withCause(e).log("Showing %s their warnings failed", player)
        }
    }

    private fun show(ref: Ref<EntityStore>, playerRef: PlayerRef, reopen: Boolean) {
        val store = ref.store
        val player = store.getComponent(ref, Player.getComponentType()) ?: return
        // Taking the place of the death screen would respawn them, and of another page would lose what they typed
        val page = player.pageManager.customPage
        val isBusy = store.getComponent(ref, DeathComponent.getComponentType()) != null ||
            player.windowManager.windows.isNotEmpty() || (page != null && !(reopen && page is WarningPage))
        if (isBusy) return
        waiting -= playerRef.uuid
        // They may have confirmed it on a page that was already open
        if (service.getRecord(playerRef.uuid).unconfirmedWarnings().isNotEmpty()) {
            player.pageManager.openCustomPage(ref, store, WarningPage(playerRef, service))
        }
    }

    private companion object {
        const val INTERVAL_SECONDS = 3L
    }
}
