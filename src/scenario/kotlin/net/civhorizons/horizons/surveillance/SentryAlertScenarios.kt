package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_FORTIFY
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.REINFORCE_DONE
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.ALERT
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.BLOCK
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.FAR
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.NEAR
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.PLACE_INACTIVE
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTRY
import net.civhorizons.horizons.surveillance.model.SurveillancePermission
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Sentry alerts, and who hears them.
 *
 * Each scenario has its own patch of flat ground. The block under test is at [BLOCK]. Its owner stands just behind it,
 * at [OWNER_SPOT], and other members next to them. Strangers start [FAR], out of its range, and walk [NEAR], inside it.
 */
@Suppress("TooManyFunctions")
@Scenarios
class SentryAlertScenarios : ScenarioSuite {

    @Scenario
    fun `a sentry alerts every member when a stranger walks in, but not the stranger`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch", member)

        owner.placeReinforced(SENTRY, BLOCK, group)

        stranger.walk(NEAR)
        owner.expectChat(ALERT)
        member.expectChat(ALERT)
        stranger.expectNoChat(ALERT)
    }

    @Scenario
    fun `a subgroup's sentry alerts it and its parents' members, not its subgroups'`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val citizen = puppet("Citizen", near = owner)
        val guard = puppet("Guard", near = owner)
        // Out of range, as its own arrival would set the sentry off: it doesn't belong to Vault
        val doorman = puppet("Doorman", FAR.offset(dz = 4))
        val stranger = puppet("Stranger", FAR)
        val watch = owner.createGroup("Watch", citizen)
        val vault = owner.createSubgroup(watch, "Vault", guard)
        owner.createSubgroup(vault, "Doors", doorman)

        owner.placeReinforced(SENTRY, BLOCK, vault)

        stranger.walk(NEAR)
        guard.expectChat(ALERT)
        citizen.expectChat(ALERT)
        owner.expectChat(ALERT)
        doorman.expectNoChat(ALERT)
    }

    @Scenario
    fun `a stranger who comes back within the cooldown sets off no second alert`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTRY, BLOCK, group)

        stranger.walk(NEAR)
        owner.expectChat(ALERT)

        stranger.walk(FAR)
        stranger.walk(NEAR)
        owner.expectNoChat(ALERT)
    }

    @Scenario
    fun `a member walking in sets off no alert`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", FAR)
        val group = owner.createGroup("Watch", member)

        owner.placeReinforced(SENTRY, BLOCK, group)

        member.walk(NEAR)
        owner.expectNoChat(ALERT)
    }

    @Scenario
    fun `a member who muted the group hears no alerts, and the others still do`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch", member)

        owner.placeReinforced(SENTRY, BLOCK, group)

        owner.command("surveillance")
        owner.expectPage("SurveillanceTabPage")

        // The owner's only group, so the first in the alerts list
        owner.click("#AlertList[0] #CheckBox")
        eventually("${owner.name} has muted ${group.name}", explain = { "It isn't muted" }) {
            surveillance.isMuted(owner.uuid, group.uuid)
        }

        stranger.walk(NEAR)
        member.expectChat(ALERT)
        owner.expectNoChat(ALERT)
    }

    @Scenario
    fun `a sentry whose reinforcement is gone sets off no alert`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTRY, BLOCK, group)
        removeReinforcement(BLOCK)

        stranger.walk(NEAR)
        owner.expectNoChat(ALERT)
    }

    @Scenario
    fun `a sentry whose block was removed without being broken sets off no alert`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTRY, BLOCK, group)
        removeBlockSilently(BLOCK)

        stranger.walk(NEAR)
        owner.expectNoChat(ALERT)
    }

    @Scenario
    fun `a member removed from the group sets off the sentry`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", FAR)
        val group = owner.createGroup("Watch", member)

        owner.placeReinforced(SENTRY, BLOCK, group)
        owner.removeMember(group, member)

        member.walk(NEAR)
        owner.expectChat(ALERT)
        member.expectNoChat(ALERT)
    }

    @Scenario
    fun `a member without Receive Alerts hears nothing`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch", member)

        owner.placeReinforced(SENTRY, BLOCK, group)
        owner.setPermission(group, Group.DEFAULT_MEMBER_ROLE, SurveillancePermission.RECEIVE_ALERTS, granted = false)

        stranger.walk(NEAR)
        owner.expectChat(ALERT)
        member.expectNoChat(ALERT)
    }

    @Scenario
    fun `an unreinforced sentry tells its placer it does nothing yet`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)

        owner.place(SENTRY, BLOCK)
        owner.expectChat(PLACE_INACTIVE)
        expect("there is no active Sentry") {
            surveillanceAt(BLOCK)?.let { fail("There is one: ${it.block.name}") }
        }
    }

    @Scenario
    fun `placing a sentry in fortify mode activates it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Watch")
        owner.give(BASIC, 1)
        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)
        removeWhenDone(BLOCK)

        owner.place(SENTRY, BLOCK)
        owner.expectNoChat(PLACE_INACTIVE)
        expect("the Sentry is active") { surveillanceAt(BLOCK) ?: fail("It isn't") }
    }

    @Scenario
    fun `a sentry whose placement fails isn't activated`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Watch")
        owner.place(STONE, BLOCK)
        owner.give(BASIC, 1)
        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)
        removeWhenDone(BLOCK)

        owner.tryPlace(SENTRY, BLOCK)
        owner.expectCarrying(BASIC, 1)
        expect("there is no active Sentry") {
            surveillanceAt(BLOCK)?.let { fail("There is one: ${it.block.name}") }
        }
    }

    @Scenario
    fun `reinforcing a placed sentry afterwards activates it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch")

        owner.place(SENTRY, BLOCK)
        owner.expectChat(PLACE_INACTIVE)

        owner.command("rr ${group.name}")
        removeWhenDone(BLOCK)
        owner.hold(BASIC)
        owner.hit(BLOCK)
        owner.expectChat(REINFORCE_DONE)

        stranger.walk(NEAR)
        owner.expectChat(ALERT)
    }

    @Scenario
    fun `a deleted group's sentry goes quiet`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", FAR)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTRY, BLOCK, group)
        owner.deleteGroup(group)

        stranger.walk(NEAR)
        owner.expectNoChat(ALERT)
    }
}
