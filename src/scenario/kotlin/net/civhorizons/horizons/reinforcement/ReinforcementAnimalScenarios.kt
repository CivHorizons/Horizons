package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.builtin.adventure.farming.states.CoopBlock
import com.hypixel.hytale.codec.EmptyExtraInfo
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.inventory.InventoryComponent
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.npc.metadata.CapturedNPCMetadata
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.BAIT
import net.civhorizons.horizons.ScenarioItems.BAITED_TRAP
import net.civhorizons.horizons.ScenarioItems.CAPTURE_CRATE
import net.civhorizons.horizons.ScenarioItems.CHICKEN
import net.civhorizons.horizons.ScenarioItems.COOP
import net.civhorizons.horizons.ScenarioItems.FISHING_TRAP
import net.civhorizons.horizons.ScenarioItems.WATER_SOURCE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.USE_LOCKED
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Fishing traps, which a player baits, and coops, which a player puts animals in from a capture crate. Reinforced ones
 * are only for their group's members.
 *
 * A trap floats on water at [TRAP], and a coop stands at [BLOCK]. Water and animals aren't cleared away between
 * scenarios, so each has a world of its own.
 */
@Scenarios
class ReinforcementAnimalScenarios : ScenarioSuite {

    @Scenario(ownWorld = true)
    fun `a stranger can't bait a reinforced fishing trap`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        floatTrap(owner)
        reinforce(TRAP, group)

        bait(stranger)
        stranger.expectNotification(USE_LOCKED)
        expectBlock(TRAP, FISHING_TRAP)
        stranger.expectHolding(BAIT)
    }

    @Scenario(ownWorld = true)
    fun `a member baits their group's reinforced fishing trap`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        floatTrap(owner)
        reinforce(TRAP, group)

        bait(owner)
        expectBlock(TRAP, BAITED_TRAP)
        owner.expectCarrying(BAIT, 0)
        expectReinforced(TRAP, group)
    }

    @Scenario(ownWorld = true)
    fun `a stranger baits an unreinforced fishing trap`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        floatTrap(owner)

        bait(stranger)
        expectBlock(TRAP, BAITED_TRAP)
    }

    @Scenario(ownWorld = true)
    fun `a stranger can't put an animal in a reinforced coop`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(COOP, BLOCK, group)

        openCrate(stranger)
        stranger.expectNotification(USE_LOCKED)
        expectResidents(0)
        expectCrate(stranger, full = true)
    }

    @Scenario(ownWorld = true)
    fun `a member puts an animal in their group's reinforced coop`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(COOP, BLOCK, group)

        openCrate(owner)
        expectResidents(1)
        expectCrate(owner, full = false)
    }

    @Scenario(ownWorld = true)
    fun `a stranger puts an animal in an unreinforced coop`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.place(COOP, BLOCK)

        openCrate(stranger)
        expectResidents(1)
        expectCrate(stranger, full = false)
    }

    private fun HorizonsScenarioContext.floatTrap(fisher: Actor) {
        setFluid(BLOCK, WATER_SOURCE)
        fisher.place(FISHING_TRAP, TRAP)
    }

    private fun HorizonsScenarioContext.bait(fisher: Actor) {
        fisher.hold(BAIT)
        fisher.interact(InteractionType.Secondary, TRAP)
    }

    /**
     * Have [farmer] hold a crate with a chicken in it, and open it at the coop.
     */
    private fun HorizonsScenarioContext.openCrate(farmer: Actor) {
        farmer.hold(CAPTURE_CRATE)
        farmer.puppet.onWorld { ref, store ->
            val hotbar = checkNotNull(store.getComponent(ref, InventoryComponent.Hotbar.getComponentType()))
            val chicken = CapturedNPCMetadata().apply { npcNameKey = CHICKEN }
            val crate = ItemStack(CAPTURE_CRATE).withMetadata(CapturedNPCMetadata.KEYED_CODEC, chicken)
            hotbar.inventory.setItemStackForSlot(hotbar.activeSlot.toShort(), crate)
        }.await()
        farmer.interact(InteractionType.Primary, BLOCK)
    }

    private fun HorizonsScenarioContext.expectResidents(count: Int) {
        var found = -1
        eventually("$count animals live in the coop", explain = { "$found do" }) {
            found = onWorld {
                val coop = checkNotNull(blockEntityAt(BLOCK, CoopBlock.getComponentType())) { "There is no coop" }
                CoopBlock.CODEC.encode(coop, EmptyExtraInfo.EMPTY).getArray("Residents").size
            }
            found == count
        }
    }

    private fun HorizonsScenarioContext.expectCrate(farmer: Actor, full: Boolean) =
        expect("${farmer.name}'s crate is ${if (full) "full" else "empty"}") {
            val crate = farmer.puppet.onWorld { ref, store -> InventoryComponent.getItemInHand(store, ref) }.await()
            val animal = crate?.getFromMetadataOrNull(CapturedNPCMetadata.KEY, CapturedNPCMetadata.CODEC)
            if (crate?.itemId != CAPTURE_CRATE || (animal != null) != full) fail("It is $crate")
        }

    private companion object {
        // Floating on the water at BLOCK
        val TRAP = pos(0, 2, 0)
    }
}
