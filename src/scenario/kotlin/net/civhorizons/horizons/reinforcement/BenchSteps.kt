package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.builtin.crafting.component.BenchBlock
import com.hypixel.hytale.builtin.crafting.window.BenchWindow
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.protocol.packets.window.CloseWindow
import com.hypixel.hytale.protocol.packets.window.CraftRecipeAction
import com.hypixel.hytale.protocol.packets.window.SendWindowAction
import com.hypixel.hytale.protocol.packets.window.TierUpgradeAction
import com.hypixel.hytale.protocol.packets.window.WindowAction
import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe
import com.hypixel.hytale.server.core.entity.entities.Player
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import kotlin.time.Duration.Companion.seconds

// Scenario steps for a player at a bench

private val UPGRADE_TIME = 10.seconds

// What a workbench's first upgrade takes, which makes it one block taller
internal val WORKBENCH_UPGRADE =
    mapOf("Ingredient_Bar_Copper" to 30, "Ingredient_Bar_Iron" to 20, "Ingredient_Fabric_Scrap_Linen" to 20)

/**
 * Open the bench at [at]. The game only opens one at a time, so close any other first.
 */
internal fun HorizonsScenarioContext.openBench(actor: Actor, at: Pos) {
    val before = openBenches(actor)
    if (before.isNotEmpty()) fail("${actor.name} already has a bench open: $before")
    actor.interact(InteractionType.Use, at)
    expect("${actor.name} has the bench at $at open") { bench(actor) }
}

internal fun HorizonsScenarioContext.closeBench(actor: Actor) = action("${actor.name} closes its bench") {
    actor.puppet.connection.send(CloseWindow(bench(actor).id))
    onWorld {}
    val left = openBenches(actor)
    if (left.isNotEmpty()) fail("It still has $left open")
}

internal fun HorizonsScenarioContext.bench(actor: Actor): BenchWindow {
    val benches = openBenches(actor)
    return benches.singleOrNull() ?: fail("It has $benches open")
}

private fun HorizonsScenarioContext.openBenches(actor: Actor): List<BenchWindow> =
    actor.puppet.onWorld { ref, store ->
        checkNotNull(store.getComponent(ref, Player.getComponentType())).windowManager.windows
            .filterIsInstance<BenchWindow>()
    }.await()

internal fun HorizonsScenarioContext.upgrade(actor: Actor) =
    action("${actor.name} upgrades its bench") { press(actor, TierUpgradeAction()) }

/**
 * Press craft in the bench [actor] has open. Recipes that take time are only queued.
 */
internal fun HorizonsScenarioContext.craft(actor: Actor, itemId: String, quantity: Int = 1) =
    action("${actor.name} crafts $quantity $itemId") {
        val recipe = CraftingRecipe.getAssetMap().assetMap.values.single { it.primaryOutput?.itemId == itemId }
        press(actor, CraftRecipeAction(recipe.id, quantity))
    }

// The server handles the button on the world thread, so waiting for that thread waits for it to be handled
internal fun HorizonsScenarioContext.press(actor: Actor, button: WindowAction) {
    actor.puppet.connection.send(SendWindowAction(bench(actor).id, button))
    onWorld {}
}

internal fun HorizonsScenarioContext.expectTier(at: Pos, tier: Int) {
    var found: Int? = null
    eventually("the bench at $at is tier $tier", within = UPGRADE_TIME, explain = { "It is tier $found" }) {
        found = onWorld { blockEntityAt(at, BenchBlock.getComponentType())?.tierLevel }
        found == tier
    }
}
