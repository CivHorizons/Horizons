package net.civhorizons.horizons.hud

import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * How notifications behave, whichever module sends them.
 */
@Scenarios
class NotificationScenarios : ScenarioSuite {

    @Scenario
    fun `trying a locked chest over and over shows one notification`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)

        repeat(4) { stranger.use(BLOCK) }
        pause(1.seconds)
        stranger.use(BLOCK)
        pause(200.milliseconds)
        val sent = stranger.notifications.filter { it.key == USE_LOCKED }
        // The four quick tries send one, and the later one replaces it on screen
        expect("two were sent, with the same tag") {
            if (sent.size != 2 || sent.any { it.tag == null } || sent[0].tag != sent[1].tag) fail("Sent: $sent")
        }
        expect("none went to chat") { if (stranger.chat.any { it.key == USE_LOCKED }) fail("${stranger.chat}") }
    }

    @Scenario
    fun `invites to two groups don't replace each other`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val invitee = puppet("Invitee", near = owner)
        owner.invite(owner.createGroup("Keep"), invitee)
        owner.invite(owner.createGroup("Farm"), invitee)

        eventually("${invitee.name} is notified of both", explain = { "Sent: ${invitee.notifications}" }) {
            invitee.notifications.filter { it.key == INVITE_RECEIVED }.distinctBy { it.tag }.size == 2
        }
    }

    @Scenario
    fun `reinforcing a block sends no message`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.place(STONE, BLOCK)
        owner.command("rr ${group.name}")
        owner.hold(BASIC)
        owner.expectChat(MODE_REINFORCE)
        removeWhenDone(BLOCK)
        val chat = owner.chat.size
        val notifications = owner.notifications.size

        owner.hit(BLOCK)
        expectReinforced(BLOCK, group, BASIC)
        pause(200.milliseconds)
        expect("nothing was sent") {
            // The game sends messages of its own, such as when a player leaves
            val sent = (owner.chat.drop(chat) + owner.notifications.drop(notifications))
                .filter { it.key?.startsWith("horizons") == true }
            if (sent.isNotEmpty()) fail("Sent: $sent")
        }
    }

    private companion object {
        const val USE_LOCKED = "horizons-reinforcement.use.locked"
        const val MODE_REINFORCE = "horizons-reinforcement.mode.reinforce"
        const val INVITE_RECEIVED = "horizons-groups.invite.received"
        val BLOCK = pos(0, 1, 0)
        val OWNER_SPOT = pos(-2, 1, -3)
    }
}
