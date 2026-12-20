package net.civhorizons.horizons.groups

import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

class GroupsScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("a player creates a group from the Groups menu") {
            val owner = puppet("Owner")
            val name = uniqueName("Made")
            val groupsCalledName = { groups.getGroups(owner.uuid).values.filter { it.name == name } }

            // The menu makes this group, not the group step, so nothing else deletes it
            onCleanUp {
                val ownerRef = owner.playerRef ?: return@onCleanUp
                groupsCalledName().forEach { groups.deleteGroup(ownerRef, it.uuid) }
            }

            command(owner, "groups")
            expectPage(owner, "GroupsHomePage")

            click(owner, "#SidebarCreateButton")
            expectPage(owner, "GroupCreatePage")

            click(owner, "#CreateButton", name)
            expectPage(owner, "GroupDetailPage")

            expect("${owner.name} has exactly one group called $name") {
                if (groupsCalledName().size != 1) {
                    fail("${owner.name}'s groups are ${groups.getGroups(owner.uuid).values.map { it.name }}")
                }
            }
        },
    )
}
