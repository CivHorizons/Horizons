package net.civhorizons.horizons.welcome

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule

/**
 * Gives each new player the welcome book: what to expect from the alpha and how to get started.
 */
class WelcomeModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: WelcomeConfig by configFile("Config/Welcome", WelcomeConfig.CODEC)

    override fun setup() {
        horizons.playerModule.addNewPlayerListener(::giveBook)
    }

    private fun giveBook(ref: Ref<EntityStore>, store: Store<EntityStore>, playerRef: PlayerRef) {
        val config = config
        val book = config.bookItemStack(playerRef.username)?.takeIf { config.enabled } ?: return
        if (Item.getAssetMap().getAsset(book.itemId) == null) {
            LOGGER.atWarning().log("No %s item for the welcome book: is Books and Papers installed?", book.itemId)
            return
        }
        val inventory = InventoryComponent.getCombined(store, ref, *InventoryComponent.HOTBAR_STORAGE_BACKPACK)
        val remainder = inventory.addItemStack(book).remainder
        if (remainder != null && !remainder.isEmpty) {
            LOGGER.atWarning().log("%s's inventory had no room for the welcome book", playerRef.username)
        }
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("WelcomeModule")
    }
}
