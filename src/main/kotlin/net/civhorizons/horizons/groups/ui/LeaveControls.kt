package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.menu.ui.bindAction

/**
 * The button on a group's page to leave it. A viewer who belongs through a parent gets a note naming the group to
 * leave instead.
 */
internal object LeaveControls {
    const val LEAVE = "Leave"

    fun build(viewer: PlayerRef, group: Group, commands: UICommandBuilder, events: UIEventBuilder) {
        val parent = group.groupToLeave(viewer.uuid)?.takeIf { it !== group }
        commands.set("#LeaveNote.Visible", parent != null)
        commands.set("#LeaveButton.Visible", parent == null)
        commands.set("#LeaveSpacer.Visible", parent == null)
        if (parent != null) {
            commands.set("#LeaveNoteText.Text", groupsTranslation("ui.detail.leavenote").param("name", parent.path))
        } else {
            commands.set("#LeaveButton.Text", groupsTranslation("ui.detail.leave"))
            events.bindAction("#LeaveButton", LEAVE)
        }
    }
}
