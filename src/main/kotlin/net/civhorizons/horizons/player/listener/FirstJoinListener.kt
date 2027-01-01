package net.civhorizons.horizons.player.listener

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.player.PlayerModule
import net.civhorizons.horizons.player.PlayerService
import net.civhorizons.horizons.player.WelcomeConfig
import net.civhorizons.horizons.util.onWorldThread

/**
 * Records players and their names when they join, and gives them the welcome book the first time.
 */
class FirstJoinListener(private val service: PlayerService, private val config: WelcomeConfig) {

    fun onPlayerReady(event: PlayerReadyEvent) = event.onWorldThread { playerRef ->
        if (service.join(playerRef.uuid, playerRef.username)) {
            giveWelcomeBook(event.playerRef, playerRef)
        }
    }

    private fun giveWelcomeBook(ref: Ref<EntityStore>, playerRef: PlayerRef) {
        val book = config.bookItemStack(playerRef.username)?.takeIf { config.enabled } ?: return
        if (Item.getAssetMap().getAsset(book.itemId) == null) {
            PlayerModule.LOGGER.atWarning()
                .log("No %s item for the welcome book: is Books and Papers installed?", book.itemId)
            return
        }
        val inventory = InventoryComponent.getCombined(ref.store, ref, *InventoryComponent.HOTBAR_STORAGE_BACKPACK)
        val remainder = inventory.addItemStack(book).remainder
        if (remainder != null && !remainder.isEmpty) {
            // If this happens, something is wrong.
            PlayerModule.LOGGER.atWarning().log("%s's inventory had no room for the welcome book", playerRef.username)
        }
    }
}
