package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.ScenarioItems.LARGE_CHEST
import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.ScenarioItems.WIDE_DOOR
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BYPASS_OFF
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_FORTIFY
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.RECENTLY_HIT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Blocks that change shape to join the ones beside them: chests become one large chest, and a wide door turns to face
 * another door. The new shape can reach into spaces next to it, where it mustn't replace a reinforced block. Members
 * can still join their own chests.
 *
 * The first block stands at [BLOCK] and the next one is placed at [EAST] of it. The owner stands at [OWNER_SPOT], and
 * strangers at [STRANGER_SPOT] in reach of every spot.
 */
@Suppress("TooManyFunctions")
@Scenarios
class ReinforcementGrowthScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger's chest doesn't take over the reinforced chest beside it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)
        fillChest(BLOCK, CONTENTS)

        stranger.tryPlace(CHEST, EAST)
        expectIntact(BLOCK, CHEST, group)
        expectChest(BLOCK, CONTENTS)
        expectBlock(EAST, CHEST)
    }

    @Scenario
    fun `a member's chest joins their reinforced one, and all of it is reinforced`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)
        removeWhenDone(EAST)
        fillChest(BLOCK, CONTENTS)

        owner.tryPlace(CHEST, EAST)
        expectIntact(BLOCK, LARGE_CHEST, group)
        expectIntact(EAST, LARGE_CHEST, group)
        expectChest(EAST, CONTENTS)
    }

    @Scenario
    fun `with bypass off, a member's chest stays apart from their reinforced one`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)
        owner.command("rb")
        owner.expectChat(BYPASS_OFF)

        owner.tryPlace(CHEST, EAST)
        expectIntact(BLOCK, CHEST, group)
        expectBlock(EAST, CHEST)
        expectNotReinforced(EAST)
    }

    @Scenario
    fun `fortify mode takes no material for a chest that joins a reinforced one`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)
        removeWhenDone(EAST)
        owner.clearInventory()
        owner.give(BASIC, 2)
        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)

        owner.tryPlace(CHEST, EAST)
        expectIntact(EAST, LARGE_CHEST, group)
        owner.expectCarrying(BASIC, 2)
    }

    @Scenario
    fun `two unreinforced chests become one`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        owner.place(CHEST, BLOCK)
        fillChest(BLOCK, CONTENTS)

        stranger.tryPlace(CHEST, EAST)
        expectBlock(BLOCK, LARGE_CHEST)
        expectBlock(EAST, LARGE_CHEST)
        expectChest(EAST, CONTENTS)
    }

    @Scenario
    fun `fortify mode doesn't reinforce a chest that joins one standing where another was just hit`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.clearInventory()
        owner.placeReinforced(CHEST, BLOCK, group)
        removeWhenDone(EAST)

        stranger.hold(PICKAXE)
        stranger.hit(BLOCK)
        owner.breakBlock(BLOCK)
        owner.place(CHEST, BLOCK)
        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)

        owner.tryPlace(CHEST, EAST)
        owner.expectNotification(RECENTLY_HIT)
        expectNotReinforced(BLOCK)
        expectNotReinforced(EAST)
        owner.expectCarrying(BASIC, 1)
    }

    @Scenario
    fun `a reinforced chest doesn't join one placed where another was just hit`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)

        stranger.hold(PICKAXE)
        stranger.hit(BLOCK)
        owner.breakBlock(BLOCK)
        owner.placeReinforced(CHEST, EAST, group)

        owner.tryPlace(CHEST, BLOCK)
        owner.expectNotification(RECENTLY_HIT)
        expectIntact(EAST, CHEST, group)
        expectBlock(BLOCK, CHEST)
        expectNotReinforced(BLOCK)
    }

    @Scenario
    fun `hitting either half of a large chest keeps both from being reinforced again`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.clearInventory()
        owner.placeReinforced(CHEST, BLOCK, group)
        removeWhenDone(EAST)
        owner.tryPlace(CHEST, EAST)
        expectBlock(EAST, LARGE_CHEST)

        stranger.hold(PICKAXE)
        stranger.hit(EAST)
        owner.breakBlock(EAST)
        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)

        owner.tryPlace(STONE, BLOCK)
        owner.expectNotification(RECENTLY_HIT)
        expectBlock(BLOCK, null)
        // The same notification again so soon isn't shown
        owner.tryPlace(STONE, EAST)
        expectBlock(EAST, null)
        owner.expectCarrying(BASIC, 1)
    }

    @Scenario
    fun `a stranger's wide door doesn't turn over the reinforced door beside it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(DOOR, BLOCK, group)

        stranger.tryPlace(WIDE_DOOR, EAST)
        expectIntact(BLOCK, DOOR, group)
        expectIntact(BLOCK.offset(dy = 1), DOOR, group)
    }

    @Scenario
    fun `a stranger's wide door doesn't turn over reinforced stone above their own door`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        val group = owner.createGroup("Keep")
        for (stone in ABOVE_DOOR) owner.placeReinforced(STONE, stone, group)
        stranger.place(DOOR, BLOCK)

        stranger.tryPlace(WIDE_DOOR, EAST)
        for (stone in ABOVE_DOOR) expectIntact(stone, STONE, group)
    }

    @Scenario
    fun `a wide door turns over an unreinforced door and the stone above it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        for (stone in ABOVE_DOOR) owner.place(STONE, stone)
        owner.place(DOOR, BLOCK)

        stranger.tryPlace(WIDE_DOOR, EAST)
        expectBlock(BLOCK, WIDE_DOOR)
        for (stone in ABOVE_DOOR) expectBlock(stone, WIDE_DOOR)
        expectBlock(EAST.offset(dx = 1), null)
    }

    private companion object {
        val EAST = pos(1, 1, 0)
        val STRANGER_SPOT = pos(-3, 1, 0)

        // The two blocks above a door, as high as a wide door reaches
        val ABOVE_DOOR = listOf(pos(0, 3, 0), pos(0, 4, 0))

        val CONTENTS = mapOf(STONE to 5)
    }
}
