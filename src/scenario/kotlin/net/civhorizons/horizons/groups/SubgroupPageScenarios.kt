package net.civhorizons.horizons.groups

import net.civhorizons.horizons.HorizonsScenarioContext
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
        page.expectShown("$citizenRow #Inherited")
        page.expectText("$citizenRow #Inherited", "from ${keep.path}")
        page.expectShown("${memberRow(page, guard)} #Inherited", shown = false)
        // Citizen's membership is managed on Keep, Guard's here
        page.expectNothingBoundTo(citizen.uuid.toString())
        page.selectorFor(guard.uuid.toString(), "#MemberList[", "#RemoveButton")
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
