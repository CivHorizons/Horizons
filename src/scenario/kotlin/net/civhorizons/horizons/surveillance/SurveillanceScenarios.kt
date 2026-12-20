package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import kotlin.time.Duration.Companion.seconds

/**
 * Sentries and Sentinels, played out by puppets.
 *
 * Each scenario has its own patch of flat ground. The block under test is at [BLOCK_X], 1, 0. Members stand just
 * behind it, at z = -3. Strangers start at [FAR], out of its range, and walk to [NEAR], inside it.
 */
class SurveillanceScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("a sentry alerts every member when a stranger walks in, but not the stranger") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner, member)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)

            walk(stranger, NEAR, 1, 0)
            expectChat(owner, ALERT)
            expectChat(member, ALERT)
            expectNoChat(stranger, ALERT)
        },

        scenario("a stranger who comes back within the cooldown sets off no second alert") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)

            walk(stranger, NEAR, 1, 0)
            expectChat(owner, ALERT)

            walk(stranger, FAR, 1, 0)
            walk(stranger, NEAR, 1, 0)
            expectNoChat(owner, ALERT)
        },

        scenario("a member walking in sets off no alert") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", FAR, 1, 0)
            val group = createGroup("Watch", owner, member)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)

            walk(member, NEAR, 1, 0)
            expectNoChat(owner, ALERT)
        },

        scenario("a member who muted the group hears no alerts, and the others still do") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner, member)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)

            command(owner, "surveillance")
            expectPage(owner, "SurveillanceTabPage")

            // The owner's only group, so the first in the alerts list
            click(owner, "#AlertList[0] #CheckBox")
            eventually("${owner.name} has muted ${group.name}", explain = { "It isn't muted" }) {
                surveillance.isMuted(owner.uuid, group.uuid)
            }

            walk(stranger, NEAR, 1, 0)
            expectChat(member, ALERT)
            expectNoChat(owner, ALERT)
        },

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

        scenario("a sentry whose reinforcement is gone sets off no alert") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)
            removeReinforcement(BLOCK_X, 1, 0)

            walk(stranger, NEAR, 1, 0)
            expectNoChat(owner, ALERT)
        },

        scenario("using a sentinel opens its page for a member, and nothing for a stranger") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", 2, 1, -3)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 0, group)

            use(owner, BLOCK_X, 1, 0)
            val page = expectPage(owner, "SurveillancePage")
            expect("the page says it is a Sentinel of ${group.name}") {
                val label = page.text("#GroupLabel").orEmpty()
                check("Sentinel" in label && group.name in label) { "The group line says \"$label\"" }
            }

            use(stranger, BLOCK_X, 1, 0)
            expectNoPage(stranger)
        },

        // Straight after placing, while the blocks are still waiting to be saved to the database
        scenario("/surveillance lists the group's blocks, including ones just placed") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)
            placeReinforced(owner, SENTINEL, 4, 1, 0, group)

            command(owner, "surveillance")
            expectPage(owner, "SurveillanceTabPage")

            val listedNames = { (0..1).mapNotNull { owner.page?.text("#BlockList[$it] #Name") } }
            eventually("both blocks are listed", explain = { "Listed: ${listedNames()}" }) {
                listedNames().size == 2
            }
        },
    )

    private companion object {
        const val ALERT = "horizons-surveillance.alert.enter"
        const val SENTRY = "Horizons_Sentry"
        const val SENTINEL = "Horizons_Sentinel"
        const val STONE = "Rock_Stone_Brick"
        const val CHEST = "Furniture_Village_Chest_Small"

        const val BLOCK_X = 0

        // Out of a Sentry's and a Sentinel's range, and inside it
        const val FAR = 25
        const val NEAR = 3
    }
}
