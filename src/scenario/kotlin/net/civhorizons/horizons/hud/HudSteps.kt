package net.civhorizons.horizons.hud

import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.universe.world.World
import net.civhorizons.horizons.aegis.model.AegisKind
import net.civhorizons.horizons.aegis.model.ShownField
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.hud.model.HudStatus
import net.civhorizons.horizons.hud.ui.GROUP_COLOR
import net.civhorizons.horizons.hud.ui.HitBlockHud
import net.civhorizons.horizons.hud.ui.RED
import net.civhorizons.horizons.hud.ui.StatusHud
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.ScenarioContext
import kotlin.math.ceil

/**
 * Scenario steps for the HUD.
 */
interface HudSteps : ScenarioContext {

    /**
     * Expect the puppet to have been shown a HUD in [on], the scenario's own world by default, with exactly [status].
     */
    fun Actor.expectHud(status: HudStatus, on: World = world) {
        var found: StatusHud? = null
        eventually("$name's HUD shows $status", explain = { "It shows ${found?.status} in ${found?.world}" }) {
            found = puppet.onWorld { ref, store ->
                val player = checkNotNull(store.getComponent(ref, Player.getComponentType()))
                player.hudManager.getCustomHud(StatusHud.KEY) as? StatusHud
            }.await()
            found?.status == status && found?.world == on.name
        }
    }

    /**
     * Expect the puppet's HUD to show only that it is in a [kind] field of [group], and the group only if [isMember].
     */
    fun Actor.expectField(kind: AegisKind, group: Group, isMember: Boolean) {
        expectHud(HudStatus(field = ShownField(kind, group.uuid, group.path.takeIf { isMember })))
        val hud = expectHud(StatusHud.KEY)
        hud.expectText("#FieldGroup", if (isMember) group.path else "Unknown Group")
    }

    /**
     * Expect the puppet's game to have been sent the strength left of [reinforcement], on the block it is hitting, and
     * that it is reinforced to [group], or to one the puppet isn't in if that is null.
     */
    fun Actor.expectHitBlock(reinforcement: BlockReinforcement, group: Group?) {
        val hud = expectHud(HitBlockHud.KEY)
        val left = ceil(reinforcement.health).toInt()
        hud.expectText("#Strength", "$left / ${ceil(reinforcement.maxHealth).toInt()}")
        hud.expectText("#Group", group?.path ?: "Unknown Group")
        expect("the group is ${if (group == null) "red" else "blue"}") {
            val color = hud.value("#Group.Style.TextColor")
            if (color != if (group == null) RED else GROUP_COLOR) fail("It is $color")
        }
        expect("it shows ${reinforcement.material}") {
            val shown = hud.value("#Icon.ItemId")
            if (shown != reinforcement.material) fail("It shows $shown")
        }
        hud.expectShown("#Reinforced")
        hud.expectShown("#NotReinforced", shown = false)
    }

    /**
     * Expect the puppet's game to have been told that the block it is hitting isn't reinforced.
     */
    fun Actor.expectHitBlockNotReinforced() {
        val hud = expectHud(HitBlockHud.KEY)
        hud.expectShown("#NotReinforced")
        hud.expectShown("#Reinforced", shown = false)
    }
}
