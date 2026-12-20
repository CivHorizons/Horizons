package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_THROUGH
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BYPASS_OFF
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * Breaking reinforced blocks, by hand, with bypass and by explosion.
 *
 * The block under test is at 0, 1, 0. Its group's members stand behind it, at z = -3, and strangers beside them.
 */
class ReinforcementBreakScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("a stranger's hit damages the reinforcement, not the block") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", 2, 1, -3)
            val group = createGroup("Keep", owner)
            placeReinforced(owner, STONE, 0, 1, 0, group)

            hold(stranger, PICKAXE)
            val broke = hit(stranger, 0, 1, 0)
            expect("the hit didn't break the block") { if (broke) fail("It broke") }
            expectBlock(0, 1, 0, STONE)
            expect("the reinforcement lost strength") {
                val reinforcement = reinforcementAt(0, 1, 0) ?: fail("It is gone")
                if (reinforcement.health >= reinforcement.maxHealth) fail("It is at full strength")
            }
        },

        scenario("a stranger breaks through a Basic reinforcement after enough hits") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", 2, 1, -3)
            val group = createGroup("Keep", owner)
            placeReinforced(owner, STONE, 0, 1, 0, group)

            hold(stranger, PICKAXE)
            val hits = hitUntilBroken(stranger, 0, 1, 0)
            expectChat(stranger, BREAK_THROUGH)
            expectBlock(0, 1, 0, null)
            expectNotReinforced(0, 1, 0)
            expect("it took more than one hit") { if (hits <= 1) fail("It took $hits") }
        },

        scenario("a bypassing member breaks their block at once and gets the material back") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Keep", owner)
            placeReinforced(owner, STONE, 0, 1, 0, group)
            clearInventory(owner)

            breakBlock(owner, 0, 1, 0)
            expectBlock(0, 1, 0, null)
            expectNotReinforced(0, 1, 0)
            expectCarrying(owner, BASIC, 1)
        },

        scenario("with bypass off, a member has to break through like anyone else") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Keep", owner)
            placeReinforced(owner, STONE, 0, 1, 0, group)

            command(owner, "rb")
            expectChat(owner, BYPASS_OFF)

            breakBlock(owner, 0, 1, 0)
            expectChat(owner, BREAK_REINFORCED)
            expectBlock(0, 1, 0, STONE)

            hold(owner, PICKAXE)
            hit(owner, 0, 1, 0)
            expect("${owner.name}'s hit took strength off the reinforcement") {
                val reinforcement = reinforcementAt(0, 1, 0) ?: fail("It is gone")
                if (reinforcement.health >= reinforcement.maxHealth) fail("It is at full strength")
            }
        },

        scenario("an explosion damages the reinforcement and shields the block behind it") {
            val owner = puppet("Owner", -6, 1, -6)
            val group = createGroup("Keep", owner)
            placeReinforced(owner, STONE, 0, 1, 0, group)
            place(owner, STONE, 0, 1, 1)
            place(owner, STONE, -2, 1, -2)

            explode(0, 1, -2, radius = 4, power = 10f)

            expectBlock(-2, 1, -2, null)
            expectBlock(0, 1, 0, STONE)
            expectBlock(0, 1, 1, STONE)
            expect("the reinforcement lost strength") {
                val reinforcement = reinforcementAt(0, 1, 0) ?: fail("It is gone")
                if (reinforcement.health >= reinforcement.maxHealth) fail("It is at full strength")
            }
        },
    )
}
