package net.civhorizons.horizons.hud.ui

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.hud.model.HitBlock
import net.civhorizons.horizons.util.itemName
import kotlin.math.ceil

/**
 * How much of a block's reinforcement is left, above the hotbar while a player hits it.
 *
 * @param world the name of the world it was shown in
 */
class HitBlockHud(playerRef: PlayerRef, val world: String, block: HitBlock) : CustomUIHud(playerRef, KEY) {

    var block = block
        private set

    /**
     * Show [new], if it's any different from what is on screen.
     */
    fun change(new: HitBlock) {
        if (new == block) return
        block = new
        update(false, UICommandBuilder().also(::write))
    }

    override fun build(commandBuilder: UICommandBuilder) {
        commandBuilder.append("Hud/Horizons/HitBlockHud.ui")
        commandBuilder.set("#NotReinforced.Text", hudTranslation("notreinforced"))
        write(commandBuilder)
    }

    private fun write(commands: UICommandBuilder) {
        val reinforcement = block.reinforcement
        commands.set("#Reinforced.Visible", reinforcement != null)
        commands.set("#NotReinforced.Visible", reinforcement == null)
        if (reinforcement == null) return

        // Rounded up, so a block that still stands never shows 0
        val left = ceil(reinforcement.strength.coerceAtLeast(0f)).toInt()
        val max = ceil(reinforcement.maxStrength).toInt()
        commands.set("#Icon.ItemId", reinforcement.material)
        commands.set("#Material.Text", itemName(reinforcement.material))
        commands.set("#Strength.Text", "$left / $max")
        commands.set("#Bar.Value", fraction(reinforcement))
        if (reinforcement.group == null) {
            commands.set("#Group.Text", hudTranslation("group.unknown"))
        } else {
            commands.set("#Group.Text", shortenPath(reinforcement.group))
        }
        commands.set("#Group.Style.TextColor", if (reinforcement.group == null) RED else GROUP_COLOR)
    }

    private fun fraction(reinforcement: HitBlock.Reinforcement): Float {
        if (reinforcement.maxStrength <= 0f) return 0f
        return (reinforcement.strength / reinforcement.maxStrength).coerceIn(0f, 1f)
    }

    companion object {
        const val KEY = "Horizons:HitBlock"
    }
}
