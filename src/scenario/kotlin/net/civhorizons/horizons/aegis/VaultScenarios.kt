package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_BREAK
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_PLACE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STRANGER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT_BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT_GROUND
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT_NEAR
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT_PAST
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The Vault Aegis: a small field above and below it that stops strangers building and digging.
 *
 * Each scenario has its own patch of flat ground. The Vault stands on the ground at [VAULT_BLOCK]. Its owner stands at
 * [OWNER_SPOT]. Strangers start at [STRANGER_SPOT], outside the field.
 */
@Scenarios
class VaultScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger can't break a block beside a Vault and is told why`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Hold")
        owner.placeReinforcedAegis(VAULT, VAULT_BLOCK, group)
        owner.place(STONE, VAULT_NEAR)

        stranger.breakBlock(VAULT_NEAR)
        stranger.expectChat(STOPPED_BREAK)
        expectBlock(VAULT_NEAR, STONE)
        expectAegis(VAULT_BLOCK, worn = true)
    }

    @Scenario
    fun `a stranger can't dig into the ground under a Vault's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Hold")
        owner.placeReinforcedAegis(VAULT, VAULT_BLOCK, group)
        val ground = checkNotNull(blockAt(VAULT_GROUND)).id

        stranger.breakBlock(VAULT_GROUND)
        stranger.expectChat(STOPPED_BREAK)
        expectBlock(VAULT_GROUND, ground)
    }

    @Scenario
    fun `a stranger can't build beside a Vault`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Hold")
        owner.placeReinforcedAegis(VAULT, VAULT_BLOCK, group)

        check(!stranger.tryPlace(STONE, VAULT_NEAR)) { "The stranger built beside the Vault" }
        stranger.expectChat(STOPPED_PLACE)
    }

    @Scenario
    fun `members dig and build freely around their Vault`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Hold", member)
        owner.placeReinforcedAegis(VAULT, VAULT_BLOCK, group)

        member.place(STONE, VAULT_NEAR)
        member.breakBlock(VAULT_NEAR)
        expectBlock(VAULT_NEAR, null)
        member.expectNoChat(STOPPED_BREAK)
        expectAegis(VAULT_BLOCK, worn = false)
    }

    @Scenario
    fun `a stranger digs freely past a Vault's reach`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Hold")
        owner.placeReinforcedAegis(VAULT, VAULT_BLOCK, group)
        owner.place(STONE, VAULT_PAST)

        stranger.breakBlock(VAULT_PAST)
        expectBlock(VAULT_PAST, null)
        expectAegis(VAULT_BLOCK, worn = false)
    }

    @Scenario
    fun `a reinforced block near a Vault protects itself and costs the field nothing`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Hold")
        owner.placeReinforcedAegis(VAULT, VAULT_BLOCK, group)
        owner.placeReinforced(STONE, VAULT_NEAR, group)

        stranger.breakBlock(VAULT_NEAR)
        expectBlock(VAULT_NEAR, STONE)
        expectAegis(VAULT_BLOCK, worn = false)
    }
}
