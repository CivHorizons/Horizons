package net.civhorizons.horizons.world.event

import com.hypixel.hytale.assetstore.event.LoadedAssetsEvent
import com.hypixel.hytale.assetstore.map.DefaultAssetMap
import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe
import net.civhorizons.horizons.world.WorldModule

/**
 * Removes every recipe that makes one of [items], as recipes load.
 *
 * Removing the recipe asset rather than an item's `Recipe` field also catches the recipe Hytale generates from its
 * own copy of the item, which stays registered even when a mod's copy has no recipe.
 */
class UncraftableItemsListener(private val items: () -> Set<String>) {

    fun onRecipesLoaded(event: LoadedAssetsEvent<String, CraftingRecipe, DefaultAssetMap<String, CraftingRecipe>>) {
        val items = items()
        if (items.isEmpty()) return

        val removed = event.loadedAssets.values
            .filter { recipe -> recipe.outputs.orEmpty().any { it.itemId in items } }
            .map { it.id }
        if (removed.isEmpty()) return

        CraftingRecipe.getAssetStore().removeAssets(removed)
        WorldModule.LOGGER.atInfo().log("Removed recipes for uncraftable items: $removed")
    }
}
