package net.civhorizons.horizons.moderation

import com.hypixel.hytale.server.core.modules.entity.damage.Damage
import com.hypixel.hytale.server.core.modules.entity.damage.DamageCause
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.PageView
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.seconds

/**
 * Players being told about their warnings.
 */
@Scenarios
class WarningScenarios : ScenarioSuite {

    private val service get() = Horizons.instance.moderationModule.service

    @Scenario
    fun `a player who is online is told about a warning, and it is recorded once they confirm it`() = scenario {
        val player = puppet("Player")
        cleanUpAfter(player)
        warn(player, "Spamming in chat")

        val page = player.expectWarning()
        page.expectText("#Reason", "Spamming in chat")
        page.click("#ConfirmButton")

        player.expectNoPage()
        expect("the warning is confirmed") {
            if (unconfirmed(player) != 0) fail("The warning isn't confirmed")
        }
        player.rejoin()
        player.expectNoPage()
    }

    @Scenario
    fun `a player who closes a warning without confirming it is told again when they join`() = scenario {
        val player = puppet("Player")
        cleanUpAfter(player)
        warn(player, "Spamming in chat")
        player.expectWarning()
        player.closePage()
        expect("the warning isn't confirmed") {
            if (unconfirmed(player) != 1) fail("Closing the page confirmed the warning")
        }

        player.rejoin()
        player.expectWarning().expectText("#Reason", "Spamming in chat")
    }

    @Scenario
    fun `several warnings are shown one after another`() = scenario {
        val player = puppet("Player")
        cleanUpAfter(player)
        warn(player, "First")
        warn(player, "Second")

        val page = player.expectWarning()
        page.expectText("#Reason", "First")
        page.click("#ConfirmButton")
        page.expectText("#Reason", "Second")
        page.click("#ConfirmButton")
        player.expectNoPage()
    }

    @Scenario
    fun `a warning waits until the player closes the page they have open`() = scenario {
        val player = puppet("Player")
        cleanUpAfter(player)
        player.command("groups")
        player.expectPage("GroupsHomePage")
        warn(player, "Spamming in chat")
        expect("${player.name} keeps the page they had open") {
            if (player.page.key?.contains("WarningPage") == true) fail("The warning took its place")
        }

        player.closePage()
        player.expectWarning()
    }

    @Scenario
    fun `a warning doesn't take the place of the death screen`() = scenario {
        val player = puppet("Player")
        cleanUpAfter(player)
        action("${player.name} dies") {
            onWorld {
                val ref = checkNotNull(player.playerRef.reference)
                val cause = checkNotNull(DamageCause.PHYSICAL)
                DeathComponent.tryAddComponent(ref.store, ref, Damage(Damage.NULL_SOURCE, cause, LETHAL))
            }
        }
        player.expectPage("RespawnPage")
        warn(player, "Spamming in chat")
        // Long enough for it to be tried again
        pause(4.seconds)
        expect("${player.name} is still dead, without the warning") {
            if (player.page.key?.contains("WarningPage") == true) fail("The warning is open")
            val isDead = onWorld {
                val ref = checkNotNull(player.playerRef.reference)
                ref.store.getComponent(ref, DeathComponent.getComponentType()) != null
            }
            if (!isDead) fail("The warning respawned them")
        }

        action("${player.name} respawns") {
            onWorld {
                val ref = checkNotNull(player.playerRef.reference)
                DeathComponent.respawn(ref.store, ref)
            }
        }
        player.expectWarning()
    }

    @Scenario
    fun `a warning is shown again after the player changes worlds with it open`() = scenario {
        val player = puppet("Player")
        cleanUpAfter(player)
        warn(player, "Spamming in chat")
        player.expectWarning()

        player.teleport(pos(0, 1, 0), createWorld())
        player.expectWarning().expectText("#Reason", "Spamming in chat")
    }

    private fun HorizonsScenarioContext.warn(player: Actor, reason: String) =
        action("${player.name} is warned: $reason") { service.warn(player.uuid, player.name, reason, issuer = null) }

    // It can take a few seconds if something else was on their screen
    private fun Actor.expectWarning(): PageView = expectPage("WarningPage", within = 5.seconds)

    private fun unconfirmed(player: Actor) = service.getRecord(player.uuid).unconfirmedWarnings().size

    /**
     * Puppets keep the same id between runs, so a warning left behind would open in the next one.
     */
    private fun HorizonsScenarioContext.cleanUpAfter(player: Actor) = onCleanUp {
        service.getRecord(player.uuid).unconfirmedWarnings().forEach { service.confirm(player.uuid, it.id) }
    }

    private companion object {
        const val LETHAL = 10_000f
    }
}
