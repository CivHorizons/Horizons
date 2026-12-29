package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.ALERT
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.BLOCK
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.FAR
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.LETHAL
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.NEAR
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTINEL
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTINEL_EDGE
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTRY
import net.civhorizons.horizons.surveillance.model.LogAction
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.seconds

/**
 * What a Sentinel logs, and what it leaves out.
 *
 * Each scenario has its own patch of flat ground. The block under test is at [BLOCK]. Its owner stands just behind it,
 * at [OWNER_SPOT]. Strangers start [FAR], out of its range, and walk [NEAR], inside it.
 */
@Scenarios
class SentinelLogScenarios : ScenarioSuite {

    @Scenario
    fun `a sentinel logs a stranger coming, breaking, placing, opening a chest and leaving`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTINEL, BLOCK, group)
        owner.place(STONE, STONE_SPOT)
        owner.place(CHEST, CHEST_SPOT)

        stranger.walk(NEAR)
        stranger.breakBlock(STONE_SPOT)
        stranger.place(STONE, pos(2, 1, -2))
        stranger.use(CHEST_SPOT)
        stranger.walk(FAR)

        expectLogged(
            BLOCK, stranger,
            LogAction.ENTER, LogAction.BREAK, LogAction.PLACE, LogAction.OPEN_CONTAINER, LogAction.EXIT,
            within = 3.seconds,
        )
    }

    @Scenario
    fun `a sentinel ignores a stranger just outside its range, a sentry sees them`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch")
        val sentinel = BLOCK.offset(dz = 1)

        owner.placeReinforced(SENTRY, BLOCK, group)
        owner.placeReinforced(SENTINEL, sentinel, group)

        // Outside the Sentinel's 5 blocks, inside the Sentry's 10
        stranger.walk(SENTINEL_EDGE)
        owner.expectChat(ALERT)
        expectNotLogged(sentinel, stranger, LogAction.ENTER)

        stranger.walk(NEAR)
        expectLogged(sentinel, stranger, LogAction.ENTER)
    }

    @Scenario
    fun `a sentinel whose block was removed without being broken logs nothing`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTINEL, BLOCK, group)
        val sentinel = surveillanceAt(BLOCK) ?: fail("There is no active Sentinel at $BLOCK")
        removeBlockSilently(BLOCK)

        stranger.walk(NEAR)
        expectNothingLogged(sentinel)
    }

    @Scenario
    fun `a refused break by a stranger isn't logged`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTINEL, BLOCK, group)
        owner.placeReinforced(STONE, STONE_SPOT, group)

        stranger.walk(NEAR)
        stranger.breakBlock(STONE_SPOT)
        stranger.expectNotification(BREAK_REINFORCED)

        expectLogged(BLOCK, stranger, LogAction.ENTER)
        expectNotLogged(BLOCK, stranger, LogAction.BREAK)
    }

    @Scenario
    fun `a member's own actions near a sentinel aren't logged`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTINEL, BLOCK, group)
        owner.walk(NEAR)
        owner.place(STONE, STONE_SPOT)
        owner.breakBlock(STONE_SPOT)
        owner.place(CHEST, CHEST_SPOT)
        owner.use(CHEST_SPOT)

        expectNotLogged(
            BLOCK, owner,
            LogAction.ENTER, LogAction.PLACE, LogAction.BREAK, LogAction.OPEN_CONTAINER,
        )
    }

    @Scenario
    fun `a sentinel logs a player killed nearby, with the killer`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val victim = puppet("Victim", FAR)
        val killer = puppet("Killer", FAR.offset(dz = 2))
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTINEL, BLOCK, group)
        victim.walk(NEAR)
        killer.walk(NEAR.offset(dz = 2))

        killer.attack(victim, LETHAL)
        expectLogged(BLOCK, victim, LogAction.DEATH, within = 3.seconds)
        expectLogged(BLOCK, killer, LogAction.KILL, within = 3.seconds)
    }

    private companion object {
        // Within the Sentinel's range
        val STONE_SPOT = pos(2, 1, 2)
        val CHEST_SPOT = pos(-2, 1, 2)
    }
}
