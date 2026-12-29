package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.groups.GroupsService
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.menu.ui.bindValueChanged

/**
 * The checkbox on a group's page for the viewer to be hidden from that group on the map. Fixed if they chose it on a
 * parent, which covers this group.
 */
internal object MapOptOutRow {
    const val TOGGLE = "HideOnMap"

    private const val ROW = "#MapOptOut[0]"

    fun build(
        viewer: PlayerRef,
        service: GroupsService,
        group: Group,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val source = service.mapOptOutSource(viewer.uuid, group)
        val fromParent = source != null && source !== group
        val description = if (fromParent) {
            groupsTranslation("ui.detail.hideonmap.parent").param("name", source.path)
        } else {
            groupsTranslation("ui.detail.hideonmap.description")
        }

        commands.append("#MapOptOut", "Pages/Groups/PermissionRow.ui")
        commands.set("$ROW #Name.Text", groupsTranslation("ui.detail.hideonmap"))
        commands.set("$ROW #Description.Text", description)
        commands.set("$ROW #CheckBox.Value", source != null)
        commands.set("$ROW #CheckBox.Disabled", fromParent)
        if (!fromParent) events.bindValueChanged("$ROW #CheckBox", TOGGLE)
    }

    /**
     * Hide [viewer] from [group], or show them again.
     *
     * @return what to tell them
     */
    fun toggle(viewer: PlayerRef, service: GroupsService, group: Group): Message {
        // Flip the stored value rather than trusting the client's checkbox state
        val hide = service.mapOptOutSource(viewer.uuid, group) == null
        val result = service.changeSettings(viewer.uuid, group.uuid) { it.copy(hiddenOnMap = hide) }
        // They stay hidden if they're also hidden from a parent
        val hidden = service.mapOptOutSource(viewer.uuid, group) != null
        val key = if (hidden) "ui.detail.hideonmap.hidden" else "ui.detail.hideonmap.shown"
        return result.toMessage { groupsTranslation(key).param("name", group.path) }
    }
}
