package net.civhorizons.horizons.hud.ui

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.hud.model.HudStatus
import net.civhorizons.horizons.hud.model.HudStatus.Reinforcing
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.ui.reinforcementTranslation

/**
 * A player's [HudStatus] on their screen. Parts with nothing to say are hidden.
 *
 * @param world the name of the world it was shown in
 */
class StatusHud(playerRef: PlayerRef, val world: String) : CustomUIHud(playerRef, KEY) {

    var status = HudStatus()
        private set

    /**
     * Show [new], if it's any different from what is on screen.
     */
    fun change(new: HudStatus) {
        if (new == status) return
        status = new
        update(false, UICommandBuilder().also(::write))
    }

    override fun build(commandBuilder: UICommandBuilder) {
        commandBuilder.append("Hud/Horizons/StatusHud.ui")
        commandBuilder.set("#BypassInMode #Text.Text", hudTranslation("bypass.off"))
        commandBuilder.set("#BypassAlone #Text.Text", hudTranslation("bypass.off"))
        commandBuilder.set("#ChatLabel.Text", hudTranslation("chat"))
        write(commandBuilder)
    }

    private fun write(commands: UICommandBuilder) {
        val reinforcing = status.reinforcing
        commands.set("#Reinforcement.Visible", reinforcing != null)
        reinforcing?.let { write(it, commands) }
        commands.set("#BypassInMode.Visible", status.isBypassOff)
        commands.set("#BypassAlone.Visible", status.isBypassOff && reinforcing == null)

        commands.set("#Chat.Visible", status.chatGroup != null)
        status.chatGroup?.let { commands.set("#ChatGroup.Text", shorten(it)) }
    }

    private fun write(reinforcing: Reinforcing, commands: UICommandBuilder) {
        val isInfo = reinforcing.mode == Mode.INFO
        val material = reinforcing.material
        val count = reinforcing.count

        commands.set("#Mode.Text", reinforcementTranslation("ui.mode.${reinforcing.mode.name.lowercase()}.name"))
        when {
            isInfo -> commands.set("#Group.Text", hudTranslation("info"))
            reinforcing.group == null -> commands.set("#Group.Text", hudTranslation("group.none"))
            else -> commands.set("#Group.Text", shorten(reinforcing.group))
        }
        commands.set("#Group.Style.TextColor", if (isInfo || reinforcing.group != null) GROUP_COLOR else OUT_COLOR)

        commands.set("#InfoIcon.Visible", isInfo)
        commands.set("#NoMaterialIcon.Visible", !isInfo && material == null)
        commands.set("#Icon.Visible", material != null)
        commands.set("#OutOverlay.Visible", material != null && count == 0)
        commands.set("#Count.Visible", material != null)
        if (material != null) {
            commands.set("#Icon.ItemId", material)
            commands.set("#Count.Text", count.toString())
            commands.set("#Count.Style.TextColor", countColor(count))
        }
    }

    // The end of a path tells subgroups apart, so that is the part to keep
    private fun shorten(path: String) =
        if (path.length <= MAX_PATH) path else "…" + path.takeLast(MAX_PATH - 1)

    private fun countColor(count: Int) = when {
        count == 0 -> OUT_COLOR
        count <= LOW_COUNT -> LOW_COLOR
        else -> COUNT_COLOR
    }

    companion object {
        const val KEY = "Horizons:Status"

        private const val MAX_PATH = 40
        private const val LOW_COUNT = 10
        private const val COUNT_COLOR = "#ffffff"
        private const val LOW_COLOR = "#ffcc66"
        private const val OUT_COLOR = "#ff6b6b"
        private const val GROUP_COLOR = "#8cc8ff"
    }
}
