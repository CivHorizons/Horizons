package net.civhorizons.horizons.groups

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.PageView
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Subgroups in the groups pages.
 */
@Scenarios
class SubgroupPageScenarios : ScenarioSuite {

    @Scenario
    fun `a subgroup is created from its parent's page`() = scenario {
        val owner = puppet("Owner")
        val keep = owner.createGroup("Keep")

        owner.openGroup(keep).apply {
            expectShown("#NewSubgroupButton")
            click("#NewSubgroupButton")
        }
        owner.expectPage("GroupCreatePage").expectText("#MainTitle", "New Subgroup of ${keep.path}")
        owner.click("#CreateButton", "Vault")

        val created = owner.expectPage("GroupDetailPage")
        created.expectText("#MainTitle", "${keep.path}/Vault")
        expect("Keep has a subgroup called Vault") {
            val names = groups.getChildren(keep.uuid).map { it.name }
            if (names != listOf("Vault")) fail("It has $names")
        }
        // Listed in the sidebar, which every groups page has
        created.selectorFor(groups.getChildren(keep.uuid).single().uuid.toString(), "#SidebarGroupList[")
    }

    @Scenario
    fun `a subgroup's page marks the members who belong through a parent`() = scenario {
        val owner = puppet("Owner")
        val citizen = puppet("Citizen", near = owner)
        val guard = puppet("Guard", near = owner)
        val keep = owner.createGroup("Keep", citizen)
        val vault = owner.createSubgroup(keep, "Vault", guard)

        val page = owner.openGroup(vault)
        page.expectText("#MainTitle", vault.path)
        val citizenRow = memberRow(page, citizen)
        page.expectText("$citizenRow #RoleOrigin", "Inherited")
        expectNoRoleOrigin(page, guard)
        // Citizen's membership is removed on Keep, Guard's here, but both can be given a role here
        page.expectShown("$citizenRow #RemoveButton", shown = false)
        page.selectorFor(citizen.uuid.toString(), "#MemberList[", "#RoleDropdown")
        page.selectorFor(guard.uuid.toString(), "#MemberList[", "#RemoveButton")
    }

    @Scenario
    fun `a member from a parent is made Admin of a subgroup only, then reset`() = scenario {
        val owner = puppet("Owner")
        val citizen = puppet("Citizen", near = owner)
        val keep = owner.createGroup("Keep", citizen)
        val vault = owner.createSubgroup(keep, "Vault")

        val page = owner.openGroup(vault)
        val dropdown = page.selectorFor(citizen.uuid.toString(), "#MemberList[", "#RoleDropdown")
        owner.click(dropdown, role(keep, Group.DEFAULT_ADMIN_ROLE).uuid.toString())
        expectMember(vault, citizen, Group.DEFAULT_ADMIN_ROLE)
        expectMember(keep, citizen, Group.DEFAULT_MEMBER_ROLE)
        val row = memberRow(page, citizen)
        page.expectText("$row #RoleOrigin", "Overridden")
        // Removing the membership here would leave them in Vault through Keep anyway, so it's reset instead
        page.expectShown("$row #RemoveButton", shown = false)
        page.expectShown("$row #ResetButton")

        owner.click(page.selectorFor(citizen.uuid.toString(), "#MemberList[", "#ResetButton"))
        expectMember(vault, citizen, Group.DEFAULT_MEMBER_ROLE)
        eventually("${citizen.name} only inherits ${vault.path}", explain = { "They still have a membership there" }) {
            !current(vault).isDirectMember(citizen.uuid)
        }
        page.expectText("${memberRow(page, citizen)} #RoleOrigin", "Inherited")
    }

    @Scenario
    fun `every member's role shows in a dropdown, changeable only where the viewer outranks them`() = scenario {
        val owner = puppet("Owner")
        val citizen = puppet("Citizen", near = owner)
        val keep = owner.createGroup("Keep", citizen)

        val page = owner.openGroup(keep)
        val ownRow = memberRow(page, owner)
        page.expectShown("$ownRow #RoleLocked")
        page.expectShown("$ownRow #RoleDropdown", shown = false)
        expect("${owner.name} can't change their own role") {
            if (page.bindings.keys.any { it.startsWith(ownRow) && it.contains("#Role") }) fail("It is bound")
        }
        page.selectorFor(citizen.uuid.toString(), "#MemberList[", "#RoleDropdown")
    }

    private fun HorizonsScenarioContext.expectNoRoleOrigin(page: PageView, actor: Actor) {
        val row = memberRow(page, actor)
        expect("${actor.name}'s role is neither inherited nor overridden") {
            page.text("$row #RoleOrigin")?.takeIf { it.isNotEmpty() }?.let { fail("It shows \"$it\"") }
        }
    }

    /**
     * The member row on [page] showing [actor]'s name.
     */
    private fun HorizonsScenarioContext.memberRow(page: PageView, actor: Actor): String {
        var found: String? = null
        eventually("${actor.name} is listed", explain = { "They aren't" }) {
            found = (0 until MAX_ROWS).map { "#MemberList[$it]" }.firstOrNull { page.text("$it #Name") == actor.name }
            found != null
        }
        return checkNotNull(found)
    }

    private companion object {
        const val MAX_ROWS = 20
    }
}
