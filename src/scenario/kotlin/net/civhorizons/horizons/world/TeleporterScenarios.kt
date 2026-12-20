package net.civhorizons.horizons.world

import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Hytale's Teleporter, which links to any warp on the server.
 */
@Scenarios
class TeleporterScenarios : ScenarioSuite {

    @Scenario
    fun `no recipe crafts a Teleporter`() = scenario {
        expect("no recipe outputs $TELEPORTER") {
            val recipes = CraftingRecipe.getAssetMap().assetMap.values.filter { recipe ->
                recipe.outputs.orEmpty().any { it.itemId == TELEPORTER }
            }
            if (recipes.isNotEmpty()) fail("$TELEPORTER is crafted by ${recipes.map { it.id }}")
        }
    }

    companion object {
        private const val TELEPORTER = "Teleporter"
    }
}
