package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.modules.interaction.components.CarriedBlock
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.EXPLOSIVE_BARREL
import net.civhorizons.horizons.ScenarioItems.POT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BYPASS_OFF
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.USE_LOCKED
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Pots and explosive barrels, which a player picks up whole by using them, and carries in both hands. Only a player who
 * could break a reinforced one at once may pick it up.
 *
 * The pot or barrel stands at [BLOCK], and its owner at [OWNER_SPOT] with strangers next to them.
 */
@Scenarios
class ReinforcementCarryScenarios : ScenarioSuite {

    @Scenario
    fun `with bypass off, a member can't pick up a reinforced pot`() = scenario { expectTooHeavy(POT) }

    @Scenario
    fun `with bypass off, a member can't pick up a reinforced explosive barrel`() = scenario {
        expectTooHeavy(EXPLOSIVE_BARREL)
    }

    @Scenario
    fun `a stranger can't pick up a reinforced pot`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(POT, BLOCK, group)

        pickUp(stranger)
        expectCarriedBlock(stranger, null)
        expectBlock(BLOCK, POT)
        expectReinforced(BLOCK, group)
        expectDamaged(BLOCK, damaged = false)
        stranger.expectNotification(USE_LOCKED)
    }

    @Scenario
    fun `a bypassing member picks up their group's reinforced pot`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(POT, BLOCK, group)

        pickUp(owner)
        expectCarriedBlock(owner, POT)
        expectBlock(BLOCK, null)
        expectNotReinforced(BLOCK)
    }

    @Scenario
    fun `anyone picks up an unreinforced pot`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.place(POT, BLOCK)

        pickUp(stranger)
        expectCarriedBlock(stranger, POT)
        expectBlock(BLOCK, null)
    }

    private fun HorizonsScenarioContext.expectTooHeavy(blockId: String) {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(blockId, BLOCK, group)
        owner.command("rb")
        owner.expectChat(BYPASS_OFF)

        pickUp(owner)
        expectCarriedBlock(owner, null)
        expectBlock(BLOCK, blockId)
        expectReinforced(BLOCK, group)
        expectDamaged(BLOCK, damaged = false)
        owner.expectNotification(BREAK_REINFORCED)
    }

    // A player who leaves drops what they carry, so the puppet's hands are emptied when the scenario ends
    private fun HorizonsScenarioContext.pickUp(actor: Actor) {
        onCleanUp {
            actor.puppet.onWorld { ref, store ->
                store.tryRemoveComponent(ref, CarriedBlock.getComponentType())
            }.await()
        }
        actor.interact(InteractionType.Use, BLOCK)
    }

    private fun HorizonsScenarioContext.expectCarriedBlock(actor: Actor, blockId: String?) {
        var found: String? = null
        eventually("${actor.name} carries ${blockId ?: "no block"}", explain = { "It carries ${found ?: "none"}" }) {
            found = actor.puppet.onWorld { ref, store ->
                store.getComponent(ref, CarriedBlock.getComponentType())?.blockTypeKey
            }.await()
            found == blockId
        }
    }
}
