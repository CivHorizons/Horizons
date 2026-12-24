package net.civhorizons.horizons.player.event

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.player.PlayerModule
import net.civhorizons.horizons.player.PlayerService
import net.civhorizons.horizons.player.WelcomeConfig

/**
 * Records players when they first join, and gives them the welcome book.
 */
class FirstJoinListener(private val service: PlayerService, private val config: WelcomeConfig) {

    fun onPlayerReady(event: PlayerReadyEvent) {
        val ref = event.playerRef
        val store = ref.store

        // Store access must happen on the world thread
        store.externalData.world.execute {
            if (!ref.isValid) return@execute
            val playerRef = store.getComponent(ref, PlayerRef.getComponentType()) ?: return@execute

            if (service.join(playerRef.uuid)) {
                giveWelcomeBook(ref, store, playerRef)
            }
        }
    }

    private fun giveWelcomeBook(ref: Ref<EntityStore>, store: Store<EntityStore>, playerRef: PlayerRef) {
        val book = config.bookItemStack(playerRef.username)?.takeIf { config.enabled } ?: return
        if (Item.getAssetMap().getAsset(book.itemId) == null) {
            PlayerModule.LOGGER.atWarning()
                .log("No %s item for the welcome book: is Books and Papers installed?", book.itemId)
            return
        }
        val inventory = InventoryComponent.getCombined(store, ref, *InventoryComponent.HOTBAR_STORAGE_BACKPACK)
        val remainder = inventory.addItemStack(book).remainder
        if (remainder != null && !remainder.isEmpty) {
            // If this happens, something is wrong.
            PlayerModule.LOGGER.atWarning().log("%s's inventory had no room for the welcome book", playerRef.username)
        }
    }
}
