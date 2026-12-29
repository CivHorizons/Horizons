package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.protocol.InteractionType
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.ScenarioItems.TORCH
import net.civhorizons.horizons.ScenarioItems.WIDE_DOOR
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.USE_LOCKED
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Two doors side by side, which open and close as a pair. Working one of them mustn't move a reinforced one its player
 * couldn't work directly.
 *
 * The reinforced door stands at [REINFORCED] and the one beside it at [BESIDE]. The game turns the second door placed
 * to mirror the first, which makes them a pair. The owner stands at [OWNER_SPOT] and strangers next to them.
 */
@Scenarios
class ReinforcementDoorScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger opening their own door leaves the reinforced one beside it shut`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DOOR, REINFORCED, group)
        stranger.place(DOOR, BESIDE)

        stranger.interact(InteractionType.Use, BESIDE)
        expectDoor(BESIDE, open = true)
        expectDoor(REINFORCED, open = false)
        expectReinforced(REINFORCED, group)
        expectDamaged(REINFORCED, damaged = false)
    }

    @Scenario
    fun `a stranger closing their own door leaves the reinforced one beside it open`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DOOR, REINFORCED, group)
        stranger.place(DOOR, BESIDE)
        owner.interact(InteractionType.Use, REINFORCED)
        expectDoor(REINFORCED, open = true)
        expectDoor(BESIDE, open = true)

        stranger.interact(InteractionType.Use, BESIDE)
        expectDoor(BESIDE, open = false)
        expectDoor(REINFORCED, open = true)
        expectReinforced(REINFORCED, group)
    }

    @Scenario
    fun `a member opens and closes a reinforced door together with the one beside it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforced(DOOR, REINFORCED, group)
        owner.place(DOOR, BESIDE)

        member.interact(InteractionType.Use, BESIDE)
        expectDoor(BESIDE, open = true)
        expectDoor(REINFORCED, open = true)

        member.interact(InteractionType.Use, REINFORCED)
        expectDoor(BESIDE, open = false)
        expectDoor(REINFORCED, open = false)
    }

    @Scenario
    fun `anyone opens and closes two unreinforced doors together`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.place(DOOR, REINFORCED)
        owner.place(DOOR, BESIDE)

        stranger.interact(InteractionType.Use, BESIDE)
        expectDoor(BESIDE, open = true)
        expectDoor(REINFORCED, open = true)

        stranger.interact(InteractionType.Use, BESIDE)
        expectDoor(BESIDE, open = false)
        expectDoor(REINFORCED, open = false)
    }

    @Scenario
    fun `a stranger working a reinforced door directly moves neither of the pair`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DOOR, REINFORCED, group)
        owner.place(DOOR, BESIDE)

        stranger.interact(InteractionType.Use, REINFORCED)
        stranger.expectNotification(USE_LOCKED)
        expectDoor(REINFORCED, open = false)
        expectDoor(BESIDE, open = false)
    }

    @Scenario
    fun `a door doesn't open over reinforced torches, and rattles instead`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        stranger.place(DOOR, BESIDE)
        for (side in SIDES) owner.placeReinforced(TORCH, side, group)

        stranger.interact(InteractionType.Use, BESIDE)
        for (side in SIDES) {
            expectBlock(side, TORCH)
            expectReinforced(side, group)
        }
        expectDoor(BESIDE, open = false)
    }

    @Scenario
    fun `a door opens the other way when a reinforced torch is behind it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        stranger.place(DOOR, BESIDE)
        owner.placeReinforced(TORCH, SIDES.last(), group)

        stranger.interact(InteractionType.Use, BESIDE)
        expectDoor(BESIDE, open = true)
        expectBlock(SIDES.last(), TORCH)
        expectDoor(SIDES.first(), open = true)
        expectReinforced(SIDES.last(), group)
    }

    @Scenario
    fun `a double door stays shut when its other half would open over reinforced torches`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        stranger.place(DOOR, REINFORCED)
        stranger.place(DOOR, BESIDE)
        for (side in OTHER_SIDES) owner.placeReinforced(TORCH, side, group)

        stranger.interact(InteractionType.Use, BESIDE)
        for (side in OTHER_SIDES) expectBlock(side, TORCH)
        expectDoor(BESIDE, open = false)
        expectDoor(REINFORCED, open = false)
    }

    @Scenario
    fun `a wide door doesn't shut over a reinforced torch`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        stranger.place(WIDE_DOOR, REINFORCED)
        stranger.interact(InteractionType.Use, REINFORCED)
        expectDoor(REINFORCED, open = true)
        owner.placeReinforced(TORCH, BESIDE, group)

        stranger.interact(InteractionType.Use, REINFORCED)
        expectBlock(BESIDE, TORCH)
        expectReinforced(BESIDE, group)
        expectDoor(REINFORCED, open = true)
    }

    @Scenario
    fun `a door still opens over an unreinforced torch`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        stranger.place(DOOR, BESIDE)
        owner.place(TORCH, SIDES.last())

        stranger.interact(InteractionType.Use, BESIDE)
        expectDoor(BESIDE, open = true)
        expectDoor(SIDES.last(), open = true)
    }

    private fun HorizonsScenarioContext.expectDoor(at: Pos, open: Boolean) {
        var state: String? = null
        eventually("the door at $at is ${if (open) "open" else "shut"}", explain = { "It is $state" }) {
            state = blockAt(at)?.let { it.getStateForBlock(it) ?: "in no state, ${it.id}" }
            state?.startsWith("OpenDoor") == open
        }
    }

    private companion object {
        val REINFORCED = pos(0, 1, 0)
        val BESIDE = pos(1, 1, 0)
        val OWNER_SPOT = pos(-1, 1, -3)

        // Where the doors at BESIDE and REINFORCED open to: towards the players, and away from them
        val SIDES = listOf(pos(1, 1, -1), pos(1, 1, 1))
        val OTHER_SIDES = listOf(pos(0, 1, -1), pos(0, 1, 1))
    }
}
