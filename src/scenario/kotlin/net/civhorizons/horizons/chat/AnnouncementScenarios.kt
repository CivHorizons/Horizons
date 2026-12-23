package net.civhorizons.horizons.chat

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * The hints posted in chat every so often.
 */
@Scenarios
class AnnouncementScenarios : ScenarioSuite {

    @Scenario
    fun `an announcement reaches everyone, in any world`() = scenario {
        val near = puppet("Near")
        val away = puppet("Away")
        away.teleport(pos(0, 1, 0), createWorld())

        val text = action("the next announcement is sent") {
            checkNotNull(Horizons.instance.chatModule.announcements.announce())
        }
        near.expectChatText("Horizons | $text")
        away.expectChatText("Horizons | $text")
    }
}
