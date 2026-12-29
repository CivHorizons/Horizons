package net.civhorizons.horizons.hud

import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.hud.ui.HitBlockHud
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The strength shown while a player hits a reinforced block. What info mode shows is in ReinforcementModeScenarios.
 */
@Scenarios
class HitBlockHudScenarios : ScenarioSuite {

    @Scenario
    fun `each hit shows how much strength is left, until the player stops`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        stranger.hold(PICKAXE)

        repeat(3) {
            stranger.hit(BLOCK)
            stranger.expectHitBlock(checkNotNull(reinforcementAt(BLOCK)), group = null)
        }
        expectDamaged(BLOCK)
        expect("the owner isn't shown it") { if (owner.hud(HitBlockHud.KEY).isShown) fail("They are") }

        // As long as the slowest tool leaves between two hits
        pause(700.milliseconds)
        expect("it is still shown between hits") {
            if (!stranger.hud(HitBlockHud.KEY).isShown) fail("It is gone")
        }
        stranger.expectNoHud(HitBlockHud.KEY, within = 3.seconds)
    }

    @Scenario
    fun `breaking through shows nothing left`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        val max = checkNotNull(reinforcementAt(BLOCK)).maxHealth.toInt()

        stranger.hold(PICKAXE)
        stranger.hitUntilBroken(BLOCK)
        stranger.expectHud(HitBlockHud.KEY).expectText("#Strength", "0 / $max")
        stranger.expectNoHud(HitBlockHud.KEY, within = 3.seconds)
    }

    @Scenario
    fun `blocks that aren't reinforced, or that a member bypasses, show nothing`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        owner.place(STONE, PLAIN_BLOCK)

        owner.hold(PICKAXE)
        owner.hit(BLOCK)
        owner.hit(PLAIN_BLOCK)
        pause(500.milliseconds)
        expect("nothing is shown") { if (owner.hud(HitBlockHud.KEY).isShown) fail("The HUD is") }
    }

    private companion object {
        val BLOCK = pos(0, 1, 0)
        val PLAIN_BLOCK = pos(2, 1, 0)
        val OWNER_SPOT = pos(-2, 1, -3)
    }
}
