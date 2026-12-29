package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupRole
import net.civhorizons.horizons.groups.model.Group.GroupRole.Kind
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.groups.model.PermissionSection
import net.civhorizons.horizons.groups.model.RolePermission
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import net.civhorizons.horizons.menu.ui.bindValueChanged
import java.util.UUID

/**
 * Rename one role and toggle its permissions, listed in a collapsible section per module. Owner permissions are shown
 * but fixed.
 */
class GroupRoleEditPage(
    playerRef: PlayerRef,
    override val selectedGroup: UUID,
    val roleUuid: UUID,
    status: Message? = null,
) : BaseGroupsPage(playerRef, status) {

    private val sections: Collection<PermissionSection> get() = groupsService.permissions.sections

    /**
     * The ids of the sections the player has expanded. They all start collapsed.
     */
    private val expanded = mutableSetOf<String>()

    override fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendMain(commands, "Pages/Groups/GroupRoleEditPage.ui")
        commands.set("#BackButton.Text", groupsTranslation("ui.common.back"))
        events.bindAction("#BackButton", BACK)

        val group = groupsService.getMemberGroup(playerRef, selectedGroup)
        val role = group?.findRole(roleUuid)
        if (group == null || role == null) {
            commands.set("#Body.Visible", false)
            val error = if (group == null) GroupActionResult.Error.NOT_FOUND else GroupActionResult.Error.ROLE_NOT_FOUND
            status = error.toMessage()
            return
        }

        val canEdit = group.canManageRole(playerRef.uuid, roleUuid)
        commands.set("#MainTitle.Text", role.name)
        commands.set("#PermissionsHeader.Text", groupsTranslation("ui.roleedit.permissions"))
        commands.set("#OwnerNote.Text", groupsTranslation("ui.roleedit.ownernote"))
        commands.set("#OwnerNote.Visible", role.kind == Kind.OWNER)

        commands.set("#RenameSection.Visible", canEdit)
        if (canEdit) {
            commands.set("#NameInput.Value", role.name)
            commands.set("#NameInput.PlaceholderText", groupsTranslation("ui.roleedit.name"))
            commands.set("#RenameButton.Text", groupsTranslation("ui.roleedit.rename"))
            events.bindAction("#RenameButton", RENAME, capture = "#NameInput.Value")
        }

        buildPermissions(group, role, canEdit, commands, events)
    }

    private fun buildPermissions(
        group: Group,
        role: GroupRole,
        canEdit: Boolean,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        sections.forEachIndexed { i, section ->
            commands.append("#PermissionList", "Pages/Groups/PermissionSection.ui")
            val selector = "#PermissionList[$i]"
            commands.set("$selector #SectionTitle.Text", section.title)
            commands.set(
                "$selector #SectionCount.Text",
                groupsTranslation("ui.roleedit.granted")
                    .param("count", section.permissions.count(role::grants))
                    .param("total", section.permissions.size)
            )
            events.bindAction("$selector #SectionHeader", TOGGLE_SECTION, section.id)
            // Collapsed rows are built too, so opening the section only has to show them
            showRows(selector, section.id in expanded, commands)

            section.permissions.forEachIndexed { j, permission ->
                val row = "$selector #Rows[$j]"
                // Nobody can hand out a permission they don't hold themselves
                val editable =
                    canEdit && role.kind != Kind.OWNER && group.hasPermission(playerRef.uuid, permission)

                commands.append("$selector #Rows", "Pages/Groups/PermissionRow.ui")
                commands.set("$row #Name.Text", section.nameOf(permission))
                commands.set("$row #Description.Text", section.descriptionOf(permission))
                commands.set("$row #CheckBox.Value", role.grants(permission))
                commands.set("$row #CheckBox.Disabled", !editable)
                // Bound even when disabled: if the client toggles anyway, the service rejects it and the refresh snaps
                // it back
                events.bindValueChanged("$row #CheckBox", TOGGLE, permission.name)
            }
        }
    }

    private fun showRows(section: String, shown: Boolean, commands: UICommandBuilder) {
        commands.set("$section #Rows.Visible", shown)
        commands.set("$section #ArrowOpen.Visible", shown)
        commands.set("$section #ArrowClosed.Visible", !shown)
    }

    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        val group = groupsService.getMemberGroup(playerRef, selectedGroup)
        if (group == null) {
            navigate(ref, store, GroupsHomePage(playerRef, GroupActionResult.Error.NOT_FOUND.toMessage()))
            return
        }
        val role = group.findRole(roleUuid)
        if (role == null) {
            val error = GroupActionResult.Error.ROLE_NOT_FOUND.toMessage()
            navigate(ref, store, GroupRolesPage(playerRef, selectedGroup, error))
            return
        }

        when (data.action) {
            BACK -> navigate(ref, store, GroupRolesPage(playerRef, selectedGroup))
            RENAME -> rename(data.value.orEmpty())
            TOGGLE -> data.target?.let(groupsService.permissions::find)?.let { toggle(role, it) }
            TOGGLE_SECTION -> toggleSection(data.target)
        }
    }

    private fun rename(name: String) {
        val result = groupsService.renameRole(playerRef, selectedGroup, roleUuid, name)
        refresh(result.toMessage { groupsTranslation("ui.roleedit.renamed").param("role", name.trim()) })
    }

    private fun toggle(role: GroupRole, permission: RolePermission) {
        // Flip the stored value rather than trusting the client's checkbox state
        val granted = !role.grants(permission)
        val result = groupsService.setRolePermission(playerRef, selectedGroup, roleUuid, permission, granted)
        // Refresh either way so a rejected toggle snaps the checkbox back
        refresh((result as? GroupActionResult.Error)?.toMessage())
    }

    /**
     * Collapse or expand a section. Only that is updated, so the list stays scrolled where it was.
     */
    private fun toggleSection(id: String?) {
        val index = sections.indexOfFirst { it.id == id }
        if (id == null || index < 0) return
        val shown = expanded.add(id)
        if (!shown) expanded -= id

        val commands = UICommandBuilder()
        showRows("#PermissionList[$index]", shown, commands)
        sendUpdate(commands, false)
    }

    private companion object {
        const val BACK = "Back"
        const val RENAME = "Rename"
        const val TOGGLE = "Toggle"
        const val TOGGLE_SECTION = "ToggleSection"
    }
}
