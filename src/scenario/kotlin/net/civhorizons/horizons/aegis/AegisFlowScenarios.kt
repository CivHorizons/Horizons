package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.WATER_SOURCE
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_PLACE
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT_BLOCK
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Water beside and above a Vault's field, which doesn't flow in.
 *
 * The field ends at [INSIDE_EDGE]. Water springs up at [SPRING], as far from there as from [AWAY], so once it is at the
 * one it would be at the other. Water isn't cleared away between scenarios, so each has a world of its own.
 */
@Scenarios
class AegisFlowScenarios : ScenarioSuite {

    @Scenario(ownWorld = true)
    fun `water beside a Vault's field doesn't flow in`() = scenario {
        raiseVault()

        setFluid(SPRING, WATER_SOURCE)
        expectWet(AWAY)
        advanceTicks(SOAK_TICKS)
        expectWet(OUTSIDE_EDGE)
        expectFluid(INSIDE_EDGE, null)
        expectAegis(VAULT_BLOCK, worn = false)
    }

    @Scenario(ownWorld = true)
    fun `water above a Vault's field doesn't fall in`() = scenario {
        raiseVault()

        setFluid(OVERHEAD, WATER_SOURCE)
        expectWet(OVERHEAD.offset(dy = -1))
        advanceTicks(SOAK_TICKS)
        expectFluid(OVERHEAD.offset(dy = -2), null)
        expectFluid(OVERHEAD.offset(dy = -3), null)
    }

    @Scenario(ownWorld = true)
    fun `water above a Vault's field doesn't add to what flows inside`() = scenario {
        raiseVault().place(STONE, LEDGE)
        // It runs off the ledge on every side, right under the field's top
        setFluid(LEDGE.offset(dy = 1), WATER_SOURCE)
        val stream = LEDGE.offset(dx = 1, dy = 1)
        expectWet(stream)
        val level = fluidLevelAt(stream)

        setFluid(stream.offset(dy = 2), WATER_SOURCE)
        expectWet(stream.offset(dy = 1))
        advanceTicks(SOAK_TICKS)
        expect("the water at $stream is no fuller") {
            val found = fluidLevelAt(stream)
            if (found != level) fail("It went from $level to $found")
        }
    }

    @Scenario(ownWorld = true)
    fun `water inside a Vault's field flows, and out of it too`() = scenario {
        raiseVault()

        setFluid(INSIDE_EDGE.offset(dx = -1), WATER_SOURCE)
        expectWet(INSIDE_EDGE)
        expectWet(OUTSIDE_EDGE)
    }

    @Scenario(ownWorld = true)
    fun `water flows into a Vault's field that is down`() = scenario {
        val stranger = puppet("Stranger", AWAY)
        raiseVault()
        // The last attempt a field stops brings it down
        setAegisStrength(VAULT_BLOCK, 0.5f)
        stranger.tryPlace(STONE, INSIDE_EDGE)
        stranger.expectChat(STOPPED_PLACE)

        setFluid(SPRING, WATER_SOURCE)
        expectWet(INSIDE_EDGE)
    }

    private fun HorizonsScenarioContext.raiseVault(): Actor {
        val owner = puppet("Owner", OWNER_SPOT)
        owner.placeReinforcedAegis(VAULT, VAULT_BLOCK, owner.createGroup("Keep"))
        return owner
    }

    private fun HorizonsScenarioContext.expectWet(at: Pos) =
        eventually("there is water at $at", explain = { "It is dry" }) { fluidAt(at) != null }

    private companion object {
        val INSIDE_EDGE = pos(4, 1, 0)
        val OUTSIDE_EDGE = pos(5, 1, 0)
        val SPRING = pos(6, 1, 0)
        val AWAY = pos(8, 1, 0)

        // Two blocks over the top of the field
        val OVERHEAD = pos(2, 7, 0)

        // One block below the top of the field
        val LEDGE = pos(2, 4, 0)

        // Water flows about twice a second, at 30 ticks a second
        const val SOAK_TICKS = 90
    }
}
