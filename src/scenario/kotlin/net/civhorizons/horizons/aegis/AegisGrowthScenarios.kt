package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.ScenarioItems.LARGE_CHEST
import net.civhorizons.horizons.ScenarioItems.WIDE_DOOR
import net.civhorizons.horizons.ScenarioItems.WORKBENCH
import net.civhorizons.horizons.aegis.AegisScenarioValues.BELOW
import net.civhorizons.horizons.aegis.AegisScenarioValues.BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.PEDESTAL
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_PLACE
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT_BLOCK
import net.civhorizons.horizons.reinforcement.WORKBENCH_UPGRADE
import net.civhorizons.horizons.reinforcement.expectTier
import net.civhorizons.horizons.reinforcement.openBench
import net.civhorizons.horizons.reinforcement.upgrade
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Blocks just outside a field that change shape to reach into it: a chest becomes a large one, a wide door turns over a
 * small door and the space above it, and an upgraded workbench is taller.
 *
 * For a Vault, the members' block stands at [EDGE], the last spot in the field, and the next one is placed at
 * [PAST_EDGE]. The Citadel stands as in [CitadelScenarios].
 */
@Scenarios
class AegisGrowthScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger's wide door doesn't turn into a Vault's field and they are told why`() = scenario {
        val owner = puppet("Owner", MEMBER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseVault(owner)
        owner.place(DOOR, EDGE)

        stranger.tryPlace(WIDE_DOOR, PAST_EDGE)
        stranger.expectChat(STOPPED_PLACE)
        expectBlock(PAST_EDGE, WIDE_DOOR)
        expectBlock(EDGE, DOOR)
        expectBlock(EDGE.offset(dy = 2), null)
        expectAegis(VAULT_BLOCK, worn = true)
    }

    @Scenario
    fun `a stranger's chest doesn't take over the chest beside it in a Vault's field`() = scenario {
        val owner = puppet("Owner", MEMBER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseVault(owner)
        owner.place(CHEST, EDGE)

        stranger.tryPlace(CHEST, PAST_EDGE)
        stranger.expectChat(STOPPED_PLACE)
        expectBlock(PAST_EDGE, CHEST)
        expectBlock(EDGE, CHEST)
    }

    @Scenario
    fun `members' blocks still join up across the edge of their Vault's field`() = scenario {
        val owner = puppet("Owner", MEMBER_SPOT)
        raiseVault(owner)
        owner.place(CHEST, EDGE)

        owner.tryPlace(CHEST, PAST_EDGE)
        expectBlock(EDGE, LARGE_CHEST)
        expectBlock(PAST_EDGE, LARGE_CHEST)
        owner.expectNoChat(STOPPED_PLACE)
        expectAegis(VAULT_BLOCK, worn = false)
    }

    @Scenario
    fun `a stranger's workbench doesn't upgrade into the Citadel's field above it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", CITADEL_STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        stranger.place(WORKBENCH, BELOW)
        WORKBENCH_UPGRADE.forEach { (item, count) -> stranger.give(item, count) }

        openBench(stranger, BELOW)
        upgrade(stranger)
        stranger.expectChat(STOPPED_PLACE)
        expectTier(BELOW, 1)
        WORKBENCH_UPGRADE.forEach { (item, count) -> stranger.expectCarrying(item, count) }
        expectAegis(BLOCK, worn = true)
    }

    private fun HorizonsScenarioContext.raiseVault(owner: Actor) =
        owner.placeReinforcedAegis(VAULT, VAULT_BLOCK, owner.createGroup("Keep"))

    private companion object {
        val EDGE = pos(4, 1, 0)
        val PAST_EDGE = pos(5, 1, 0)
        val MEMBER_SPOT = pos(3, 1, -3)
        val STRANGER_SPOT = pos(8, 1, 0)

        // In reach of BELOW
        val CITADEL_STRANGER_SPOT = pos(3, 1, 6)
    }
}
