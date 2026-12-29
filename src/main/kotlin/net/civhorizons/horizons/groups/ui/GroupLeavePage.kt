package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import java.util.UUID

/**
 * Asks the player to confirm leaving a group, listing the subgroups they would leave with it.
 */
class GroupLeavePage(
    playerRef: PlayerRef,
    override val selectedGroup: UUID,
) : BaseGroupsPage(playerRef) {

    override fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendMain(commands, "Pages/Groups/ConfirmPage.ui")
        commands.set("#MainTitle.Text", groupsTranslation("ui.leave.title"))
        commands.set("#CancelButton.Text", groupsTranslation("ui.common.cancel"))
        events.bindAction("#CancelButton", CANCEL)

        val group = groupsService.getMemberGroup(playerRef, selectedGroup)
        commands.set("#ConfirmButton.Visible", group != null)
        if (group == null) {
            status = GroupActionResult.Error.NOT_FOUND.toMessage()
            return
        }

        val subgroups = groupsService.getSubgroupMemberships(playerRef.uuid, group)
        val message = if (subgroups.isEmpty()) {
            groupsTranslation("ui.leave.message")
        } else {
            groupsTranslation("ui.leave.subgroups").param("subgroups", subgroups.joinToString { it.path })
        }
        commands.set("#Message.Text", message.param("name", group.path))
        commands.set("#ConfirmButton.Text", groupsTranslation("ui.confirm.confirm"))
        events.bindAction("#ConfirmButton", CONFIRM)
    }

    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        when (data.action) {
            CONFIRM -> leave(ref, store)
            CANCEL -> navigate(ref, store, GroupDetailPage(playerRef, selectedGroup))
        }
    }

    private fun leave(ref: Ref<EntityStore>, store: Store<EntityStore>) {
        val name = groupsService.getGroup(selectedGroup)?.path.orEmpty()
        when (val result = groupsService.leaveGroup(playerRef, selectedGroup)) {
            GroupActionResult.Success -> {
                val left = groupsTranslation("ui.leave.left").param("name", name)
                navigate(ref, store, GroupsHomePage(playerRef, left))
            }
            is GroupActionResult.Error ->
                navigate(ref, store, GroupDetailPage(playerRef, selectedGroup, result.toMessage()))
        }
    }

    private companion object {
        const val CONFIRM = "Confirm"
        const val CANCEL = "Cancel"
    }
}
