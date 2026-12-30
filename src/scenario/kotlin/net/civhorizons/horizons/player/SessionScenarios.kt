package net.civhorizons.horizons.player

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.database.sql.bind
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioContext
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import kotlin.time.Duration.Companion.seconds

/**
 * The record of when players were on the server.
 */
@Scenarios
class SessionScenarios : ScenarioSuite {

    @Scenario
    fun `a player who leaves and comes back has a finished session and a new one`() = scenario {
        val player = puppet("Player")
        expectSessions(player, finished = 0)

        player.rejoin()
        expectSessions(player, finished = 1)
    }

    // Sessions are saved in the background, about a second after they change
    private fun ScenarioContext.expectSessions(player: Actor, finished: Int) = eventually(
        "${player.name} has $finished finished sessions and one still open",
        within = 5.seconds,
        explain = { "Sessions, by whether they ended: ${savedSessions(player)}" },
    ) { savedSessions(player) == List(finished) { true } + false }

    /**
     * Whether each of the player's saved sessions has ended, oldest first.
     */
    private fun savedSessions(player: Actor): List<Boolean> {
        val ended = mutableListOf<Boolean>()
        Horizons.instance.databaseModule.dataSource.connection.use { connection ->
            connection.query(
                "SELECT ended_at IS NOT NULL AS ended FROM player_session WHERE player_id = ? ORDER BY started_at",
                { it.bind(player.uuid) },
            ) { ended += it.getBoolean("ended") }
        }
        return ended
    }
}
