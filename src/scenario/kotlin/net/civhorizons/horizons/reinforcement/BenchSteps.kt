package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.builtin.crafting.component.BenchBlock
import com.hypixel.hytale.builtin.crafting.window.BenchWindow
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.protocol.packets.window.SendWindowAction
import com.hypixel.hytale.protocol.packets.window.TierUpgradeAction
import com.hypixel.hytale.protocol.packets.window.WindowAction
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

internal fun HorizonsScenarioContext.openBench(actor: Actor, at: Pos) {
    actor.interact(InteractionType.Use, at)
    expect("${actor.name} has the bench at $at open") { bench(actor) }
}

internal fun HorizonsScenarioContext.bench(actor: Actor): BenchWindow = actor.puppet.onWorld { ref, store ->
    val windows = checkNotNull(store.getComponent(ref, Player.getComponentType())).windowManager.windows
    checkNotNull(windows.filterIsInstance<BenchWindow>().singleOrNull()) { "It has $windows open" }
}.await()

internal fun HorizonsScenarioContext.upgrade(actor: Actor) =
    action("${actor.name} upgrades its bench") { press(actor, TierUpgradeAction()) }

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
