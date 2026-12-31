package net.civhorizons.horizons.moderation

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.modules.accesscontrol.AccessControlModule
import com.hypixel.hytale.server.core.universe.Universe
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioContext
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import java.time.Instant
import java.util.UUID
import com.hypixel.hytale.server.core.modules.accesscontrol.ban.Ban as HytaleBan

/**
 * Bans taking effect. Puppets skip the login itself, so these ask Hytale whether it would refuse the player.
 */
@Scenarios
class BanScenarios : ScenarioSuite {

    private val service get() = Horizons.instance.moderationModule.service

    @Scenario
    fun `a player banned from the game is removed and can't come back until unbanned`() = scenario {
        val player = puppet("Player")
        liftBansAfterwards(player)
        expectRefused(player, false)

        val ban = action("${player.name} is banned") {
            service.ban(player.uuid, player.name, BanScope.GAME, "Cheating", issuer = null)
            checkNotNull(service.getGameBan(player.uuid))
        }
        expectOffline(player)
        expectRefused(player, true)
        expect("${player.name} is told why, and how to appeal") {
            val told = AccessControlModule.get().getDisconnectReason(player.uuid).join().get().text()
            if ("Reason: Cheating" !in told || "appeal at" !in told) fail("They are told: $told")
        }

        action("${player.name} is unbanned") { service.unban(player.uuid, ban.id, by = null) }
        expectRefused(player, false)
    }

    @Scenario
    fun `a player banned only from Discord can keep playing`() = scenario {
        val player = puppet("Player")
        liftBansAfterwards(player)

        action("${player.name} is banned from Discord") {
            service.ban(player.uuid, player.name, BanScope.DISCORD, "Spamming", issuer = null)
        }
        expectRefused(player, false)
        expect("${player.name} is still online") {
            if (!player.isOnline()) fail("${player.name} was disconnected")
        }
    }

    @Scenario
    fun `a ban given through Hytale is recorded and removes the player`() = scenario {
        val player = puppet("Player")
        liftBansAfterwards(player)

        action("${player.name} is banned through Hytale") {
            AccessControlModule.get().ban(HytaleBan(player.uuid, UUID(0, 0), Instant.now(), null, "Griefing"))
        }
        expectOffline(player)
        expectRefused(player, true)
        expect("the ban is on record") {
            if (service.getGameBan(player.uuid)?.reason != "Griefing") fail("The ban isn't on record")
        }
    }

    private fun Message.text(): String = rawText.orEmpty() + children.joinToString("") { it.text() }

    private fun Actor.isOnline() = Universe.get().getPlayer(uuid) != null

    private fun ScenarioContext.expectOffline(player: Actor) =
        eventually("${player.name} is removed", explain = { "${player.name} is still online" }) { !player.isOnline() }

    private fun ScenarioContext.expectRefused(player: Actor, refused: Boolean) =
        expect("${player.name} ${if (refused) "can't" else "can"} join") {
            if (AccessControlModule.get().getDisconnectReason(player.uuid).join().isPresent != refused) {
                fail(if (refused) "Nothing would refuse ${player.name}" else "${player.name} would be refused")
            }
        }

    /**
     * Puppets keep the same id between runs, so a ban left behind would fail the next one.
     */
    private fun ScenarioContext.liftBansAfterwards(player: Actor) = onCleanUp {
        service.getActiveBans(player.uuid).forEach { service.unban(player.uuid, it.id, by = null) }
    }
}
