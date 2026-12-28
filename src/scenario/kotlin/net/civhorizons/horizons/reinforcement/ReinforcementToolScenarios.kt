package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.protocol.InteractionType
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.DIRT
import net.civhorizons.horizons.ScenarioItems.HALF_STONE
import net.civhorizons.horizons.ScenarioItems.HAMMER
import net.civhorizons.horizons.ScenarioItems.HOE
import net.civhorizons.horizons.ScenarioItems.NEXT_STONE
import net.civhorizons.horizons.ScenarioItems.RIPE
import net.civhorizons.horizons.ScenarioItems.RIPE_WHEAT
import net.civhorizons.horizons.ScenarioItems.SICKLE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.ScenarioItems.TILLED_DIRT
import net.civhorizons.horizons.ScenarioItems.WHEAT
import net.civhorizons.horizons.ScenarioItems.WHOLE_HALF_STONE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BYPASS_OFF
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.NEXT_BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Tools and half blocks that change a block without breaking it. Only a player who could break a reinforced block at
 * once may change it with one.
 *
 * The block under test is at [BLOCK], with a crop growing on it at [CROP] in some. Its owner stands at [OWNER_SPOT],
 * and strangers next to them.
 */
@Suppress("TooManyFunctions")
@Scenarios
class ReinforcementToolScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger's hammer doesn't change a reinforced block with the primary button`() = scenario {
        expectHammerRefused(InteractionType.Primary)
    }

    @Scenario
    fun `a stranger's hammer doesn't change a reinforced block with the secondary button`() = scenario {
        expectHammerRefused(InteractionType.Secondary)
    }

    @Scenario
    fun `a stranger's hammer changes an unreinforced block with either button`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.place(STONE, BLOCK)
        owner.place(STONE, NEXT_BLOCK)
        stranger.hold(HAMMER)

        stranger.interact(InteractionType.Primary, BLOCK)
        expectBlock(BLOCK, NEXT_STONE)

        stranger.interact(InteractionType.Secondary, NEXT_BLOCK)
        expectBlock(NEXT_BLOCK, NEXT_STONE)
    }

    @Scenario
    fun `a bypassing member can hammer a reinforced block`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        owner.hold(HAMMER)
        owner.interact(InteractionType.Primary, BLOCK)
        expectBlock(BLOCK, NEXT_STONE)
        expectReinforced(BLOCK, group)
        expectDamaged(BLOCK, damaged = false)
    }

    @Scenario
    fun `with bypass off, a member can't hammer a reinforced block`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        turnBypassOff(owner)

        owner.hold(HAMMER)
        owner.interact(InteractionType.Primary, BLOCK)
        expectBlock(BLOCK, STONE)
        expectReinforced(BLOCK, group)
    }

    @Scenario
    fun `a stranger's hoe doesn't till reinforced dirt`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DIRT, BLOCK, group)

        stranger.hold(HOE)
        stranger.interact(InteractionType.Secondary, BLOCK)
        expectBlock(BLOCK, DIRT)
        stranger.expectHolding(HOE, worn = false)
        expectReinforced(BLOCK, group)
        expectDamaged(BLOCK, damaged = false)
    }

    @Scenario
    fun `a stranger's hoe tills unreinforced dirt`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.place(DIRT, BLOCK)

        stranger.hold(HOE)
        stranger.interact(InteractionType.Secondary, BLOCK)
        expectBlock(BLOCK, TILLED_DIRT)
        stranger.expectHolding(HOE, worn = true)
    }

    @Scenario
    fun `a bypassing member can till reinforced dirt`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DIRT, BLOCK, group)

        owner.hold(HOE)
        owner.interact(InteractionType.Secondary, BLOCK)
        expectBlock(BLOCK, TILLED_DIRT)
        expectReinforced(BLOCK, group)
        expectDamaged(BLOCK, damaged = false)
    }

    @Scenario
    fun `with bypass off, a member can't till reinforced dirt`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DIRT, BLOCK, group)
        turnBypassOff(owner)

        owner.hold(HOE)
        owner.interact(InteractionType.Secondary, BLOCK)
        expectBlock(BLOCK, DIRT)
        owner.expectHolding(HOE, worn = false)
    }

    @Scenario
    fun `a stranger can't complete a reinforced half block`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(HALF_STONE, BLOCK, group)

        stranger.hold(HALF_STONE, 2)
        stranger.interact(InteractionType.Secondary, BLOCK)
        expectBlock(BLOCK, HALF_STONE)
        stranger.expectHolding(HALF_STONE, quantity = 2)
        expectReinforced(BLOCK, group)
        expectDamaged(BLOCK, damaged = false)
    }

    @Scenario
    fun `a stranger can complete an unreinforced half block`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.place(HALF_STONE, BLOCK)

        stranger.hold(HALF_STONE, 2)
        stranger.interact(InteractionType.Secondary, BLOCK)
        expectBlock(BLOCK, WHOLE_HALF_STONE)
        stranger.expectHolding(HALF_STONE, quantity = 1)
    }

    @Scenario
    fun `a stranger's sickle doesn't harvest a reinforced ripe crop`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", CROP_SPOT)
        val group = owner.createGroup("Keep")
        growWheat(owner)
        reinforce(CROP, group)

        swingSickle(stranger)
        expectBlock(CROP, RIPE_WHEAT)
        stranger.expectHolding(SICKLE, worn = false)
        expectReinforced(CROP, group)
        expectDamaged(CROP, damaged = false)
    }

    @Scenario
    fun `a stranger's sickle harvests an unreinforced ripe crop`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", CROP_SPOT)
        growWheat(owner)

        swingSickle(stranger)
        eventually("the crop at $CROP is harvested", explain = { "It is ${blockAt(CROP)?.id}" }) {
            blockAt(CROP)?.id != RIPE_WHEAT
        }
        stranger.expectHolding(SICKLE, worn = true)
    }

    private fun HorizonsScenarioContext.expectHammerRefused(button: InteractionType) {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(HAMMER)
        stranger.interact(button, BLOCK)
        expectBlock(BLOCK, STONE)
        expectReinforced(BLOCK, group)
        expectDamaged(BLOCK, damaged = false)
    }

    private fun HorizonsScenarioContext.turnBypassOff(actor: Actor) {
        actor.command("rb")
        actor.expectChat(BYPASS_OFF)
    }

    private fun HorizonsScenarioContext.growWheat(farmer: Actor) {
        farmer.place(DIRT, BLOCK)
        farmer.place(WHEAT, CROP)
        setBlockState(CROP, RIPE)
        expectBlock(CROP, RIPE_WHEAT)
    }

    // A sickle cuts what its swing passes through, so the puppet stands close and looks at the crop
    private fun HorizonsScenarioContext.swingSickle(reaper: Actor) {
        reaper.hold(SICKLE)
        reaper.lookAt(CROP)
        reaper.interact(InteractionType.Primary, CROP)
    }

    private companion object {
        val CROP = pos(0, 2, 0)
        val CROP_SPOT = pos(0, 1, -2)
    }
}
