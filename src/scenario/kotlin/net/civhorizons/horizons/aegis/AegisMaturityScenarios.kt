package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisScenarioValues.BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.INSIDE
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.PEDESTAL
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STRANGER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * A new Aegis growing to full strength, shown with a Citadel: how it grows, and how wear carries through it.
 *
 * Set up as in [CitadelScenarios].
 */
@Scenarios
class AegisMaturityScenarios : ScenarioSuite {

    @Scenario
    fun `a new Citadel starts at a tenth of its strength and grows to full over a day`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        val full = aegis.config.citadel.strength

        expectAegisStrength(BLOCK, full * 0.1f)
        ageAegis(BLOCK, 12f)
        expectAegisStrength(BLOCK, full * 0.55f)
        ageAegis(BLOCK, 12f)
        expectAegisStrength(BLOCK, full)
    }

    @Scenario
    fun `a worn young Citadel keeps growing, with the wear taken off`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        val full = aegis.config.citadel.strength

        check(!stranger.tryPlace(STONE, INSIDE)) { "The young Citadel didn't stop the stranger" }
        ageAegis(BLOCK, 24f)
        expectAegisStrength(BLOCK, full - 1f)
    }

    @Scenario
    fun `a young Citadel worn to nothing stays down as it grows`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        setAegisStrength(BLOCK, 0.5f)

        check(!stranger.tryPlace(STONE, INSIDE)) { "The last of its strength didn't stop the stranger" }
        ageAegis(BLOCK, 24f)
        expectAegisStrength(BLOCK, 0f)
        stranger.place(STONE, INSIDE)
    }
}
