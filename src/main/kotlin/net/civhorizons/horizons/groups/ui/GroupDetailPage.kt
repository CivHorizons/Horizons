package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ui.DropdownEntryInfo
import com.hypixel.hytale.server.core.ui.LocalizableString
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.Universe
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.groups.model.GroupPermission
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import net.civhorizons.horizons.menu.ui.bindValueChanged
import java.util.UUID

/**
 * One group: everyone who belongs to it and their roles, pending invites, and management actions. Its subgroups are
 * listed in the sidebar.
 * Each control is only shown to members whose role allows it; the service re-checks on every action.
 */
class GroupDetailPage(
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
        appendMain(commands, "Pages/Groups/GroupDetailPage.ui")
        val group = groupsService.getMemberGroup(playerRef, selectedGroup)
        if (group == null) {
            commands.set("#Body.Visible", false)
            commands.set("#ManageButtons.Visible", false)
            status = GroupActionResult.Error.NOT_FOUND.toMessage()
            return
        }

        val me = playerRef.uuid
        val canInvite = group.hasPermission(me, GroupPermission.INVITE_MEMBERS)
        val canDelete = group.canDelete(me) == GroupActionResult.Success
        // Roles belong to the whole tree, so they're managed on the top-level group
        val canManageRoles = group.topLevel.hasPermission(me, GroupPermission.MANAGE_ROLES)
        val canCreateSubgroup =
            group.hasPermission(me, GroupPermission.MANAGE_SUBGROUPS) && groupsService.canHaveSubgroups(group)
        commands.set("#MainTitle.Text", group.path)
        commands.set("#MembersHeader.Text", groupsTranslation("ui.detail.members"))
        commands.set("#InvitesHeader.Text", groupsTranslation("ui.detail.invites"))

        buildMembers(group, commands, events)
        buildInvites(group, canInvite, commands, events)
        MapOptOutRow.build(playerRef, groupsService, group, commands, events)
        LeaveControls.build(playerRef, group, commands, events)

        commands.set("#NewSubgroupButton.Visible", canCreateSubgroup)
        if (canCreateSubgroup) {
            commands.set("#NewSubgroupButton.Text", groupsTranslation("ui.detail.newsubgroup"))
            events.bindAction("#NewSubgroupButton", NEW_SUBGROUP)
        }

        val canMove = groupsService.moveDestinations(me, group).isNotEmpty()
        commands.set("#MoveButton.Visible", canMove)
        if (canMove) {
            commands.set("#MoveButton.Text", groupsTranslation("ui.detail.move"))
            events.bindAction("#MoveButton", MOVE)
        }

        commands.set("#InviteButton.Visible", canInvite)
        commands.set("#DeleteButton.Visible", canDelete)
        commands.set("#RolesButton.Visible", canManageRoles)
        if (canManageRoles) {
            commands.set("#RolesButton.Text", groupsTranslation("ui.detail.roles"))
            events.bindAction("#RolesButton", ROLES)
        }
        if (canInvite) {
            commands.set("#InviteButton.Text", groupsTranslation("ui.detail.invite"))
            events.bindAction("#InviteButton", INVITE)
        }
        if (canDelete) {
            commands.set("#DeleteButton.Text", groupsTranslation("ui.detail.delete"))
            events.bindAction("#DeleteButton", DELETE)
        }
    }

    private fun buildMembers(group: Group, commands: UICommandBuilder, events: UIEventBuilder) {
        val members = group.members.sortedBy { group.memberName(it).lowercase() }
        members.forEachIndexed { i, member ->
            commands.append("#MemberList", "Pages/Groups/MemberRow.ui")
            buildMemberRow(group, "#MemberList[$i]", member, commands, events)
        }
    }

    private fun buildMemberRow(
        group: Group,
        row: String,
        member: UUID,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val me = playerRef.uuid
        val inherited = group.roleSourceOf(member).let { it != null && it !== group }
        val inheritedRole = group.inheritedRoleOf(member)
        val overridden = !inherited && inheritedRole != null
        // A member from a parent can be raised here, or set back to what they inherit
        val assignableRoles = group.assignableRoles(me, member)

        commands.set("$row #Name.Text", group.memberName(member))
        commands.set("$row #Offline.Text", groupsTranslation("ui.common.offline"))
        commands.set("$row #Offline.Visible", Universe.get().getPlayer(member) == null)
        // Whether the role comes from a parent, or a membership here overrides one that does. The column stays in
        // place when empty, so every row lines up.
        val origin = when {
            inherited -> "ui.detail.inherited"
            overridden -> "ui.detail.overridden"
            else -> null
        }
        origin?.let { commands.set("$row #RoleOrigin.Text", groupsTranslation(it)) }
        buildRoleDropdown(row, member, group.roleOf(member), assignableRoles, commands, events)

        // An overriding membership is reset to what the member inherits instead of removed, as they'd stay anyway
        val resettable = overridden && assignableRoles.any { it.uuid == inheritedRole?.uuid }
        // Only a membership on this group can be removed here: one from a parent is managed there
        val removable = !overridden && group.hasPermission(me, GroupPermission.REMOVE_MEMBERS) &&
            group.isDirectMember(member) && group.outranksMember(me, member)
        rowButton(row, "#RemoveButton", "ui.detail.remove", REMOVE, member, removable, commands, events)
        rowButton(row, "#ResetButton", "ui.detail.reset", RESET, member, resettable, commands, events)
    }

    /**
     * Every role shows in a dropdown: one the viewer can't change shows in the locked one, offering only itself.
     */
    private fun buildRoleDropdown(
        row: String,
        member: UUID,
        role: Group.GroupRole?,
        assignableRoles: List<Group.GroupRole>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val assignable = assignableRoles.isNotEmpty()
        val dropdown = if (assignable) "$row #RoleDropdown" else "$row #RoleLocked"
        val entries = assignableRoles.ifEmpty { listOfNotNull(role) }.map {
            DropdownEntryInfo(LocalizableString.fromString(it.name), it.uuid.toString())
        }
        commands.set("$row #RoleDropdown.Visible", assignable)
        commands.set("$row #RoleLocked.Visible", !assignable)
        commands.set("$dropdown.Entries", entries)
        role?.let { commands.set("$dropdown.Value", it.uuid.toString()) }
        if (assignable) {
            events.bindValueChanged(dropdown, SET_ROLE, member.toString(), "$dropdown.Value")
        }
    }

    @Suppress("LongParameterList")
    private fun rowButton(
        row: String,
        button: String,
        textKey: String,
        action: String,
        member: UUID,
        shown: Boolean,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        commands.set("$row $button.Visible", shown)
        if (!shown) return
        commands.set("$row $button.Text", groupsTranslation(textKey))
        events.bindAction("$row $button", action, member.toString())
    }

    private fun buildInvites(
        group: Group,
        canInvite: Boolean,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val invites = group.invites.entries.sortedBy { it.value.username.lowercase() }
        commands.set("#InvitesSection.Visible", canInvite && invites.isNotEmpty())
        if (!canInvite) return

        invites.forEachIndexed { i, (invitee, invite) ->
            val row = "#InviteList[$i]"
            commands.append("#InviteList", "Pages/Groups/PendingInviteRow.ui")
            commands.set("$row #Name.Text", invite.username)
            commands.set("$row #RevokeButton.Text", groupsTranslation("ui.detail.revoke"))
            events.bindAction("$row #RevokeButton", REVOKE, invitee.toString())
        }
    }

    // One branch per control on the page
    @Suppress("CyclomaticComplexMethod")
    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        val group = groupsService.getMemberGroup(playerRef, selectedGroup)
        if (group == null) {
            navigate(ref, store, GroupsHomePage(playerRef, GroupActionResult.Error.NOT_FOUND.toMessage()))
            return
        }

        when (data.action) {
            INVITE -> navigate(ref, store, GroupInvitePage(playerRef, selectedGroup))
            ROLES -> navigate(ref, store, GroupRolesPage(playerRef, group.topLevel.uuid))
            NEW_SUBGROUP -> navigate(ref, store, GroupCreatePage(playerRef, parent = selectedGroup))
            MOVE -> navigate(ref, store, GroupMovePage(playerRef, selectedGroup))
            DELETE -> confirmDelete(ref, store, group)
            LeaveControls.LEAVE -> when (val check = group.canLeave(playerRef.uuid)) {
                GroupActionResult.Success -> navigate(ref, store, GroupLeavePage(playerRef, selectedGroup))
                is GroupActionResult.Error -> refresh(check.toMessage())
            }
            REMOVE -> data.targetUuid()?.let { confirmRemove(ref, store, group, it) }
            SET_ROLE -> data.targetUuid()?.let { setRole(group, it, data.value) }
            RESET -> data.targetUuid()?.let { setRole(group, it, group.inheritedRoleOf(it)?.uuid?.toString()) }
            REVOKE -> data.targetUuid()?.let { revokeInvite(group, it) }
            MapOptOutRow.TOGGLE -> refresh(MapOptOutRow.toggle(playerRef, groupsService, group))
        }
    }

    private fun setRole(group: Group, target: UUID, roleValue: String?) {
        val roleUuid = roleValue?.let { runCatching { UUID.fromString(it) }.getOrNull() }
        if (roleUuid == null) {
            refresh(GroupActionResult.Error.ROLE_NOT_FOUND.toMessage())
            return
        }

        val result = groupsService.setMemberRole(playerRef, selectedGroup, target, roleUuid)
        // Refresh either way so a rejected change snaps the dropdown back
        refresh(result.toMessage {
            groupsTranslation("ui.detail.rolechanged")
                .param("player", group.memberName(target))
                .param("role", group.roleOf(target)?.name.orEmpty())
        })
    }

    private fun revokeInvite(group: Group, target: UUID) {
        val name = group.invites[target]?.username.orEmpty()
        val result = groupsService.revokeInvite(playerRef, selectedGroup, target)
        refresh(result.toMessage { groupsTranslation("ui.detail.revoked").param("player", name) })
    }

    private fun confirmDelete(ref: Ref<EntityStore>, store: Store<EntityStore>, group: Group) {
        navigate(ref, store, ConfirmPage(
            playerRef,
            title = groupsTranslation("ui.detail.deleteconfirm.title"),
            message = groupsTranslation("ui.detail.deleteconfirm.message").param("name", group.path),
            onConfirm = { r, s ->
                when (val result = groupsService.deleteGroup(playerRef, selectedGroup)) {
                    GroupActionResult.Success -> {
                        val deleted = groupsTranslation("ui.detail.deleted").param("name", group.path)
                        navigate(r, s, GroupsHomePage(playerRef, deleted))
                    }
                    is GroupActionResult.Error ->
                        navigate(r, s, GroupDetailPage(playerRef, selectedGroup, result.toMessage()))
                }
            },
            selectedGroup = selectedGroup,
            onCancel = { r, s -> navigate(r, s, GroupDetailPage(playerRef, selectedGroup)) },
        ))
    }

    private fun confirmRemove(ref: Ref<EntityStore>, store: Store<EntityStore>, group: Group, target: UUID) {
        val name = group.memberName(target)
        navigate(ref, store, ConfirmPage(
            playerRef,
            title = groupsTranslation("ui.detail.removeconfirm.title"),
            message = groupsTranslation("ui.detail.removeconfirm.message")
                .param("player", name)
                .param("name", group.path),
            onConfirm = { r, s ->
                val result = groupsService.removeMember(playerRef, selectedGroup, target)
                val status = result.toMessage { groupsTranslation("ui.detail.removed").param("player", name) }
                navigate(r, s, GroupDetailPage(playerRef, selectedGroup, status))
            },
            selectedGroup = selectedGroup,
            onCancel = { r, s -> navigate(r, s, GroupDetailPage(playerRef, selectedGroup)) },
        ))
    }

    private companion object {
        const val INVITE = "Invite"
        const val DELETE = "Delete"
        const val REMOVE = "Remove"
        const val SET_ROLE = "SetRole"
        const val RESET = "Reset"
        const val REVOKE = "Revoke"
        const val ROLES = "Roles"
        const val MOVE = "Move"
        const val NEW_SUBGROUP = "NewSubgroup"
    }
}
