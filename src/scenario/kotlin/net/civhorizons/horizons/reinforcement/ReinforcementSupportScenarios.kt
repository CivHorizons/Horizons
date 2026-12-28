package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Breaking the block that holds up a reinforced one. A small chest needs a block under it, and breaks without one.
 *
 * The chest under test is at [CHEST_SPOT], on an unreinforced stone at [SUPPORT]. An unreinforced chest beside it, at
 * [OTHER_CHEST] on [OTHER_SUPPORT], falls when its stone goes, which shows the game has dealt with both.
 */
@Scenarios
class ReinforcementSupportScenarios : ScenarioSuite {

    @Scenario
    fun `a reinforced chest stays when a stranger breaks the block under it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.place(STONE, SUPPORT)
        owner.placeReinforced(CHEST, CHEST_SPOT, group)
        owner.place(STONE, OTHER_SUPPORT)
        owner.place(CHEST, OTHER_CHEST)

        stranger.hold(PICKAXE)
        stranger.hitUntilBroken(SUPPORT)
        stranger.hitUntilBroken(OTHER_SUPPORT)
        expectBlock(OTHER_CHEST, null)
        expectBlock(CHEST_SPOT, CHEST)
        expectReinforced(CHEST_SPOT, group)
        expectDamaged(CHEST_SPOT, damaged = false)
    }

    @Scenario
    fun `an unreinforced chest breaks when the block under it does`() = scenario {
        val stranger = puppet("Stranger", OWNER_SPOT)
        stranger.place(STONE, SUPPORT)
        stranger.place(CHEST, CHEST_SPOT)

        stranger.hold(PICKAXE)
        stranger.hitUntilBroken(SUPPORT)
        expectBlock(CHEST_SPOT, null)
    }

    @Scenario
    fun `a chest its reinforcement held up falls once the reinforcement is gone`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.place(STONE, SUPPORT)
        owner.placeReinforced(CHEST, CHEST_SPOT, group)
        owner.place(STONE, OTHER_SUPPORT)
        owner.place(CHEST, OTHER_CHEST)

        stranger.hold(PICKAXE)
        stranger.hitUntilBroken(SUPPORT)
        stranger.hitUntilBroken(OTHER_SUPPORT)
        expectBlock(OTHER_CHEST, null)
        expectBlock(CHEST_SPOT, CHEST)

        removeReinforcement(CHEST_SPOT)
        expectBlock(CHEST_SPOT, null)
    }

    private companion object {
        val SUPPORT = pos(0, 1, 0)
        val CHEST_SPOT = pos(0, 2, 0)
        val OTHER_SUPPORT = pos(2, 1, 0)
        val OTHER_CHEST = pos(2, 2, 0)
    }
}
