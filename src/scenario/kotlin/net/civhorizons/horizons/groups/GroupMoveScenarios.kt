package net.civhorizons.horizons.groups

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.PageView
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Moving groups through the menu, and who can open what they own afterwards.
 */
@Scenarios
class GroupMoveScenarios : ScenarioSuite {

    @Scenario
    fun `a subgroup moved below another takes its chest and own members with it`() = scenario {
        val owner = puppet("Owner", at = OWNER_SPOT)
        val citizen = puppet("Citizen", near = owner)
        val guard = puppet("Guard", near = owner)
        val ally = puppet("Ally", near = owner)
        val keep = owner.createGroup("Keep")
        val roads = owner.createSubgroup(keep, "Roads", citizen)
        val hall = owner.createSubgroup(keep, "Hall", ally)
        val vault = owner.createSubgroup(roads, "Vault", guard)
        owner.placeReinforced(CHEST, VAULT_CHEST, vault)

        moveThroughMenu(owner, vault, hall)

        owner.expectPage("GroupDetailPage").expectText("#MainTitle", "${hall.path}/Vault")
        expectNotMember(vault, citizen)
        expectMember(vault, guard, Group.DEFAULT_MEMBER_ROLE)
        expectOpens(guard, true)
        expectOpens(ally, true)
        expectOpens(citizen, false)
    }

    @Scenario
    fun `only an Owner of the top-level group is offered to move a subgroup`() = scenario {
        val owner = puppet("Owner")
        val citizen = puppet("Citizen", near = owner)
        val keep = owner.createGroup("Keep", citizen)
        owner.createSubgroup(keep, "Roads")
        val vault = owner.createSubgroup(keep, "Vault")
        owner.assignRole(vault, citizen, Group.DEFAULT_OWNER_ROLE)

        citizen.openGroup(vault).expectShown("#MoveButton", shown = false)
        owner.openGroup(vault).expectShown("#MoveButton")
    }

    @Scenario
    fun `the move page shows what would change, and won't move a group beside one with its name`() = scenario {
        val owner = puppet("Owner")
        val citizen = puppet("Citizen", near = owner)
        val ally = puppet("Ally", near = owner)
        val keep = owner.createGroup("Keep")
        val roads = owner.createSubgroup(keep, "Roads", citizen)
        val hall = owner.createSubgroup(keep, "Hall", ally)
        val vault = owner.createSubgroup(roads, "Vault")
        owner.createSubgroup(keep, "Vault")

        val page = openMovePage(owner, vault)
        page.expectShown("#Changes", shown = false)
        val hallRow = page.selectorFor(hall.uuid.toString(), "#DestinationList[")
        expectCanMove(page, false)
        // Keep, Hall, Roads: the one it's in now is listed but can't be picked
        page.expectText("#DestinationList[2] #Name", "Roads")
        page.expectShown("#DestinationList[2] #Here")
        expect("Roads can't be picked") {
            if ("#DestinationList[2]" in page.bindings) fail("It can be clicked")
        }

        page.click(hallRow)
        page.expectShown("#Changes")
        page.expectText("#NewPath", "${hall.path}/Vault")
        page.expectText("#Losing", "Players losing access: 1")
        page.expectText("#Gaining", "Players gaining access: 1")
        expectCanMove(page, true)

        page.click(page.selectorFor(keep.uuid.toString(), "#DestinationList["))
        page.expectShown("#Changes", shown = false)
        page.expectText("#Hint", "There is already a group with that name.")
        expectCanMove(page, false)
        // A real client can't click a disabled button, but the server has to refuse it anyway
        page.click("#MoveButton")
        page.expectText("#Status", "There is already a group with that name.")
        expect("${vault.name} stays where it was") {
            if (current(vault).parent != roads.uuid) fail("It is now ${current(vault).path}")
        }

        page.click(hallRow)
        page.expectShown("#Status", shown = false)
    }

    private fun HorizonsScenarioContext.expectCanMove(page: PageView, enabled: Boolean) =
        eventually("Move is ${if (enabled) "enabled" else "disabled"}", explain = { "It is the other way round" }) {
            page.current?.values?.get("#MoveButton.Disabled") == (!enabled).toString()
        }

    private fun HorizonsScenarioContext.openMovePage(actor: Actor, group: Group): PageView {
        actor.openGroup(group)
        actor.click("#MoveButton")
        return actor.expectPage("GroupMovePage")
    }

    private fun HorizonsScenarioContext.moveThroughMenu(actor: Actor, group: Group, destination: Group) {
        val page = openMovePage(actor, group)
        page.click(page.selectorFor(destination.uuid.toString(), "#DestinationList["))
        page.expectShown("#Changes")
        page.click("#MoveButton")
    }

    private fun HorizonsScenarioContext.expectOpens(actor: Actor, opens: Boolean) {
        val opened = actor.use(VAULT_CHEST)
        expect("${actor.name} ${if (opens) "opens" else "can't open"} the chest") {
            if (opened != opens) fail(if (opened) "It opened" else "It was refused")
        }
    }

    private companion object {
        val VAULT_CHEST = pos(0, 1, 3)
    }
}
