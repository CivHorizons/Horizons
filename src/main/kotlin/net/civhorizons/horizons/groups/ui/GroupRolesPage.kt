package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import net.civhorizons.horizons.groups.GroupActionResult
import net.civhorizons.horizons.groups.groupsTranslation
import net.civhorizons.horizons.groups.resource.GroupComponent
import net.civhorizons.horizons.groups.resource.GroupComponent.GroupRole.Kind
import net.civhorizons.horizons.groups.resource.GroupComponent.GroupRole.Permission
import net.civhorizons.horizons.groups.toMessage
import java.util.UUID

/**
 * A group's roles in rank order, highest first. Custom roles can be created, reordered, and deleted,
 * and any role below the viewer's own can be opened for editing.
 * Controls are only shown for roles below the viewer's own; the API re-checks on every action.
 */
class GroupRolesPage(
    playerRef: PlayerRef,
    override val selectedGroup: UUID,
    status: Message? = null,
) : BaseGroupsPage(playerRef, status) {

    override fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendMain(commands, "Pages/Groups/GroupRolesPage.ui")
        commands.set("#MainTitle.Text", groupsTranslation("ui.roles.title"))
        commands.set("#BackButton.Text", groupsTranslation("ui.common.back"))
        events.bindAction("#BackButton", BACK)

        val group = groupsApi.getMemberGroup(playerRef, selectedGroup)
        if (group == null) {
            commands.set("#RoleList.Visible", false)
            commands.set("#CreateSection.Visible", false)
            status = GroupActionResult.Error.NOT_FOUND.toMessage()
            return
        }

        val canManage = group.hasPermission(playerRef.uuid, Permission.MANAGE_ROLES)
        commands.set("#CreateSection.Visible", canManage)
        if (canManage) {
            commands.set("#NameInput.PlaceholderText", groupsTranslation("ui.roles.name"))
            commands.set("#CreateButton.Text", groupsTranslation("ui.roles.create"))
            events.bindAction("#CreateButton", CREATE, capture = "#NameInput.Value")
        }

        buildRoles(group, commands, events)
    }

    private fun buildRoles(group: GroupComponent, commands: UICommandBuilder, events: UIEventBuilder) {
        val me = playerRef.uuid

        group.roles.forEachIndexed { i, role ->
            val row = "#RoleList[$i]"
            val id = role.uuid.toString()
            val editable = group.canManageRole(me, role.uuid)

            fun button(name: String, textKey: String, action: String, visible: Boolean) {
                commands.set("$row #$name.Visible", visible)
                if (!visible) return
                commands.set("$row #$name.Text", groupsTranslation(textKey))
                events.bindAction("$row #$name", action, id)
            }

            commands.append("#RoleList", "Pages/Groups/RoleRow.ui")
            commands.set("$row #Name.Text", role.name)
            val count = group.membersWithRole(role.uuid)
            commands.set("$row #Detail.Text", groupsTranslation("ui.roles.members").param("count", count))
            button("UpButton", "ui.roles.up", MOVE_UP, group.canMoveRole(me, role.uuid, up = true))
            button("DownButton", "ui.roles.down", MOVE_DOWN, group.canMoveRole(me, role.uuid, up = false))
            button("EditButton", "ui.roles.edit", EDIT, editable)
            button("DeleteButton", "ui.roles.delete", DELETE, editable && role.kind == Kind.CUSTOM)
        }
    }

    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        val group = groupsApi.getMemberGroup(playerRef, selectedGroup)
        if (group == null) {
            navigate(ref, store, GroupsHomePage(playerRef, GroupActionResult.Error.NOT_FOUND.toMessage()))
            return
        }

        when (data.action) {
            BACK -> navigate(ref, store, GroupDetailPage(playerRef, selectedGroup))
            CREATE -> createRole(data.value.orEmpty())
            MOVE_UP -> data.targetUuid()?.let { moveRole(it, up = true) }
            MOVE_DOWN -> data.targetUuid()?.let { moveRole(it, up = false) }
            EDIT -> data.targetUuid()?.let { navigate(ref, store, GroupRoleEditPage(playerRef, selectedGroup, it)) }
            DELETE -> data.targetUuid()?.let { confirmDelete(ref, store, group, it) }
        }
    }

    private fun createRole(name: String) {
        val result = groupsApi.createRole(playerRef, selectedGroup, name)
        refresh(result.toMessage { groupsTranslation("ui.roles.created").param("role", name.trim()) })
    }

    private fun moveRole(role: UUID, up: Boolean) {
        val result = groupsApi.moveRole(playerRef, selectedGroup, role, up)
        // The new order speaks for itself, so only errors get a status line
        refresh((result as? GroupActionResult.Error)?.toMessage())
    }

    private fun confirmDelete(ref: Ref<EntityStore>, store: Store<EntityStore>, group: GroupComponent, role: UUID) {
        val target = group.findRole(role)
        if (target == null) {
            refresh(GroupActionResult.Error.ROLE_NOT_FOUND.toMessage())
            return
        }

        val fallback = group.memberRole()?.name.orEmpty()
        navigate(ref, store, ConfirmPage(
            playerRef,
            title = groupsTranslation("ui.roles.deleteconfirm.title"),
            message = groupsTranslation("ui.roles.deleteconfirm.message")
                .param("role", target.name)
                .param("count", group.membersWithRole(role))
                .param("member", fallback),
            onConfirm = { r, s ->
                val result = groupsApi.deleteRole(playerRef, selectedGroup, role)
                val status = result.toMessage { groupsTranslation("ui.roles.deleted").param("role", target.name) }
                navigate(r, s, GroupRolesPage(playerRef, selectedGroup, status))
            },
            selectedGroup = selectedGroup,
            onCancel = { r, s -> navigate(r, s, GroupRolesPage(playerRef, selectedGroup)) },
        ))
    }

    private companion object {
        const val BACK = "Back"
        const val CREATE = "Create"
        const val MOVE_UP = "MoveUp"
        const val MOVE_DOWN = "MoveDown"
        const val EDIT = "Edit"
        const val DELETE = "Delete"
    }
}
