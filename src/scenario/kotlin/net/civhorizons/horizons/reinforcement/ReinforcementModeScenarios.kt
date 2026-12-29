package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.GRASS
import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BYPASS_OFF
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.ERROR_NO_GROUP
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.ERROR_UNKNOWN_GROUP
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.ERROR_UNKNOWN_MATERIAL
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.FORTIFY_OUT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.INFO_NONE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.INFO_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_FORTIFY
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_INFO
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_REINFORCE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.NEXT_BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.REINFORCE_DONE
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The fortify, reinforce and info modes, and their commands.
 *
 * The block under test is at [BLOCK]. Its owner stands behind it, at [OWNER_SPOT], and strangers next to them.
 */
@Scenarios
class ReinforcementModeScenarios : ScenarioSuite {

    @Scenario
    fun `fortify mode reinforces each placed block and uses one material`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.clearInventory()
        owner.give(BASIC, 3)

        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)
        removeWhenDone(BLOCK)
        owner.place(STONE, BLOCK)

        expectReinforced(BLOCK, group, BASIC)
        owner.expectCarrying(BASIC, 2)
    }

    @Scenario
    fun `fortify mode with no material left refuses the placement`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.clearInventory()

        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)
        removeWhenDone(BLOCK)
        val placed = owner.tryPlace(STONE, BLOCK)

        owner.expectChat(FORTIFY_OUT)
        expect("the block wasn't placed") { if (placed) fail("It was") }
        expectBlock(BLOCK, null)
    }

    @Scenario
    fun `placing onto another group's reinforced block doesn't take it over`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val keep = owner.createGroup("Keep")
        val rivals = stranger.createGroup("Rivals")
        owner.placeReinforced(CHEST, BLOCK, keep)
        stranger.clearInventory()
        stranger.give(BASIC, 3)

        stranger.command("rf ${rivals.name} $BASIC")
        stranger.expectChat(MODE_FORTIFY)
        stranger.tryPlace(STONE, BLOCK)

        stranger.expectChat(BREAK_REINFORCED)
        expectReinforced(BLOCK, keep, BASIC)
        expectBlock(BLOCK, CHEST)
        stranger.expectCarrying(BASIC, 3)
    }

    @Scenario
    fun `a fortify placement that fails gives the material back`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(CHEST, BLOCK)
        owner.clearInventory()
        owner.give(BASIC, 3)

        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)
        removeWhenDone(BLOCK)
        owner.tryPlace(STONE, BLOCK)

        owner.expectCarrying(BASIC, 3)
        expectNotReinforced(BLOCK)
        expectBlock(BLOCK, CHEST)
    }

    @Scenario
    fun `fortify mode reinforces a block placed over grass`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(GRASS, BLOCK)
        owner.clearInventory()
        owner.give(BASIC, 3)

        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)
        removeWhenDone(BLOCK)
        owner.place(STONE, BLOCK)

        expectReinforced(BLOCK, group, BASIC)
        owner.expectCarrying(BASIC, 2)
    }

    @Scenario
    fun `with bypass off, placing over grass in fortify mode isn't refused`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(GRASS, BLOCK)
        owner.clearInventory()
        owner.give(BASIC, 3)
        owner.command("rb")
        owner.expectChat(BYPASS_OFF)

        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)
        removeWhenDone(BLOCK)
        owner.place(STONE, BLOCK)

        owner.expectNoChat(BREAK_REINFORCED)
        expectReinforced(BLOCK, group, BASIC)
        owner.expectCarrying(BASIC, 2)
    }

    @Scenario
    fun `reinforce mode reinforces a hit block with the held material`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, BLOCK)
        owner.clearInventory()

        owner.command("rr ${group.name}")
        owner.expectChat(MODE_REINFORCE)
        removeWhenDone(BLOCK)
        owner.hold(BASIC, 2)
        owner.hit(BLOCK)

        owner.expectChat(REINFORCE_DONE)
        expectReinforced(BLOCK, group, BASIC)
        owner.expectCarrying(BASIC, 1)
        expectBlock(BLOCK, STONE)
    }

    @Scenario
    fun `reinforce mode takes a subgroup by its path`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val keep = owner.createGroup("Keep")
        val vault = owner.createSubgroup(keep, "Vault")
        owner.place(STONE, BLOCK)
        owner.clearInventory()

        owner.command("rr ${vault.path}")
        owner.expectChat(MODE_REINFORCE)
        removeWhenDone(BLOCK)
        owner.hold(BASIC, 1)
        owner.hit(BLOCK)

        owner.expectChat(REINFORCE_DONE)
        expectReinforced(BLOCK, vault, BASIC)
    }

    @Scenario
    fun `hitting with a different material replaces the reinforcement and refunds the old one`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        owner.clearInventory()

        owner.command("rr ${group.name}")
        owner.expectChat(MODE_REINFORCE)

        // The same material on an undamaged reinforcement changes nothing and only describes it
        owner.hold(BASIC)
        owner.hit(BLOCK)
        owner.expectChat(INFO_REINFORCED)
        owner.expectCarrying(BASIC, 1)

        owner.hold(REINFORCED)
        owner.hit(BLOCK)
        owner.expectChat(REINFORCE_DONE)
        expectReinforced(BLOCK, group, REINFORCED)
        owner.expectCarrying(REINFORCED, 0)
        owner.expectCarrying(BASIC, 1)
    }

    @Scenario
    fun `info mode reports a block's reinforcement without damaging it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        owner.place(STONE, NEXT_BLOCK)

        stranger.command("ri")
        stranger.expectChat(MODE_INFO)
        stranger.hold(PICKAXE)

        stranger.hit(BLOCK)
        stranger.expectChat(INFO_REINFORCED)
        expectDamaged(BLOCK, damaged = false)

        stranger.hit(NEXT_BLOCK)
        stranger.expectChat(INFO_NONE)
        expectBlock(NEXT_BLOCK, STONE)
    }

    @Scenario
    fun `mode commands with no group or an unknown one explain why`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)

        owner.command("rr")
        owner.expectChat(ERROR_NO_GROUP)
        owner.expectPage("ReinforcementPage")
        owner.closePage()

        owner.command("rf NoSuchGroup")
        owner.expectChat(ERROR_UNKNOWN_GROUP)

        val group = owner.createGroup("Keep")
        owner.command("rf ${group.name} Not_A_Material")
        owner.expectChat(ERROR_UNKNOWN_MATERIAL)

        expect("${owner.name} is in no mode") {
            val mode = reinforcements.players[owner.uuid].mode
            if (mode != Mode.NONE) fail("It is in $mode")
        }
    }
}
