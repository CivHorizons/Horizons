package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.protocol.InteractionType
import net.civhorizons.horizons.ScenarioItems.BUCKET
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.ScenarioItems.TORCH
import net.civhorizons.horizons.ScenarioItems.WATER_BUCKET
import net.civhorizons.horizons.ScenarioItems.WATER_SOURCE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Water and reinforced blocks. Water washes some blocks away, such as torches and crops. A bucket can be emptied into
 * the space of a block that doesn't fill it, such as a door.
 *
 * Water isn't cleared away between scenarios, so each has a world of its own. The block under test is at [BLOCK].
 */
@Scenarios
class ReinforcementFluidScenarios : ScenarioSuite {

    @Scenario(ownWorld = true)
    fun `flowing water doesn't wash away a reinforced torch`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(TORCH, BLOCK, group)
        owner.place(TORCH, OTHER_TORCH)

        // The spring is as far from both, so once one torch is gone the water has reached the other too
        setFluid(SPRING, WATER_SOURCE)
        expectBlock(OTHER_TORCH, null)
        advanceTicks(SOAK_TICKS)
        expectBlock(BLOCK, TORCH)
        expectReinforced(BLOCK, group)
        expectDamaged(BLOCK, damaged = false)
    }

    @Scenario(ownWorld = true)
    fun `flowing water washes away an unreinforced torch`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        owner.place(TORCH, BLOCK)

        setFluid(SPRING, WATER_SOURCE)
        expectBlock(BLOCK, null)
    }

    @Scenario(ownWorld = true)
    fun `a stranger can't pour a bucket into a reinforced door's space`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DOOR, BLOCK, group)

        stranger.hold(WATER_BUCKET)
        stranger.interact(InteractionType.Secondary, BLOCK)
        expectFluid(BLOCK, null)
        stranger.expectHolding(WATER_BUCKET)
        expectReinforced(BLOCK, group)
        expectDamaged(BLOCK, damaged = false)
    }

    @Scenario(ownWorld = true)
    fun `a stranger can pour a bucket into an unreinforced door's space`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.place(DOOR, BLOCK)

        stranger.hold(WATER_BUCKET)
        stranger.interact(InteractionType.Secondary, BLOCK)
        expectFluid(BLOCK, WATER_SOURCE)
        stranger.expectHolding(BUCKET)
    }

    @Scenario(ownWorld = true)
    fun `a bypassing member can pour a bucket into a reinforced door's space`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DOOR, BLOCK, group)

        owner.hold(WATER_BUCKET)
        owner.interact(InteractionType.Secondary, BLOCK)
        expectFluid(BLOCK, WATER_SOURCE)
        owner.expectHolding(BUCKET)
        expectReinforced(BLOCK, group)
    }

    private companion object {
        val SPRING = pos(1, 1, 0)
        val OTHER_TORCH = pos(2, 1, 0)

        // Water flows about twice a second, at 30 ticks a second
        const val SOAK_TICKS = 90
    }
}
