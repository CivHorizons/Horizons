package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.groups.Group.GroupRole.Permission
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.REINFORCE_DONE
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.ALERT
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.BLOCK_X
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.FAR
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.NEAR
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.PLACE_INACTIVE
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTRY
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * Sentry alerts, and who hears them.
 *
 * Each scenario has its own patch of flat ground. The block under test is at [BLOCK_X], 1, 0. Members stand just
 * behind it, at z = -3. Strangers start at [FAR], out of its range, and walk to [NEAR], inside it.
 */
class SentryAlertScenarios : ScenarioSuite {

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

        scenario("a sentry whose reinforcement is gone sets off no alert") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)
            removeReinforcement(BLOCK_X, 1, 0)

            walk(stranger, NEAR, 1, 0)
            expectNoChat(owner, ALERT)
        },

        scenario("a member removed from the group sets off the sentry") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", FAR, 1, 0)
            val group = createGroup("Watch", owner, member)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)
            removeMember(owner, group, member)

            walk(member, NEAR, 1, 0)
            expectChat(owner, ALERT)
            expectNoChat(member, ALERT)
        },

        scenario("a member without Receive Alerts hears nothing") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner, member)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)
            setPermission(owner, group, Group.DEFAULT_MEMBER_ROLE, Permission.RECEIVE_ALERTS, granted = false)

            walk(stranger, NEAR, 1, 0)
            expectChat(owner, ALERT)
            expectNoChat(member, ALERT)
        },

        scenario("an unreinforced sentry tells its placer it does nothing yet") {
            val owner = puppet("Owner", -2, 1, -3)

            place(owner, SENTRY, BLOCK_X, 1, 0)
            expectChat(owner, PLACE_INACTIVE)
            expect("there is no active Sentry") {
                surveillanceAt(BLOCK_X, 1, 0)?.let { fail("There is one: ${it.block.name}") }
            }
        },

        scenario("reinforcing a placed sentry afterwards activates it") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner)

            place(owner, SENTRY, BLOCK_X, 1, 0)
            expectChat(owner, PLACE_INACTIVE)

            command(owner, "rr ${group.name}")
            removeWhenDone(BLOCK_X, 1, 0)
            hold(owner, BASIC)
            hit(owner, BLOCK_X, 1, 0)
            expectChat(owner, REINFORCE_DONE)

            walk(stranger, NEAR, 1, 0)
            expectChat(owner, ALERT)
        },

        scenario("a deleted group's sentry goes quiet") {
            val owner = puppet("Owner", -2, 1, -3)
            val stranger = puppet("Stranger", FAR, 1, 0)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTRY, BLOCK_X, 1, 0, group)
            deleteGroup(owner, group)

            walk(stranger, NEAR, 1, 0)
            expectNoChat(owner, ALERT)
        },
    )
}
