package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The Reinforcement tab of the menu.
 */
@Scenarios
class ReinforcementMenuScenarios : ScenarioSuite {

    @Scenario
    fun `picking group, material and mode in the Reinforcement tab sets them`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")

        owner.command("reinforce")
        val page = owner.expectPage("ReinforcementPage")
        owner.click("#GroupDropdown", group.uuid.toString())
        owner.click("#MaterialDropdown", REINFORCED)
        owner.click(page.selectorFor("\"${Mode.FORTIFY.name}\"", "#ModeList[", "#SelectButton"))

        eventually(
            "${owner.name} fortifies to ${group.name} with $REINFORCED",
            explain = { "Its state is ${reinforcements.players[owner.uuid]}" },
        ) {
            val state = reinforcements.players[owner.uuid]
            state.mode == Mode.FORTIFY && state.group == group.uuid && state.fortifyMaterial == REINFORCED
        }
    }
}
