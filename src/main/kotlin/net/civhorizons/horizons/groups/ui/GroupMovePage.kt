package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.groups.model.MovePreview
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import java.util.UUID

/**
 * Pick which group of the same tree to move a group below. Shows what the move would change before it's made, so it
 * doesn't ask to confirm.
 */
class GroupMovePage(
    playerRef: PlayerRef,
    override val selectedGroup: UUID,
    status: Message? = null,
) : BaseGroupsPage(playerRef, status) {

    // The groups in the list, by row
    private var listed: List<UUID> = emptyList()

    private var picked: UUID? = null

    override fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendMain(commands, "Pages/Groups/GroupMovePage.ui")
        commands.set("#CancelButton.Text", groupsTranslation("ui.common.cancel"))
        events.bindAction("#CancelButton", CANCEL)

        val group = groupsService.getMemberGroup(playerRef, selectedGroup)
        val destinations = group?.let { groupsService.moveDestinations(playerRef.uuid, it) }.orEmpty()
        commands.set("#Body.Visible", destinations.isNotEmpty())
        commands.set("#MoveButton.Visible", destinations.isNotEmpty())
        if (group == null || destinations.isEmpty()) {
            // The group or the player's role changed since the page before
            status = (if (group == null) GroupActionResult.Error.NOT_FOUND else GroupActionResult.Error.NO_PERMISSION)
                .toMessage()
            return
        }

        commands.set("#MainTitle.Text", groupsTranslation("ui.move.title").param("name", group.path))
        commands.set("#DestinationLabel.Text", groupsTranslation("ui.move.destination"))
        commands.set("#ChangesLabel.Text", groupsTranslation("ui.move.changes"))
        commands.set("#Note.Text", groupsTranslation("ui.move.note"))
        commands.set("#MoveButton.Text", groupsTranslation("ui.detail.move"))
        events.bindAction("#MoveButton", MOVE)

        buildDestinations(group, destinations, commands, events)
        if (picked !in destinations.map { it.uuid }) picked = null
        renderPick(group, commands)
    }

    private fun buildDestinations(
        group: Group,
        destinations: List<Group>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val rows = GroupsSidebar.treeOrder(destinations + listOfNotNull(group.parentGroup))
        listed = rows.map { it.uuid }
        rows.forEachIndexed { i, row ->
            val selector = "#DestinationList[$i]"
            val current = row === group.parentGroup
            commands.append("#DestinationList", "Pages/Groups/MoveDestinationRow.ui")
            commands.set("$selector #Indent1.Visible", row.depth >= 1)
            commands.set("$selector #Indent2.Visible", row.depth >= 2)
            commands.set("$selector #Name.Text", row.name)
            val members = groupsTranslation("ui.roles.members").param("count", row.members.size)
            commands.set("$selector #Detail.Text", members)
            if (current) {
                commands.set("$selector.Disabled", true)
                commands.set("$selector #Name.Style.TextColor", CURRENT_COLOR)
                commands.set("$selector #Here.Text", groupsTranslation("ui.move.here").param("name", group.name))
                commands.set("$selector #Here.Visible", true)
            } else {
                events.bindAction(selector, PICK, row.uuid.toString())
            }
        }
    }

    /**
     * Mark the picked group and show what moving below it would change.
     */
    private fun renderPick(group: Group, commands: UICommandBuilder) {
        listed.forEachIndexed { i, uuid -> commands.set("#DestinationList[$i] #Marker.Visible", uuid == picked) }

        val destination = picked?.let { groupsService.getMemberGroup(playerRef, it) }
        val preview = picked?.let { groupsService.previewMove(playerRef.uuid, group.uuid, it) }
        val allowed = destination != null && preview is MovePreview.Allowed
        commands.set("#Changes.Visible", allowed)
        commands.set("#Hint.Visible", !allowed)
        commands.set("#MoveButton.Disabled", !allowed)
        if (destination != null && preview is MovePreview.Allowed) {
            commands.set("#OldPath.Text", groupsTranslation("ui.move.becomes").param("name", group.path))
            commands.set("#NewPath.Text", destination.path + Group.PATH_SEPARATOR + group.name)
            commands.set("#Losing.Text", groupsTranslation("ui.move.losing").param("count", preview.losing))
            commands.set("#Gaining.Text", groupsTranslation("ui.move.gaining").param("count", preview.gaining))
        } else {
            val reason = (preview as? MovePreview.Failed)?.error?.toMessage()
            commands.set("#Hint.Text", reason ?: groupsTranslation("ui.move.pick"))
        }
    }

    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        when (data.action) {
            PICK -> pick(data.targetUuid())
            MOVE -> move(ref, store)
            CANCEL -> navigate(ref, store, GroupDetailPage(playerRef, selectedGroup))
        }
    }

    private fun pick(destination: UUID?) {
        picked = destination
        val group = groupsService.getMemberGroup(playerRef, selectedGroup) ?: return refresh()
        // Patch only what depends on the pick, so the list keeps its place
        val commands = UICommandBuilder()
        // Why an earlier move was refused no longer applies
        status = null
        commands.set("#Status.Visible", false)
        renderPick(group, commands)
        sendUpdate(commands, false)
    }

    private fun move(ref: Ref<EntityStore>, store: Store<EntityStore>) {
        val destination = picked ?: return refresh()
        when (val result = groupsService.moveGroup(playerRef, selectedGroup, destination)) {
            GroupActionResult.Success -> {
                val path = groupsService.getGroup(selectedGroup)?.path.orEmpty()
                val moved = groupsTranslation("ui.move.moved").param("name", path)
                navigate(ref, store, GroupDetailPage(playerRef, selectedGroup, moved))
            }
            is GroupActionResult.Error -> refresh(result.toMessage())
        }
    }

    private companion object {
        const val PICK = "Pick"
        const val MOVE = "Move"
        const val CANCEL = "Cancel"

        const val CURRENT_COLOR = "#8c9bab"
    }
}
