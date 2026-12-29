package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.BLOCK
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.NO_BLOCKS
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTINEL
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTRY
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SETTLE
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.USE_NOT_YOURS
import net.civhorizons.horizons.surveillance.model.SurveillancePermission
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The Sentinel page and the `/surveillance` list.
 *
 * Each scenario has its own patch of flat ground. The block under test is at [BLOCK]. Its owner stands just behind it,
 * at [OWNER_SPOT], and other players next to them.
 */
@Scenarios
class SurveillancePageScenarios : ScenarioSuite {

    @Scenario
    fun `using a sentinel opens its page for a member, and nothing for a stranger`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTINEL, BLOCK, group)

        owner.use(BLOCK)
        val page = owner.expectPage("SurveillancePage")
        page.expectTextContaining("#GroupLabel", "Sentinel")
        page.expectTextContaining("#GroupLabel", group.name)

        stranger.use(BLOCK)
        stranger.expectNoPage()
    }

    // Straight after placing, while the blocks are still waiting to be saved to the database
    @Scenario
    fun `the Surveillance tab lists the group's blocks, including ones just placed`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTRY, BLOCK, group)
        owner.placeReinforced(SENTINEL, BLOCK.offset(dx = 4), group)

        owner.command("surveillance")
        val page = owner.expectPage("SurveillanceTabPage")

        val listedNames = { (0..1).mapNotNull { page.text("#BlockList[$it] #Name") } }
        eventually("both blocks are listed", explain = { "Listed: ${listedNames()}" }) {
            listedNames().size == 2
        }
    }

    @Scenario
    fun `a member with Read Logs only sees the log but can't rename`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Watch", member)

        owner.placeReinforced(SENTINEL, BLOCK, group)
        val name = surveillanceAt(BLOCK)?.block?.name ?: fail("The Sentinel isn't active")

        member.use(BLOCK)
        val page = member.expectPage("SurveillancePage")
        page.expectShown("#LogSection")
        page.expectShown("#RenameSection", shown = false)

        // The client hides the rename field, but the server must refuse it all the same
        member.click("#RenameButton", "Stolen")
        pause(SETTLE)
        expect("the Sentinel is still called $name") {
            val now = surveillanceAt(BLOCK)?.block?.name
            if (now != name) fail("It is called $now")
        }
    }

    @Scenario
    fun `a member with neither Read Logs nor Manage gets no page`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Watch", member)

        owner.placeReinforced(SENTINEL, BLOCK, group)
        owner.setPermission(group, Group.DEFAULT_MEMBER_ROLE, SurveillancePermission.READ_LOGS, granted = false)

        member.use(BLOCK)
        member.expectNotification(USE_NOT_YOURS)
        member.expectNoPage()
    }

    @Scenario
    fun `renaming a block on its page shows the new name in the Surveillance tab`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTINEL, BLOCK, group)
        owner.use(BLOCK)
        owner.expectPage("SurveillancePage")
        owner.click("#RenameButton", "Front Gate")
        eventually("the Sentinel is called Front Gate", explain = {
            "It is called ${surveillanceAt(BLOCK)?.block?.name}"
        }) {
            surveillanceAt(BLOCK)?.block?.name == "Front Gate"
        }

        owner.closePage()
        owner.command("surveillance")
        owner.expectPage("SurveillanceTabPage").expectText("#BlockList[0] #Name", "Front Gate")
    }

    @Scenario
    fun `breaking a sentinel removes it from the Surveillance tab`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Watch")

        owner.placeReinforced(SENTINEL, BLOCK, group)
        owner.breakBlock(BLOCK)
        expectBlock(BLOCK, null)

        owner.command("surveillance")
        val page = owner.expectPage("SurveillanceTabPage")
        page.expectText("#BlockMessage", NO_BLOCKS)
        expect("/surveillance lists no blocks") {
            page.text("#BlockList[0] #Name")?.let { fail("It lists $it") }
        }
    }
}
