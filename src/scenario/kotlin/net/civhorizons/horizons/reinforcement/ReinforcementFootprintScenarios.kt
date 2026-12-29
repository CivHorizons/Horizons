package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation
import net.civhorizons.horizons.ScenarioItems.BED
import net.civhorizons.horizons.ScenarioItems.TORCH
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Furniture that fills several blocks, placed so that part of it lands on a torch. The game lets a block replace a
 * torch, wherever in the furniture the torch is.
 *
 * The bed goes at [BLOCK]. The torch stands at [UNDER_BED], or at [UNDER_TURNED_BED], which only a turned bed reaches.
 */
@Scenarios
class ReinforcementFootprintScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger can't place a bed over a reinforced torch and is told why`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(TORCH, UNDER_BED, group)

        stranger.tryPlace(BED, BLOCK)
        expectBlock(UNDER_BED, TORCH)
        expectBlock(BLOCK, null)
        expectReinforced(UNDER_BED, group)
        expectDamaged(UNDER_BED, damaged = false)
        stranger.expectNotification(BREAK_REINFORCED)
    }

    @Scenario
    fun `a stranger can't place a turned bed over a reinforced torch`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(TORCH, UNDER_TURNED_BED, group)

        stranger.placeTurned(BED, BLOCK, Rotation.Ninety)
        expectBlock(UNDER_TURNED_BED, TORCH)
        expectBlock(BLOCK, null)
        stranger.expectHolding(BED)
        expectReinforced(UNDER_TURNED_BED, group)
        expectDamaged(UNDER_TURNED_BED, damaged = false)
        stranger.expectNotification(BREAK_REINFORCED)
    }

    @Scenario
    fun `a stranger places a bed beside a reinforced torch`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(TORCH, UNDER_TURNED_BED, group)

        stranger.place(BED, BLOCK)
        expectBlock(UNDER_TURNED_BED, TORCH)
        expectReinforced(UNDER_TURNED_BED, group)
    }

    @Scenario
    fun `a stranger places a bed over an unreinforced torch`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.place(TORCH, UNDER_BED)

        stranger.place(BED, BLOCK)
        expectBlock(UNDER_BED, BED)
    }

    @Scenario
    fun `a stranger places a turned bed over an unreinforced torch`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.place(TORCH, UNDER_TURNED_BED)

        stranger.placeTurned(BED, BLOCK, Rotation.Ninety)
        expectBlock(BLOCK, BED)
        expectBlock(UNDER_TURNED_BED, BED)
    }

    @Scenario
    fun `a bypassing member places a bed over their group's reinforced torch`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(TORCH, UNDER_BED, group)

        owner.place(BED, BLOCK)
        expectBlock(UNDER_BED, BED)
        expectNotReinforced(UNDER_BED)
    }

    private companion object {
        val UNDER_BED = BLOCK.offset(dz = 1)
        val UNDER_TURNED_BED = BLOCK.offset(dz = -1)
    }
}
