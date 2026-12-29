package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.builtin.crafting.component.CraftingManager
import com.hypixel.hytale.protocol.packets.window.CraftRecipeAction
import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.FURNACE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.ScenarioItems.TARGET
import net.civhorizons.horizons.ScenarioItems.TORCH
import net.civhorizons.horizons.ScenarioItems.WORKBENCH
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.UPGRADE_BLOCKED
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.seconds

/**
 * Benches, which craft and upgrade with what is in the chests around them. A bench may only take from a reinforced
 * chest for a player who could open it.
 *
 * The chest under test is at [LOCKED], and its owner stands at [OWNER_SPOT] with a bench at [OWNER_BENCH]. Everyone
 * else stands at [BENCH_SPOT] and uses the bench at [BENCH]. Both benches are in reach of every chest.
 */
@Suppress("TooManyFunctions")
@Scenarios
class ReinforcementBenchScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger's bench doesn't craft from a reinforced chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", BENCH_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, LOCKED, group)
        fillChest(LOCKED, TORCH_PARTS)
        stranger.place(WORKBENCH, BENCH)

        openBench(stranger, BENCH)
        craft(stranger, TORCH)
        stranger.expectCarrying(TORCH, 0)
        expectChest(LOCKED, TORCH_PARTS)
    }

    @Scenario
    fun `a stranger's bench doesn't tell them what is in a reinforced chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", BENCH_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, LOCKED, group)
        fillChest(LOCKED, TORCH_PARTS)
        stranger.place(WORKBENCH, BENCH)

        openBench(stranger, BENCH)
        expectOffered(stranger, emptyMap())
    }

    @Scenario
    fun `a member's bench crafts from a reinforced chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", BENCH_SPOT)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforced(CHEST, LOCKED, group)
        fillChest(LOCKED, TORCH_PARTS)
        member.place(WORKBENCH, BENCH)

        openBench(member, BENCH)
        expectOffered(member, TORCH_PARTS)
        craft(member, TORCH)
        member.expectCarrying(TORCH, TORCHES_CRAFTED)
        expectChest(LOCKED, emptyMap())
    }

    @Scenario
    fun `anyone's bench crafts from an unreinforced chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", BENCH_SPOT)
        owner.place(CHEST, LOCKED)
        fillChest(LOCKED, TORCH_PARTS)
        stranger.place(WORKBENCH, BENCH)

        openBench(stranger, BENCH)
        expectOffered(stranger, TORCH_PARTS)
        craft(stranger, TORCH)
        stranger.expectCarrying(TORCH, TORCHES_CRAFTED)
        expectChest(LOCKED, emptyMap())
    }

    @Scenario
    fun `a stranger's bench uses only the open chest when a reinforced one is as near`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", BENCH_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, LOCKED, group)
        owner.place(CHEST, OPEN)
        fillChest(LOCKED, TORCH_PARTS)
        fillChest(OPEN, TORCH_PARTS)
        stranger.place(WORKBENCH, BENCH)

        openBench(stranger, BENCH)
        // The open chest holds enough for one of the two
        craft(stranger, TORCH)
        craft(stranger, TORCH)
        expectChest(LOCKED, TORCH_PARTS)
        expectChest(OPEN, emptyMap())
        stranger.expectCarrying(TORCH, TORCHES_CRAFTED)
    }

    @Scenario
    fun `a player who loses access while crafting takes no more from the chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", BENCH_SPOT)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforced(CHEST, LOCKED, group)
        fillChest(LOCKED, mapOf(FIBRE to 5))
        member.place(WORKBENCH, BENCH)

        openBench(member, BENCH)
        craft(member, TARGET, quantity = 5)
        eventually("the first is being made", explain = { "The chest holds ${chestAt(LOCKED)}" }) {
            chestAt(LOCKED) != mapOf(FIBRE to 5)
        }
        owner.removeMember(group, member)
        val left = chestAt(LOCKED)
        eventually("the queue ends", within = QUEUE_TIME, explain = { "${queued(member)} are left" }) {
            queued(member) == 0
        }
        expectChest(LOCKED, left)
    }

    @Scenario
    fun `a member's queue of crafts takes them all from a reinforced chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", BENCH_SPOT)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforced(CHEST, LOCKED, group)
        fillChest(LOCKED, mapOf(FIBRE to 2))
        member.place(WORKBENCH, BENCH)

        openBench(member, BENCH)
        craft(member, TARGET, quantity = 2)
        eventually("the queue ends", within = QUEUE_TIME, explain = { "${queued(member)} are left" }) {
            queued(member) == 0
        }
        member.expectCarrying(TARGET, 2)
        expectChest(LOCKED, emptyMap())
    }

    @Scenario
    fun `a stranger's furnace doesn't upgrade from a reinforced chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", BENCH_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, LOCKED, group)
        fillChest(LOCKED, UPGRADE_PARTS.mapValues { it.value * 2 })
        stranger.place(FURNACE, BENCH)
        owner.place(FURNACE, OWNER_BENCH)

        // The owner's starts last, so once it is done the stranger's would be too
        openBench(stranger, BENCH)
        upgrade(stranger)
        openBench(owner, OWNER_BENCH)
        upgrade(owner)
        expectTier(OWNER_BENCH, 2)
        expectTier(BENCH, 1)
        expectChest(LOCKED, UPGRADE_PARTS)
    }

    @Scenario
    fun `a player who loses access during an upgrade doesn't get it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", BENCH_SPOT)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforced(CHEST, LOCKED, group)
        fillChest(LOCKED, UPGRADE_PARTS.mapValues { it.value * 2 })
        member.place(FURNACE, BENCH)
        owner.place(FURNACE, OWNER_BENCH)

        openBench(member, BENCH)
        upgrade(member)
        owner.removeMember(group, member)
        openBench(owner, OWNER_BENCH)
        upgrade(owner)
        expectTier(OWNER_BENCH, 2)
        expectTier(BENCH, 1)
        expectChest(LOCKED, UPGRADE_PARTS)
    }

    @Scenario
    fun `a member's furnace upgrades from a reinforced chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", BENCH_SPOT)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforced(CHEST, LOCKED, group)
        fillChest(LOCKED, UPGRADE_PARTS)
        member.place(FURNACE, BENCH)

        openBench(member, BENCH)
        upgrade(member)
        expectTier(BENCH, 2)
        expectChest(LOCKED, emptyMap())
    }

    @Scenario
    fun `anyone's furnace upgrades from an unreinforced chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", BENCH_SPOT)
        owner.place(CHEST, LOCKED)
        fillChest(LOCKED, UPGRADE_PARTS)
        stranger.place(FURNACE, BENCH)

        openBench(stranger, BENCH)
        upgrade(stranger)
        expectTier(BENCH, 2)
        expectChest(LOCKED, emptyMap())
    }

    @Scenario
    fun `a workbench doesn't upgrade into the reinforced blocks above it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", BENCH_SPOT)
        val group = owner.createGroup("Keep")
        for (stone in ABOVE_BENCH) owner.placeReinforced(STONE, stone, group)
        stranger.place(WORKBENCH, BENCH)
        owner.place(WORKBENCH, OWNER_BENCH)
        WORKBENCH_UPGRADE.forEach { (item, count) ->
            stranger.give(item, count)
            owner.give(item, count)
        }

        openBench(stranger, BENCH)
        upgrade(stranger)
        stranger.expectNotification(UPGRADE_BLOCKED)
        // The owner's starts last, so once it is done the stranger's would be too
        openBench(owner, OWNER_BENCH)
        upgrade(owner)
        expectTier(OWNER_BENCH, 2)
        expectTier(BENCH, 1)
        for (stone in ABOVE_BENCH) {
            expectBlock(stone, STONE)
            expectReinforced(stone, group)
        }
        WORKBENCH_UPGRADE.forEach { (item, count) -> stranger.expectCarrying(item, count) }
    }

    @Scenario
    fun `a workbench doesn't upgrade into a block reinforced above it meanwhile`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", BENCH_SPOT)
        val group = owner.createGroup("Keep")
        stranger.place(WORKBENCH, BENCH)
        owner.place(WORKBENCH, OWNER_BENCH)
        WORKBENCH_UPGRADE.forEach { (item, count) ->
            stranger.give(item, count)
            owner.give(item, count)
        }

        openBench(stranger, BENCH)
        upgrade(stranger)
        for (stone in ABOVE_BENCH) owner.placeReinforced(STONE, stone, group)
        // It can come as soon as the first stone is reinforced, before the second is placed
        eventually("${stranger.name} is told why", explain = { "Sent: ${stranger.notifications}" }) {
            stranger.notifications.any { it.key == UPGRADE_BLOCKED }
        }
        // The owner's starts last, so once it is done the stranger's would be too
        openBench(owner, OWNER_BENCH)
        upgrade(owner)
        expectTier(OWNER_BENCH, 2)
        expectTier(BENCH, 1)
        for (stone in ABOVE_BENCH) expectIntact(stone, STONE, group)
        WORKBENCH_UPGRADE.forEach { (item, count) -> stranger.expectCarrying(item, count) }
    }

    /**
     * What the open bench tells its player is in the chests around it.
     */
    private fun HorizonsScenarioContext.expectOffered(actor: Actor, contents: Map<String, Int>) =
        expect("${actor.name}'s bench offers $contents from chests") {
            val window = bench(actor)
            val offered = onWorld { window.extraResourcesSection.toPacket() }.resources.orEmpty()
                .associate { it.itemId to it.quantity }
            if (offered != contents) fail("It offers $offered")
        }

    private fun HorizonsScenarioContext.craft(actor: Actor, itemId: String, quantity: Int = 1) =
        action("${actor.name} crafts $quantity $itemId") {
            val recipe = CraftingRecipe.getAssetMap().assetMap.values.single { it.primaryOutput?.itemId == itemId }
            press(actor, CraftRecipeAction(recipe.id, quantity))
        }

    private fun HorizonsScenarioContext.queued(actor: Actor): Int = actor.puppet.onWorld { ref, store ->
        checkNotNull(store.getComponent(ref, CraftingManager.getComponentType())).remainingQueueSize
    }.await()

    private companion object {
        val LOCKED = pos(0, 1, 0)
        val OPEN = pos(0, 1, 2)
        val BENCH = pos(4, 1, 0)
        val BENCH_SPOT = pos(4, 1, -3)
        val OWNER_BENCH = pos(-4, 1, 0)

        const val FIBRE = "Ingredient_Fibre"

        // What one craft of torches takes and makes
        val TORCH_PARTS = mapOf(FIBRE to 1, "Ingredient_Tree_Sap" to 1, "Ingredient_Stick" to 1)
        const val TORCHES_CRAFTED = 4

        // What a furnace's first upgrade takes
        val UPGRADE_PARTS = listOf("Copper", "Iron", "Thorium", "Cobalt").associate { "Ingredient_Bar_$it" to 5 }

        // The space an upgraded workbench at BENCH takes above it
        val ABOVE_BENCH = listOf(pos(4, 2, 0), pos(5, 2, 0))

        val QUEUE_TIME = 15.seconds
    }
}
