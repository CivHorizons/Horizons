package net.civhorizons.horizons.tasks

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.FORTIFIED
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.IRONCLAD
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BYPASS_OFF
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_FORTIFY
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_INFO
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_REINFORCE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.NEXT_BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.craft
import net.civhorizons.horizons.reinforcement.openBench
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.tasks.model.TaskId
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks.Companion.CRAFT_FORTIFIED
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks.Companion.CRAFT_IRONCLAD
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks.Companion.FORTIFY
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks.Companion.INSPECT
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks.Companion.REPAIR
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks.Companion.TAKE_BACK
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * What ticks off the tasks in the Reinforcement list.
 */
@Scenarios
class ReinforcementTasksScenarios : ScenarioSuite {

    @Scenario
    fun `inspecting counts for a reinforced block, but not for one that isn't`() = scenario {
        val player = puppet("Player", OWNER_SPOT)
        val group = player.createGroup("Keep")
        player.placeReinforced(STONE, BLOCK, group)
        player.place(STONE, NEXT_BLOCK)
        player.command("ri")
        player.expectChat(MODE_INFO)

        player.hit(NEXT_BLOCK)
        player.expectHitBlockNotReinforced()
        expectDone(player)
        player.hit(BLOCK)
        expectDone(player, INSPECT)
    }

    @Scenario
    fun `placing a block in fortify mode counts, but reinforcing one by hand doesn't`() = scenario {
        val player = puppet("Player", OWNER_SPOT)
        val group = player.createGroup("Keep")
        player.place(STONE, BLOCK)
        reinforceByHand(player, group.name, BASIC)
        expectReinforced(BLOCK, group, BASIC)
        pause(SETTLE)
        expectDone(player)

        player.give(BASIC)
        player.command("rf ${group.name} $BASIC")
        player.expectChat(MODE_FORTIFY)
        player.place(STONE, NEXT_BLOCK)
        removeWhenDone(NEXT_BLOCK)
        expectDone(player, FORTIFY)
    }

    @Scenario
    fun `taking back counts with bypass, but breaking a block that isn't reinforced doesn't`() = scenario {
        val player = puppet("Player", OWNER_SPOT)
        val group = player.createGroup("Keep")
        player.placeReinforced(STONE, BLOCK, group)
        player.place(STONE, NEXT_BLOCK)

        player.breakBlock(NEXT_BLOCK)
        expectBlock(NEXT_BLOCK, null)
        pause(SETTLE)
        expectDone(player)
        player.breakBlock(BLOCK)
        expectBlock(BLOCK, null)
        expectDone(player, TAKE_BACK)
    }

    @Scenario
    fun `repairing counts after damaging your own block, as the task says to`() = scenario {
        val player = puppet("Player", OWNER_SPOT)
        val group = player.createGroup("Keep")
        player.placeReinforced(STONE, BLOCK, group)

        player.command("rb")
        player.expectChat(BYPASS_OFF)
        player.hold(PICKAXE)
        player.hit(BLOCK)
        expectDamaged(BLOCK)
        endRepairDelay(BLOCK)
        reinforceByHand(player, group.name, BASIC)
        expectDamaged(BLOCK, damaged = false)
        expectDone(player, REPAIR)
    }

    @Scenario
    fun `upgrading isn't repairing, and counts as crafting what it took`() = scenario {
        val player = puppet("Player", OWNER_SPOT)
        val group = player.createGroup("Keep")
        player.placeReinforced(STONE, BLOCK, group)

        reinforceByHand(player, group.name, IRONCLAD)
        expectDone(player, CRAFT_IRONCLAD)
        player.hold(FORTIFIED)
        player.hit(BLOCK)
        expectDone(player, CRAFT_IRONCLAD, CRAFT_FORTIFIED)
    }

    @Scenario
    fun `crafting Ironclad and Fortified counts once they are made`() = scenario {
        val player = puppet("Player", OWNER_SPOT)
        player.place("Horizons_Bench_Reinforcement", BENCH)
        player.give("Ingredient_Bar_Iron", 2)
        player.give("Ingredient_Bar_Thorium", 1)
        player.give("Rock_Stone", 4)

        openBench(player, BENCH)
        craft(player, IRONCLAD)
        expectDone(player, CRAFT_IRONCLAD, within = CRAFT_TIME)
        craft(player, FORTIFIED)
        expectDone(player, CRAFT_IRONCLAD, CRAFT_FORTIFIED, within = CRAFT_TIME)
    }

    private fun HorizonsScenarioContext.reinforceByHand(player: Actor, group: String, material: String) {
        player.command("rr $group")
        player.expectChat(MODE_REINFORCE)
        player.hold(material)
        player.hit(BLOCK)
        removeWhenDone(BLOCK)
    }

    private fun HorizonsScenarioContext.expectDone(
        player: Actor,
        vararg done: TaskId,
        within: Duration = 2.seconds,
    ) = expectTasksDone(ReinforcementTasks.ID, player, done.toSet(), within)

    private companion object {
        val BENCH = pos(0, 1, 0)
        val SETTLE = 200.milliseconds
        val CRAFT_TIME = 10.seconds
    }
}
