package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_THROUGH
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BYPASS_OFF
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Breaking reinforced blocks, by hand, with bypass and by explosion.
 *
 * The block under test is at [BLOCK]. Its owner stands behind it, at [OWNER_SPOT], and strangers next to them.
 */
@Scenarios
class ReinforcementBreakScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger's hit damages the reinforcement, not the block`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        val broke = stranger.hit(BLOCK)
        expect("the hit didn't break the block") { if (broke) fail("It broke") }
        expectBlock(BLOCK, STONE)
        expectDamaged(BLOCK)
    }

    @Scenario
    fun `a stranger breaks through a Basic reinforcement after enough hits`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        val hits = stranger.hitUntilBroken(BLOCK)
        stranger.expectChat(BREAK_THROUGH)
        expectBlock(BLOCK, null)
        expectNotReinforced(BLOCK)
        expect("it took more than one hit") { if (hits <= 1) fail("It took $hits") }
    }

    @Scenario
    fun `a bypassing member breaks their block at once and gets the material back`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        owner.clearInventory()

        owner.breakBlock(BLOCK)
        expectBlock(BLOCK, null)
        expectNotReinforced(BLOCK)
        owner.expectCarrying(BASIC, 1)
    }

    @Scenario
    fun `with bypass off, a member has to break through like anyone else`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        owner.command("rb")
        owner.expectChat(BYPASS_OFF)

        owner.breakBlock(BLOCK)
        owner.expectChat(BREAK_REINFORCED)
        expectBlock(BLOCK, STONE)

        owner.hold(PICKAXE)
        owner.hit(BLOCK)
        expectDamaged(BLOCK)
    }

    @Scenario
    fun `an explosion damages the reinforcement and shields the block behind it`() = scenario {
        val owner = puppet("Owner", pos(-6, 1, -6))
        val group = owner.createGroup("Keep")
        val behind = BLOCK.offset(dz = 1)
        val exposed = pos(-2, 1, -2)
        owner.placeReinforced(STONE, BLOCK, group)
        owner.place(STONE, behind)
        owner.place(STONE, exposed)

        explode(BLOCK.offset(dz = -2), radius = 4, power = 10f)

        expectBlock(exposed, null)
        expectBlock(BLOCK, STONE)
        expectBlock(behind, STONE)
        expectDamaged(BLOCK)
    }
}
