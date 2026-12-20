package net.civhorizons.horizons.surveillance

import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.groups.Group.GroupRole.Permission
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.BLOCK_X
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.NO_BLOCKS
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTINEL
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTRY
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SETTLE
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.USE_NOT_YOURS
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * The Sentinel page and the `/surveillance` list.
 *
 * Each scenario has its own patch of flat ground. The block under test is at [BLOCK_X], 1, 0. Members stand just
 * behind it, at z = -3. Strangers start at [FAR], out of its range, and walk to [NEAR], inside it.
 */
class SurveillancePageScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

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

        scenario("a member with Read Logs only sees the log but can't rename") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 2, 1, -3)
            val group = createGroup("Watch", owner, member)

            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 0, group)
            val name = surveillanceAt(BLOCK_X, 1, 0)?.block?.name ?: fail("The Sentinel isn't active")

            use(member, BLOCK_X, 1, 0)
            expectPage(member, "SurveillancePage")
            expectShown(member, "#LogSection")
            expectShown(member, "#RenameSection", shown = false)

            // The client hides the rename field, but the server must refuse it all the same
            click(member, "#RenameButton", "Stolen")
            pause(SETTLE)
            expect("the Sentinel is still called $name") {
                val now = surveillanceAt(BLOCK_X, 1, 0)?.block?.name
                if (now != name) fail("It is called $now")
            }
        },

        scenario("a member with neither Read Logs nor Manage gets no page") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 2, 1, -3)
            val group = createGroup("Watch", owner, member)

            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 0, group)
            setPermission(owner, group, Group.DEFAULT_MEMBER_ROLE, Permission.READ_LOGS, granted = false)

            use(member, BLOCK_X, 1, 0)
            expectChat(member, USE_NOT_YOURS)
            expectNoPage(member)
        },

        scenario("renaming a block on its page shows the new name in /surveillance") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 0, group)
            use(owner, BLOCK_X, 1, 0)
            expectPage(owner, "SurveillancePage")
            click(owner, "#RenameButton", "Front Gate")
            eventually("the Sentinel is called Front Gate", explain = {
                "It is called ${surveillanceAt(BLOCK_X, 1, 0)?.block?.name}"
            }) {
                surveillanceAt(BLOCK_X, 1, 0)?.block?.name == "Front Gate"
            }

            closePage(owner)
            command(owner, "surveillance")
            expectPage(owner, "SurveillanceTabPage")
            val listed = { owner.page?.text("#BlockList[0] #Name") }
            eventually("/surveillance lists Front Gate", explain = { "It lists ${listed()}" }) {
                listed() == "Front Gate"
            }
        },

        scenario("breaking a sentinel removes it from /surveillance") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Watch", owner)

            placeReinforced(owner, SENTINEL, BLOCK_X, 1, 0, group)
            breakBlock(owner, BLOCK_X, 1, 0)
            expectBlock(BLOCK_X, 1, 0, null)

            command(owner, "surveillance")
            expectPage(owner, "SurveillanceTabPage")
            eventually("/surveillance lists no blocks", explain = {
                "It shows \"${owner.page?.text("#BlockMessage")}\" and ${owner.page?.text("#BlockList[0] #Name")}"
            }) {
                val page = owner.page
                page?.text("#BlockMessage") == NO_BLOCKS && page.text("#BlockList[0] #Name") == null
            }
        },
    )
}
