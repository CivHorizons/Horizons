package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.FRONTIER
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.STRANGER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT
import net.civhorizons.horizons.aegis.model.AegisKind
import net.civhorizons.horizons.hud.model.HudStatus
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * What players are told when they walk into and out of an Aegis field.
 *
 * The Aegis stands on the ground at [GROUND]. Players start at [STRANGER_SPOT], outside a Citadel's field, and walk to
 * [IN_CITADEL], just inside it.
 */
@Scenarios
class AegisEntryScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger is told of a Citadel, but not whose it is`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforcedAegis(CITADEL, GROUND, group)
        stranger.expectNoTitle(CITADEL_TITLE)

        stranger.walk(IN_CITADEL)
        val title = stranger.expectTitle(CITADEL_TITLE)
        expect("the title doesn't name the group") {
            if (group.name in title.text || title.secondary?.contains(group.name) == true) fail("It says $title")
        }
        stranger.expectField(AegisKind.CITADEL, group, isMember = false)

        stranger.walk(STRANGER_SPOT)
        stranger.expectHud(HudStatus())
    }

    @Scenario
    fun `a member is told which group's field it is`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", STRANGER_SPOT)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforcedAegis(CITADEL, GROUND, group)

        member.walk(IN_CITADEL)
        member.expectTitleText(group.path)
        member.expectField(AegisKind.CITADEL, group, isMember = true)
    }

    @Scenario
    fun `stepping over the edge and back doesn't repeat the title`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforcedAegis(CITADEL, GROUND, group)
        stranger.walk(IN_CITADEL)
        stranger.expectTitle(CITADEL_TITLE)

        stranger.walk(STRANGER_SPOT)
        stranger.expectHud(HudStatus())
        stranger.walk(IN_CITADEL)
        stranger.expectField(AegisKind.CITADEL, group, isMember = false)
        stranger.expectNoTitle(CITADEL_TITLE)
    }

    @Scenario
    fun `only members are told of a Vault`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Hold")
        owner.placeReinforcedAegis(VAULT, GROUND, group)
        owner.expectTitle(VAULT_TITLE)
        owner.expectField(AegisKind.VAULT, group, isMember = true)

        stranger.walk(IN_VAULT)
        stranger.expectNoTitle(VAULT_TITLE)
        stranger.expectHud(HudStatus())
    }

    @Scenario(ownWorld = true)
    fun `walking from a Frontier into its Citadel shows a title, but not walking back out`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", PAST_FRONTIER)
        val group = owner.createGroup("Keep")
        owner.placeReinforcedAegis(FRONTIER, GROUND, group)
        owner.placeReinforcedAegis(CITADEL, BESIDE, group)

        stranger.teleport(STRANGER_SPOT)
        stranger.expectTitle(FRONTIER_TITLE)
        stranger.expectField(AegisKind.FRONTIER, group, isMember = false)
        stranger.walk(IN_CITADEL)
        stranger.expectTitle(CITADEL_TITLE)
        stranger.expectField(AegisKind.CITADEL, group, isMember = false)

        stranger.walk(STRANGER_SPOT)
        stranger.expectField(AegisKind.FRONTIER, group, isMember = false)
        stranger.expectNoTitle(FRONTIER_TITLE)
    }

    @Scenario
    fun `a field that is down isn't shown until it's back up`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforcedAegis(CITADEL, GROUND, group)
        setAegisStrength(GROUND, 0f)

        stranger.walk(IN_CITADEL)
        stranger.expectNoTitle(CITADEL_TITLE)
        stranger.expectHud(HudStatus())
        setAegisStrength(GROUND, 1f)
        stranger.expectTitle(CITADEL_TITLE)
        stranger.expectField(AegisKind.CITADEL, group, isMember = false)
    }

    @Scenario
    fun `another group's field is shown ahead of a player's own`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val rival = puppet("Rival", RIVAL_SPOT)
        val group = owner.createGroup("Keep")
        val rivals = rival.createGroup("Rivals")
        rival.placeReinforcedAegis(VAULT, RIVAL_BLOCK, rivals)
        rival.expectField(AegisKind.VAULT, rivals, isMember = true)

        owner.placeReinforcedAegis(CITADEL, GROUND, group)
        rival.expectField(AegisKind.CITADEL, group, isMember = false)
    }

    private companion object {
        const val FRONTIER_TITLE = "horizons-aegis.kind.frontier"
        const val CITADEL_TITLE = "horizons-aegis.kind.citadel"
        const val VAULT_TITLE = "horizons-aegis.kind.vault"

        val GROUND = pos(0, 1, 0)
        val BESIDE = pos(0, 1, -1)

        val RIVAL_BLOCK = pos(8, 1, 0)
        val RIVAL_SPOT = pos(9, 1, 2)

        // A Frontier's field reaches 64 blocks out
        val PAST_FRONTIER = pos(70, 1, 0)

        // A Citadel's field reaches 16 blocks out, a Vault's 4
        val IN_CITADEL = pos(14, 1, 0)
        val IN_VAULT = pos(3, 1, 0)
    }
}
