package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.protocol.InteractionType
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.DOOR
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
        stranger.expectChat(USE_LOCKED)
        expectDoor(REINFORCED, open = false)
        expectDoor(BESIDE, open = false)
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
    }
}
