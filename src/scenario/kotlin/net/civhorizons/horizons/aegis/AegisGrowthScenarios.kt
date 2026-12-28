package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.ScenarioItems.LARGE_CHEST
import net.civhorizons.horizons.ScenarioItems.WIDE_DOOR
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_PLACE
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT_BLOCK
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Blocks placed just outside a Vault's field that change shape to join one inside it: a chest becomes a large one, and
 * a wide door turns over a small door and the space above it.
 *
 * The members' block stands at [EDGE], the last spot in the field, and the next one is placed at [PAST_EDGE].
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

    private fun HorizonsScenarioContext.raiseVault(owner: Actor) =
        owner.placeReinforcedAegis(VAULT, VAULT_BLOCK, owner.createGroup("Keep"))

    private companion object {
        val EDGE = pos(4, 1, 0)
        val PAST_EDGE = pos(5, 1, 0)
        val MEMBER_SPOT = pos(3, 1, -3)
        val STRANGER_SPOT = pos(8, 1, 0)
    }
}
