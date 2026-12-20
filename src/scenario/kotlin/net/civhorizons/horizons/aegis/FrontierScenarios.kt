package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.CLAIMANT_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.CLAIMED
import net.civhorizons.horizons.aegis.AegisScenarioValues.FRONTIER
import net.civhorizons.horizons.aegis.AegisScenarioValues.FRONTIER_BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_REINFORCE
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_FORTIFY
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_REINFORCE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.REINFORCE_DONE
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The Frontier Aegis: a wide field that lets anyone build, but stops other groups reinforcing, which also keeps them
 * from raising an Aegis of their own.
 *
 * A Frontier's field reaches past a scenario's patch of ground, so each scenario has its own world. The Frontier stands
 * at [FRONTIER_BLOCK], with its owner at [OWNER_SPOT]. A rival group's claimant stands at [CLAIMANT_SPOT], beside
 * [CLAIMED], well inside the field.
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
}
