package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.protocol.packets.world.ServerSetBlock
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketWatcher
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.DOOR
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.NEXT_BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.USE_LOCKED
import net.civhorizons.horizons.reinforcement.model.ReinforcementPermission
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Who may open a reinforced container.
 *
 * The chest under test is at [BLOCK]. Its owner stands behind it, at [OWNER_SPOT], and everyone else next to them.
 */
@Scenarios
class ReinforcementAccessScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger can't open a reinforced chest, a member can`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforced(CHEST, BLOCK, group)

        expectLocked(stranger)
        expectOpens(member)
    }

    @Scenario
    fun `a member whose role lacks Access can't open it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforced(CHEST, BLOCK, group)

        owner.setPermission(group, Group.DEFAULT_MEMBER_ROLE, ReinforcementPermission.ACCESS, granted = false)
        expectLocked(member)
        expectOpens(owner)
    }

    @Scenario
    fun `a removed member loses access`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Keep", member)
        owner.placeReinforced(CHEST, BLOCK, group)
        expectOpens(member)

        owner.removeMember(group, member)
        expectLocked(member)
    }

    @Scenario
    fun `a deleted group's blocks grant nobody anything`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)
        owner.placeReinforced(STONE, NEXT_BLOCK, group)

        owner.deleteGroup(group)
        expectLocked(owner)

        owner.breakBlock(NEXT_BLOCK)
        owner.expectNotification(BREAK_REINFORCED)
        expectBlock(NEXT_BLOCK, STONE)
    }

    @Scenario
    fun `a locked chest and door shake for whoever tries them, without changing`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        val shown = shownBlocks(stranger, BLOCK)

        for (item in listOf(CHEST, DOOR)) {
            owner.placeReinforced(item, BLOCK, group)
            pause(300.milliseconds)
            shown.clear()
            expectLocked(stranger)
            eventually("${stranger.name} sees $item shake, then stop", explain = { "They were shown $shown" }) {
                shown.toList() == listOf("*${item}_Horizons_Rattle", item)
            }
            expectIntact(BLOCK, item, group)
            removeReinforcement(BLOCK)
            owner.breakBlock(BLOCK)
            // The limit on repeats
            pause(1.seconds)
        }
    }

    /**
     * The blocks [actor] is sent one at a time for [spot], from now on.
     *
     * Scenarios running at the same time share a world, so [actor] is sent the blocks changing in the next area too.
     */
    private fun HorizonsScenarioContext.shownBlocks(actor: Actor, spot: Pos): MutableList<String> {
        val target = at(spot)
        val shown = CopyOnWriteArrayList<String>()
        val watcher = PacketAdapters.registerOutbound(
            PlayerPacketWatcher { player, packet ->
                val isShown = player.uuid == actor.uuid && packet is ServerSetBlock &&
                    target.equals(packet.x, packet.y, packet.z)
                if (isShown) {
                    shown += BlockType.getAssetMap().getAsset(packet.blockId)?.id.toString()
                }
            },
        )
        onCleanUp { PacketAdapters.deregisterOutbound(watcher) }
        return shown
    }

    private fun HorizonsScenarioContext.expectLocked(actor: Actor) {
        val opened = actor.use(BLOCK)
        actor.expectNotification(USE_LOCKED)
        expect("${actor.name} couldn't open it") { if (opened) fail("It did") }
    }

    private fun HorizonsScenarioContext.expectOpens(actor: Actor) {
        val opened = actor.use(BLOCK)
        actor.expectNoNotification(USE_LOCKED)
        expect("${actor.name} opened it") { if (!opened) fail("It was refused") }
    }
}
