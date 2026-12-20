package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.ALERT
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.BLOCK_X
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.FAR
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.LETHAL
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.NEAR
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTINEL
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTINEL_EDGE
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTRY
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import kotlin.time.Duration.Companion.seconds

/**
 * What a Sentinel logs, and what it leaves out.
 *
 * Each scenario has its own patch of flat ground. The block under test is at [BLOCK_X], 1, 0. Members stand just
 * behind it, at z = -3. Strangers start at [FAR], out of its range, and walk to [NEAR], inside it.
 */
class SentinelLogScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("a sentinel logs a stranger coming, breaking, placing, opening a chest and leaving") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 0, group)
            place(owner, STONE, 2, 1, 2)
            place(owner, CHEST, -2, 1, 2)

            walk(stranger, NEAR, 1, 0)
            breakBlock(stranger, 2, 1, 2)
            place(stranger, STONE, 2, 1, -2)
            use(stranger, -2, 1, 2)
            walk(stranger, FAR, 1, 0)

            expectLogged(
                BLOCK_X, 1, 0, stranger,
                LogAction.ENTER, LogAction.BREAK, LogAction.PLACE, LogAction.OPEN_CONTAINER, LogAction.EXIT,
                within = 3.seconds,
            )
        },

        scenario("a sentinel ignores a stranger just outside its range, a sentry sees them") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)
            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 1, group)

            // Outside the Sentinel's 5 blocks, inside the Sentry's 10
            walk(stranger, SENTINEL_EDGE, 1, 0)
            expectChat(owner, ALERT)
            expectNotLogged(BLOCK_X, 1, 1, stranger, LogAction.ENTER)

            walk(stranger, NEAR, 1, 0)
            expectLogged(BLOCK_X, 1, 1, stranger, LogAction.ENTER)
        },

        scenario("a refused break by a stranger isn't logged") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 0, group)
            placeReinforced(owner, STONE, 2, 1, 2, group)

            walk(stranger, NEAR, 1, 0)
            breakBlock(stranger, 2, 1, 2)
            expectChat(stranger, BREAK_REINFORCED)

            expectLogged(BLOCK_X, 1, 0, stranger, LogAction.ENTER)
            expectNotLogged(BLOCK_X, 1, 0, stranger, LogAction.BREAK)
        },

        scenario("a member's own actions near a sentinel aren't logged") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 0, group)
            walk(owner, NEAR, 1, 0)
            place(owner, STONE, 2, 1, 2)
            breakBlock(owner, 2, 1, 2)
            place(owner, CHEST, -2, 1, 2)
            use(owner, -2, 1, 2)

            expectNotLogged(
                BLOCK_X, 1, 0, owner,
                LogAction.ENTER, LogAction.PLACE, LogAction.BREAK, LogAction.OPEN_CONTAINER,
            )
        },

        scenario("a sentinel logs a player killed nearby, with the killer") {
            val owner = puppet("Owner", -2, 1, -3)
            val victim = puppet("Victim", FAR, 1, 0)
            val killer = puppet("Killer", FAR, 1, 2)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 0, group)
            walk(victim, NEAR, 1, 0)
            walk(killer, NEAR, 1, 2)

            attack(killer, victim, LETHAL)
            expectLogged(BLOCK_X, 1, 0, victim, LogAction.DEATH, within = 3.seconds)
            expectLogged(BLOCK_X, 1, 0, killer, LogAction.KILL, within = 3.seconds)
        },
    )
}
