package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisScenarioValues.BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.INSIDE
import net.civhorizons.horizons.aegis.AegisScenarioValues.INSIDE_2
import net.civhorizons.horizons.aegis.AegisScenarioValues.INSIDE_3
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.PEDESTAL
import net.civhorizons.horizons.aegis.AegisScenarioValues.SECOND_BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.SECOND_PEDESTAL
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_PLACE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STRANGER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * An Aegis's wear cooldown, shown with Citadels: after taking wear, a field still stops attempts, but the next closest
 * field takes their wear, or none does.
 *
 * Set up as in [CitadelScenarios]. Each Citadel is aged to full strength first, so only wear changes it. The scenarios
 * rely on the cooldown lasting longer than a few attempts take.
 */
@Scenarios
class AegisCooldownScenarios : ScenarioSuite {

    @Scenario
    fun `a Citadel cooling down still stops a stranger, but takes no more wear`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        ageAegis(BLOCK, 24f)
        val full = aegis.config.citadel.strength

        check(!stranger.tryPlace(STONE, INSIDE)) { "The Citadel didn't stop the stranger" }
        stranger.expectNotification(STOPPED_PLACE)
        check(!stranger.tryPlace(STONE, INSIDE_2)) { "The Citadel cooling down didn't stop the stranger" }
        expectAegisStrength(BLOCK, full - 1f)
    }

    @Scenario
    fun `once its cooldown is over, a Citadel takes wear again`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        ageAegis(BLOCK, 24f)
        val full = aegis.config.citadel.strength

        check(!stranger.tryPlace(STONE, INSIDE)) { "The Citadel didn't stop the stranger" }
        endAegisCooldown(BLOCK)
        check(!stranger.tryPlace(STONE, INSIDE_2)) { "The Citadel didn't stop the stranger again" }
        expectAegisStrength(BLOCK, full - 2f)
    }

    @Scenario
    fun `while the nearest Citadel cools down, the next nearest takes the wear`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        owner.place(STONE, SECOND_PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, SECOND_BLOCK, group)
        ageAegis(BLOCK, 24f)
        ageAegis(SECOND_BLOCK, 24f)
        val full = aegis.config.citadel.strength

        check(!stranger.tryPlace(STONE, INSIDE)) { "The Citadels didn't stop the stranger" }
        check(!stranger.tryPlace(STONE, INSIDE_2)) { "The Citadels didn't stop the stranger a second time" }
        expectAegisStrength(BLOCK, full - 1f)
        expectAegisStrength(SECOND_BLOCK, full - 1f)

        // Both are cooling down now: still stopped, and neither takes wear
        check(!stranger.tryPlace(STONE, INSIDE_3)) { "The Citadels didn't stop the stranger a third time" }
        expectAegisStrength(BLOCK, full - 1f)
        expectAegisStrength(SECOND_BLOCK, full - 1f)
    }
}
