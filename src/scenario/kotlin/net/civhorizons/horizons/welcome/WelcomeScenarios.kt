package net.civhorizons.horizons.welcome

import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The welcome book new players are given.
 */
@Scenarios
class WelcomeScenarios : ScenarioSuite {

    @Scenario
    fun `a new player is given the welcome book, and no page`() = scenario {
        val player = puppet("Player")

        player.expectCarrying(BOOK, 1)
        player.expectNoPage()
    }

    @Scenario
    fun `a player is given the welcome book only once`() = scenario {
        val player = puppet("Player")
        player.expectCarrying(BOOK, 1)

        player.rejoin()
        player.expectCarrying(BOOK, 1)
    }

    private companion object {
        const val BOOK = WelcomeConfig.DEFAULT_BOOK_ITEM
    }
}
