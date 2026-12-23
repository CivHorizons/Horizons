package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_THROUGH
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BYPASS_OFF
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_REINFORCE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.REINFORCE_DONE
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.seconds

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
        expectCracks(BLOCK)
    }

    @Scenario
    fun `the cracks on a damaged reinforcement don't fade`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        repeat(3) { stranger.hit(BLOCK) }
        expectCracks(BLOCK)

        // Vanilla starts healing a block 5 seconds after its last hit
        pause(10.seconds)
        expectCracks(BLOCK)
    }

    @Scenario
    fun `a damaged chest keeps its cracks when it's opened`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)

        stranger.hold(PICKAXE)
        repeat(3) { stranger.hit(BLOCK) }
        expectCracks(BLOCK)

        owner.use(BLOCK)
        pause(1.seconds)
        expectCracks(BLOCK)
    }

    @Scenario
    fun `topping up a damaged reinforcement clears its cracks`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        repeat(3) { stranger.hit(BLOCK) }
        expectCracks(BLOCK)

        owner.command("rr ${group.name}")
        owner.expectChat(MODE_REINFORCE)
        owner.hold(BASIC)
        owner.hit(BLOCK)
        owner.expectChat(REINFORCE_DONE)
        expectDamaged(BLOCK, damaged = false)
        expectCracks(BLOCK, cracked = false)
    }

    @Scenario
    fun `a bypassing member can mine their own damaged block`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        stranger.hit(BLOCK)
        expectCracks(BLOCK)

        owner.hold(PICKAXE)
        owner.hitUntilBroken(BLOCK, maxHits = 20)
        expectBlock(BLOCK, null)
        expectNotReinforced(BLOCK)
    }
}
