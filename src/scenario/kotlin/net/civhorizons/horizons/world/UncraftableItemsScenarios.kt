package net.civhorizons.horizons.world

import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe
import com.hypixel.hytale.server.core.asset.type.item.config.Item
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Hytale's items for skipping travel or leaving the world, which no one can craft.
 */
@Scenarios
class UncraftableItemsScenarios : ScenarioSuite {

    @Scenario
    fun `no recipe crafts a Teleporter`() = noRecipeCrafts("Teleporter")

    @Scenario
    fun `no recipe crafts a Portal Device`() = noRecipeCrafts("Portal_Device")

    @Scenario
    fun `no recipe crafts a key for a Portal Device`() =
        noRecipeCrafts("PortalKey_Taiga", "PortalKey_Hederas_Lair", "PortalKey_Windsurf_Valley")

    private fun noRecipeCrafts(vararg items: String) = scenario {
        for (item in items) {
            expect("no recipe outputs $item") {
                if (Item.getAssetMap().getAsset(item) == null) fail("$item is not an item")
                val recipes = CraftingRecipe.getAssetMap().assetMap.values.filter { recipe ->
                    recipe.outputs.orEmpty().any { it.itemId == item }
                }
                if (recipes.isNotEmpty()) fail("$item is crafted by ${recipes.map { it.id }}")
            }
        }
    }
}
