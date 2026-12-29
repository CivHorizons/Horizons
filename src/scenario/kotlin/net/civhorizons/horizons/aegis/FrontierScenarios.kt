package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.ScenarioItems.BED
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.LARGE_CHEST
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.CLAIMANT_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.CLAIMED
import net.civhorizons.horizons.aegis.AegisScenarioValues.FRONTIER
import net.civhorizons.horizons.aegis.AegisScenarioValues.FRONTIER_BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_REINFORCE
import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_FORTIFY
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_REINFORCE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.REINFORCE_DONE
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * The Frontier Aegis: a wide field that lets anyone build, but stops other groups reinforcing, which also keeps them
 * from raising an Aegis of their own.
 *
 * A Frontier's field reaches past a scenario's patch of ground, so each scenario has its own world. The Frontier stands
 * at [FRONTIER_BLOCK], with its owner at [OWNER_SPOT]. A rival group's claimant stands at [CLAIMANT_SPOT], beside
 * [CLAIMED], well inside the field, or at [EDGE_SPOT], just past it.
 */
@Scenarios
class FrontierScenarios : ScenarioSuite {

    @Scenario(ownWorld = true)
    fun `a stranger builds freely in a Frontier's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", CLAIMANT_SPOT)
        val group = owner.createGroup("Claim")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)

        stranger.place(STONE, CLAIMED)
        expectAegis(FRONTIER_BLOCK, worn = false)
    }

    @Scenario(ownWorld = true)
    fun `a rival can't reinforce a block in a Frontier's field, and keeps the material`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val rival = puppet("Rival", CLAIMANT_SPOT)
        val group = owner.createGroup("Claim")
        val rivals = rival.createGroup("Rivals")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        rival.place(STONE, CLAIMED)
        rival.clearInventory()

        rival.command("rr ${rivals.name}")
        rival.expectChat(MODE_REINFORCE)
        removeWhenDone(CLAIMED)
        rival.hold(BASIC, 2)
        rival.hit(CLAIMED)

        rival.expectChat(STOPPED_REINFORCE)
        expectNotReinforced(CLAIMED)
        rival.expectCarrying(BASIC, 2)
        expectAegis(FRONTIER_BLOCK, worn = true)
    }

    @Scenario(ownWorld = true)
    fun `fortify mode in a rival's Frontier field refuses the placement and takes no material`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val rival = puppet("Rival", CLAIMANT_SPOT)
        val group = owner.createGroup("Claim")
        val rivals = rival.createGroup("Rivals")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        rival.clearInventory()
        rival.give(BASIC, 3)

        rival.command("rf ${rivals.name} $BASIC")
        rival.expectChat(MODE_FORTIFY)
        removeWhenDone(CLAIMED)
        val placed = rival.tryPlace(STONE, CLAIMED)

        rival.expectChat(STOPPED_REINFORCE)
        expect("the block wasn't placed") { if (placed) fail("It was") }
        expectBlock(CLAIMED, null)
        rival.expectCarrying(BASIC, 3)
    }

    @Scenario(ownWorld = true)
    fun `a rival can't reinforce a bed that reaches into a Frontier's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val rival = puppet("Rival", EDGE_SPOT)
        val group = owner.createGroup("Claim")
        val rivals = rival.createGroup("Rivals")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        rival.place(BED, EDGE)
        rival.clearInventory()

        rival.command("rr ${rivals.name}")
        rival.expectChat(MODE_REINFORCE)
        removeWhenDone(EDGE)
        rival.hold(BASIC, 2)
        rival.hit(EDGE)

        rival.expectChat(STOPPED_REINFORCE)
        expectNotReinforced(EDGE)
        rival.expectCarrying(BASIC, 2)
        expectAegis(FRONTIER_BLOCK, worn = true)
    }

    @Scenario(ownWorld = true)
    fun `fortify mode doesn't place a bed that reaches into a rival's Frontier field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val rival = puppet("Rival", EDGE_SPOT)
        val group = owner.createGroup("Claim")
        val rivals = rival.createGroup("Rivals")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        rival.clearInventory()
        rival.give(BASIC, 3)

        rival.command("rf ${rivals.name} $BASIC")
        rival.expectChat(MODE_FORTIFY)
        removeWhenDone(EDGE)
        rival.tryPlace(BED, EDGE)

        rival.expectChat(STOPPED_REINFORCE)
        expectBlock(EDGE, null)
        rival.expectCarrying(BASIC, 3)
    }

    @Scenario(ownWorld = true)
    fun `a rival reinforces a bed that stops at the edge of a Frontier's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val rival = puppet("Rival", EDGE_SPOT)
        val group = owner.createGroup("Claim")
        val rivals = rival.createGroup("Rivals")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        rival.place(BED, PAST_EDGE)
        rival.clearInventory()

        rival.command("rr ${rivals.name}")
        rival.expectChat(MODE_REINFORCE)
        removeWhenDone(PAST_EDGE)
        rival.hold(BASIC, 2)
        rival.hit(PAST_EDGE)

        rival.expectChat(REINFORCE_DONE)
        expectReinforced(PAST_EDGE, rivals, BASIC)
        expectAegis(FRONTIER_BLOCK, worn = false)
    }

    @Scenario(ownWorld = true)
    fun `a rival's reinforced chest doesn't grow into a Frontier's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val rival = puppet("Rival", FAR_EDGE_SPOT)
        val group = owner.createGroup("Claim")
        val rivals = rival.createGroup("Rivals")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        rival.placeReinforced(CHEST, PAST_FAR_EDGE, rivals)

        rival.tryPlace(CHEST, FAR_EDGE)
        rival.expectChat(STOPPED_REINFORCE)
        expectBlock(PAST_FAR_EDGE, CHEST)
        expectBlock(FAR_EDGE, CHEST)
        expectReinforced(PAST_FAR_EDGE, rivals)
        expectNotReinforced(FAR_EDGE)
        expectAegis(FRONTIER_BLOCK, worn = true)
    }

    @Scenario(ownWorld = true)
    fun `fortify mode doesn't reinforce a chest that joins one in a rival's Frontier field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val rival = puppet("Rival", FAR_EDGE_SPOT)
        val group = owner.createGroup("Claim")
        val rivals = rival.createGroup("Rivals")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        rival.place(CHEST, FAR_EDGE)
        rival.clearInventory()
        rival.give(BASIC, 3)

        rival.command("rf ${rivals.name} $BASIC")
        rival.expectChat(MODE_FORTIFY)
        removeWhenDone(FAR_EDGE)
        removeWhenDone(PAST_FAR_EDGE)
        rival.tryPlace(CHEST, PAST_FAR_EDGE)

        rival.expectChat(STOPPED_REINFORCE)
        expectNotReinforced(FAR_EDGE)
        expectNotReinforced(PAST_FAR_EDGE)
        rival.expectCarrying(BASIC, 3)
        expectAegis(FRONTIER_BLOCK, worn = true)
    }

    @Scenario(ownWorld = true)
    fun `a member's reinforced chest grows into their Frontier's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", FAR_EDGE_SPOT)
        val group = owner.createGroup("Claim", member)
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        member.placeReinforced(CHEST, PAST_FAR_EDGE, group)

        member.tryPlace(CHEST, FAR_EDGE)
        expectBlock(FAR_EDGE, LARGE_CHEST)
        expectReinforced(FAR_EDGE, group)
        expectAegis(FRONTIER_BLOCK, worn = false)
    }

    @Scenario(ownWorld = true)
    fun `a rival can place an Aegis block in a Frontier's field but can't raise its field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val rival = puppet("Rival", CLAIMANT_SPOT)
        val group = owner.createGroup("Claim")
        val rivals = rival.createGroup("Rivals")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        rival.placeAegis(CITADEL, CLAIMED)
        rival.clearInventory()

        rival.command("rr ${rivals.name}")
        rival.expectChat(MODE_REINFORCE)
        removeWhenDone(CLAIMED)
        rival.hold(BASIC, 2)
        rival.hit(CLAIMED)

        rival.expectChat(STOPPED_REINFORCE)
        expectNotReinforced(CLAIMED)
        expectNoAegis(CLAIMED)
    }

    @Scenario(ownWorld = true)
    fun `members reinforce freely in their Frontier's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", CLAIMANT_SPOT)
        val group = owner.createGroup("Claim", member)
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        member.place(STONE, CLAIMED)
        member.clearInventory()

        member.command("rr ${group.name}")
        member.expectChat(MODE_REINFORCE)
        removeWhenDone(CLAIMED)
        member.hold(BASIC, 2)
        member.hit(CLAIMED)

        member.expectChat(REINFORCE_DONE)
        expectReinforced(CLAIMED, group, BASIC)
        expectAegis(FRONTIER_BLOCK, worn = false)
    }

    private companion object {
        // A bed fills two blocks towards the Frontier: one at EDGE has its nearer half in the field, 64 blocks out
        val EDGE = pos(-65, 1, 0)
        val PAST_EDGE = pos(-66, 1, 0)
        val EDGE_SPOT = pos(-68, 1, 0)

        // The last spot in the field on the other side. A chest right past it grows into it to join one there.
        val FAR_EDGE = pos(64, 1, 0)
        val PAST_FAR_EDGE = pos(65, 1, 0)
        val FAR_EDGE_SPOT = pos(67, 1, 0)
    }
}
