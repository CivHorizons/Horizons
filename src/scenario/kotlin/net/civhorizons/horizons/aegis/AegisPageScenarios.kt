package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisScenarioValues.BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL_REPAIR
import net.civhorizons.horizons.aegis.AegisScenarioValues.NO_AEGIS
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.PEDESTAL
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.USE_NOT_YOURS
import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The Aegis block page, with its repairs, and the Aegis tab.
 *
 * Each scenario has its own patch of flat ground. A Citadel stands on a stone at [BLOCK]. Its owner stands at
 * [OWNER_SPOT], and other players next to them.
 */
@Scenarios
class AegisPageScenarios : ScenarioSuite {

    @Scenario
    fun `using a Citadel opens its page for a manager, and nothing for a member who can't manage it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Keep", member)
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)

        owner.use(BLOCK)
        val page = owner.expectPage("AegisPage")
        page.expectText("#PageTitle", "Citadel")
        page.expectTextContaining("#GroupLabel", group.name)
        page.expectTextContaining("#StateLabel", "still growing")

        member.use(BLOCK)
        member.expectNotification(USE_NOT_YOURS)
        member.expectNoPage()
    }

    @Scenario
    fun `repairing a worn Citadel spends only the items it needs`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        // Grown up, so the cap stays put while it is repaired, and worn by five items' worth
        ageAegis(BLOCK, 24f)
        val type = aegis.config.citadel
        setAegisStrength(BLOCK, type.strength - 5 * type.repairStrength)

        owner.clearInventory()
        owner.give(CITADEL_REPAIR, 3)
        owner.use(BLOCK)
        val page = owner.expectPage("AegisPage")
        page.expectTextContaining("#RepairLabel", "takes 5")

        page.click("#RepairButton")
        expectAegisStrength(BLOCK, type.strength - 2 * type.repairStrength)
        expect("all 3 items are spent") { owner.count(CITADEL_REPAIR).let { if (it != 0) fail("$it are left") } }

        owner.give(CITADEL_REPAIR, 10)
        page.expectTextContaining("#RepairLabel", "takes 2")
        page.click("#RepairButton")
        expectAegisStrength(BLOCK, type.strength)
        expect("only 2 more are spent") { owner.count(CITADEL_REPAIR).let { if (it != 8) fail("$it are left") } }
        page.expectTextContaining("#RepairLabel", "Nothing to repair")
    }

    @Scenario
    fun `the Aegis tab lists the group's Aegis`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)

        owner.command("aegis")
        val page = owner.expectPage("AegisTabPage")
        page.expectText("#BlockList[0] #Name", "Citadel")
        page.expectTextContaining("#BlockList[0] #Detail", group.name)
        page.expectTextContaining("#BlockList[0] #State", "Growing")
    }

    @Scenario
    fun `the Aegis tab doesn't list a group's Aegis to a member who can't manage them`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Keep", member)
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)

        // The owner sees it, so the member's empty list isn't just the Aegis being missing
        owner.command("aegis")
        owner.expectPage("AegisTabPage").expectText("#BlockList[0] #Name", "Citadel")

        member.command("aegis")
        val page = member.expectPage("AegisTabPage")
        page.expectText("#BlockMessage", NO_AEGIS)
        expect("the member's Aegis tab lists nothing") {
            page.text("#BlockList[0] #Name")?.let { fail("It lists $it") }
        }
    }
}
