package net.civhorizons.horizons.discord

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.database.sql.bind
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioContext
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Codes for linking a Discord account.
 */
@Scenarios
class LinkScenarios : ScenarioSuite {

    @Scenario
    fun `a player is told the link code that was saved for them, and nobody else is`() = scenario {
        val player = puppet("Player")
        val other = puppet("Other", near = player)

        player.command("link")
        val told = player.expectChat(CODE).text
        expectSavedCodeIn(player, told)
        other.expectNoChat(CODE)
    }

    @Scenario
    fun `asking again gives a new link code in place of the last`() = scenario {
        val player = puppet("Player")
        player.command("link")
        val first = player.expectChat(CODE).text

        player.command("link")
        val second = player.expectChat(CODE).text
        expect("the codes differ") { if (first == second) fail("Both times: $first") }
        expectSavedCodeIn(player, second)
    }

    private fun ScenarioContext.expectSavedCodeIn(player: Actor, message: String) =
        expect("${player.name} was told their saved code") {
            val codes = mutableListOf<String>()
            Horizons.instance.databaseModule.dataSource.connection.use { connection ->
                connection.query(
                    "SELECT code FROM discord_link_code WHERE player_id = ? AND expires_at > now()",
                    { it.bind(player.uuid) },
                ) { codes += it.getString("code") }
            }
            val code = codes.singleOrNull() ?: fail("They have ${codes.size} codes")
            if ("/link $code " !in message) fail("Their code is $code, but they were told: $message")
        }

    private companion object {
        const val CODE = "horizons-discord.link.code"
    }
}
