package net.civhorizons.horizons.hud.ui

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.hud.model.Corner
import net.civhorizons.horizons.tasks.ui.progressText

/**
 * A player's [Corner], as cards in the top right of their screen.
 *
 * @param world the name of the world it was shown in
 */
class CornerHud(playerRef: PlayerRef, val world: String, corner: Corner) : CustomUIHud(playerRef, KEY) {

    var corner = corner
        private set

    /**
     * Show [new], if it's any different from what is on screen.
     */
    fun change(new: Corner) {
        if (new == corner) return
        corner = new
        update(false, UICommandBuilder().also(::write))
    }

    override fun build(commandBuilder: UICommandBuilder) {
        commandBuilder.append("Hud/Horizons/CornerHud.ui")
        commandBuilder.set("#WelcomeTitle.Text", hudTranslation("welcome"))
        commandBuilder.set("#BeforeKey.Text", hudTranslation("welcome.beforekey"))
        commandBuilder.set("#AfterKey.Text", hudTranslation("welcome.afterkey"))
        write(commandBuilder)
    }

    private fun write(commands: UICommandBuilder) {
        val pinned = corner.pinned
        commands.set("#Welcome.Visible", corner.isWelcome)
        commands.set("#Gap.Visible", corner.isWelcome && pinned != null)
        commands.set("#Pinned.Visible", pinned != null)
        if (pinned == null) return
        commands.set("#ListName.Text", pinned.list.name)
        commands.set("#Progress.Text", progressText(pinned.done, pinned.list))
        commands.set("#TaskName.Text", pinned.task.name)
        commands.set("#TaskDescription.Text", pinned.task.description)
    }

    companion object {
        const val KEY = "Horizons:Corner"
    }
}
