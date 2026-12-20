package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * The Reinforcement tab of the menu.
 */
class ReinforcementMenuScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("picking group, material and mode in the Reinforcement tab sets them") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Keep", owner)

            command(owner, "reinforce")
            expectPage(owner, "ReinforcementPage")
            click(owner, "#GroupDropdown", group.uuid.toString())
            click(owner, "#MaterialDropdown", REINFORCED)
            click(owner, awaitBound(owner, "\"${Mode.FORTIFY.name}\"", "#ModeList[", "#SelectButton"))

            eventually(
                "${owner.name} fortifies to ${group.name} with $REINFORCED",
                explain = { "Its state is ${reinforcements.players[owner.uuid]}" },
            ) {
                val state = reinforcements.players[owner.uuid]
                state.mode == Mode.FORTIFY && state.group == group.uuid && state.fortifyMaterial == REINFORCED
            }
        },
    )
}
