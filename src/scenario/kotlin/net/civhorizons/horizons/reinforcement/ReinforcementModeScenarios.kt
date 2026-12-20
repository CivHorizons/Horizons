package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.ERROR_NO_GROUP
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.ERROR_UNKNOWN_GROUP
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.ERROR_UNKNOWN_MATERIAL
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.FORTIFY_OUT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.INFO_NONE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.INFO_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_FORTIFY
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_INFO
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_REINFORCE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.REINFORCE_DONE
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * The fortify, reinforce and info modes, and their commands.
 *
 * The block under test is at 0, 1, 0. Its group's members stand behind it, at z = -3, and strangers beside them.
 */
class ReinforcementModeScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("fortify mode reinforces each placed block and uses one material") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Keep", owner)
            clearInventory(owner)
            give(owner, BASIC, 3)

            command(owner, "rf ${group.name} $BASIC")
            expectChat(owner, MODE_FORTIFY)
            removeWhenDone(0, 1, 0)
            place(owner, STONE, 0, 1, 0)

            expectReinforced(0, 1, 0, group, BASIC)
            expectCarrying(owner, BASIC, 2)
        },

        scenario("fortify mode with no material left refuses the placement") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Keep", owner)
            clearInventory(owner)

            command(owner, "rf ${group.name} $BASIC")
            expectChat(owner, MODE_FORTIFY)
            removeWhenDone(0, 1, 0)
            val placed = tryPlace(owner, STONE, 0, 1, 0)

            expectChat(owner, FORTIFY_OUT)
            expect("the block wasn't placed") { if (placed) fail("It was") }
            expectBlock(0, 1, 0, null)
        },

        scenario("reinforce mode reinforces a hit block with the held material") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Keep", owner)
            place(owner, STONE, 0, 1, 0)
            clearInventory(owner)

            command(owner, "rr ${group.name}")
            expectChat(owner, MODE_REINFORCE)
            removeWhenDone(0, 1, 0)
            hold(owner, BASIC, 2)
            hit(owner, 0, 1, 0)

            expectChat(owner, REINFORCE_DONE)
            expectReinforced(0, 1, 0, group, BASIC)
            expectCarrying(owner, BASIC, 1)
            expectBlock(0, 1, 0, STONE)
        },

        scenario("hitting with a different material replaces the reinforcement and refunds the old one") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Keep", owner)
            placeReinforced(owner, STONE, 0, 1, 0, group)
            clearInventory(owner)

            command(owner, "rr ${group.name}")
            expectChat(owner, MODE_REINFORCE)

            // The same material on an undamaged reinforcement changes nothing and only describes it
            hold(owner, BASIC)
            hit(owner, 0, 1, 0)
            expectChat(owner, INFO_REINFORCED)
            expectCarrying(owner, BASIC, 1)

            hold(owner, REINFORCED)
            hit(owner, 0, 1, 0)
            expectChat(owner, REINFORCE_DONE)
            expectReinforced(0, 1, 0, group, REINFORCED)
            expectCarrying(owner, REINFORCED, 0)
            expectCarrying(owner, BASIC, 1)
        },

        scenario("info mode reports a block's reinforcement without damaging it") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", 2, 1, -3)
            val group = createGroup("Keep", owner)
            placeReinforced(owner, STONE, 0, 1, 0, group)
            place(owner, STONE, 2, 1, 0)

            command(stranger, "ri")
            expectChat(stranger, MODE_INFO)
            hold(stranger, PICKAXE)

            hit(stranger, 0, 1, 0)
            expectChat(stranger, INFO_REINFORCED)
            expect("the reinforcement is at full strength") {
                val reinforcement = reinforcementAt(0, 1, 0) ?: fail("It is gone")
                if (reinforcement.health < reinforcement.maxHealth) fail("It is at ${reinforcement.health}")
            }

            hit(stranger, 2, 1, 0)
            expectChat(stranger, INFO_NONE)
            expectBlock(2, 1, 0, STONE)
        },

        scenario("mode commands with no group or an unknown one explain why") {
            val owner = puppet("Owner", -2, 1, -3)

            command(owner, "rr")
            expectChat(owner, ERROR_NO_GROUP)
            expectPage(owner, "ReinforcementPage")
            closePage(owner)

            command(owner, "rf NoSuchGroup")
            expectChat(owner, ERROR_UNKNOWN_GROUP)

            val group = createGroup("Keep", owner)
            command(owner, "rf ${group.name} Not_A_Material")
            expectChat(owner, ERROR_UNKNOWN_MATERIAL)

            expect("${owner.name} is in no mode") {
                val mode = reinforcements.players[owner.uuid].mode
                if (mode != Mode.NONE) fail("It is in $mode")
            }
        },
    )
}
