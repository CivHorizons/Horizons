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
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import net.civhorizons.horizons.menu.ui.bindAction
import net.civhorizons.horizons.menu.ui.bindValueChanged
import net.civhorizons.horizons.groups.GroupActionResult
import net.civhorizons.horizons.groups.groupsTranslation
import net.civhorizons.horizons.groups.resource.GroupComponent
import net.civhorizons.horizons.groups.resource.GroupComponent.GroupRole.Permission
import net.civhorizons.horizons.groups.toMessage
import java.util.UUID

/**
 * One group: members and their roles, pending invites, and management actions.
 * Each control is only shown to members whose role allows it; the API re-checks on every action.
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
        val group = groupsApi.getMemberGroup(playerRef, selectedGroup)
        if (group == null) {
            commands.set("#Body.Visible", false)
            commands.set("#ManageButtons.Visible", false)
            status = GroupActionResult.Error.NOT_FOUND.toMessage()
            return
        }

        val me = playerRef.uuid
        val canInvite = group.hasPermission(me, Permission.INVITE_MEMBERS)
        val canDelete = group.hasPermission(me, Permission.DELETE_GROUP)
        val canManageRoles = group.hasPermission(me, Permission.MANAGE_ROLES)
        commands.set("#MainTitle.Text", group.name)
        commands.set("#MembersHeader.Text", groupsTranslation("ui.detail.members"))
        commands.set("#InvitesHeader.Text", groupsTranslation("ui.detail.invites"))

        buildMembers(group, commands, events)
        buildInvites(group, canInvite, commands, events)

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

    private fun buildMembers(group: GroupComponent, commands: UICommandBuilder, events: UIEventBuilder) {
        val me = playerRef.uuid
        val canRemove = group.hasPermission(me, Permission.REMOVE_MEMBERS)
        val canAssign = group.hasPermission(me, Permission.ASSIGN_ROLES)
        // Only roles below the viewer can be handed out
        val roleEntries = group.roles.filter { group.outranksRole(me, it.uuid) }.map {
            DropdownEntryInfo(LocalizableString.fromString(it.name), it.uuid.toString())
        }
        val members = group.membership.keys.sortedBy { group.memberName(it).lowercase() }

        members.forEachIndexed { i, member ->
            val row = "#MemberList[$i]"
            val role = group.roleOf(member)
            val outranked = group.outranksMember(me, member)
            val assignable = canAssign && outranked
            val removable = canRemove && outranked

            commands.append("#MemberList", "Pages/Groups/MemberRow.ui")
            commands.set("$row #Name.Text", group.memberName(member))
            commands.set("$row #Offline.Text", groupsTranslation("ui.common.offline"))
            commands.set("$row #Offline.Visible", Universe.get().getPlayer(member) == null)
            commands.set("$row #Role.Text", role?.name.orEmpty())
            commands.set("$row #Role.Visible", !assignable)
            commands.set("$row #RoleDropdown.Visible", assignable)
            commands.set("$row #RemoveButton.Visible", removable)

            if (assignable) {
                commands.set("$row #RoleDropdown.Entries", roleEntries)
                role?.let { commands.set("$row #RoleDropdown.Value", it.uuid.toString()) }
                events.bindValueChanged("$row #RoleDropdown", SET_ROLE, member.toString(), "$row #RoleDropdown.Value")
            }
            if (removable) {
                commands.set("$row #RemoveButton.Text", groupsTranslation("ui.detail.remove"))
                events.bindAction("$row #RemoveButton", REMOVE, member.toString())
            }
        }
    }

    private fun buildInvites(
        group: GroupComponent,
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

    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        val group = groupsApi.getMemberGroup(playerRef, selectedGroup)
        if (group == null) {
            navigate(ref, store, GroupsHomePage(playerRef, GroupActionResult.Error.NOT_FOUND.toMessage()))
            return
        }

        when (data.action) {
            INVITE -> navigate(ref, store, GroupInvitePage(playerRef, selectedGroup))
            ROLES -> navigate(ref, store, GroupRolesPage(playerRef, selectedGroup))
            DELETE -> confirmDelete(ref, store, group)
            REMOVE -> data.targetUuid()?.let { confirmRemove(ref, store, group, it) }
            SET_ROLE -> data.targetUuid()?.let { setRole(group, it, data.value) }
            REVOKE -> data.targetUuid()?.let { revokeInvite(group, it) }
        }
    }

    private fun setRole(group: GroupComponent, target: UUID, roleValue: String?) {
        val roleUuid = roleValue?.let { runCatching { UUID.fromString(it) }.getOrNull() }
        if (roleUuid == null) {
            refresh(GroupActionResult.Error.ROLE_NOT_FOUND.toMessage())
            return
        }

        val result = groupsApi.setMemberRole(playerRef, selectedGroup, target, roleUuid)
        // Refresh either way so a rejected change snaps the dropdown back
        refresh(result.toMessage {
            groupsTranslation("ui.detail.rolechanged")
                .param("player", group.memberName(target))
                .param("role", group.roleOf(target)?.name.orEmpty())
        })
    }

    private fun revokeInvite(group: GroupComponent, target: UUID) {
        val name = group.invites[target]?.username.orEmpty()
        val result = groupsApi.revokeInvite(playerRef, selectedGroup, target)
        refresh(result.toMessage { groupsTranslation("ui.detail.revoked").param("player", name) })
    }

    private fun confirmDelete(ref: Ref<EntityStore>, store: Store<EntityStore>, group: GroupComponent) {
        navigate(ref, store, ConfirmPage(
            playerRef,
            title = groupsTranslation("ui.detail.deleteconfirm.title"),
            message = groupsTranslation("ui.detail.deleteconfirm.message").param("name", group.name),
            onConfirm = { r, s ->
                when (val result = groupsApi.deleteGroup(playerRef, selectedGroup)) {
                    GroupActionResult.Success -> {
                        val deleted = groupsTranslation("ui.detail.deleted").param("name", group.name)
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

    private fun confirmRemove(ref: Ref<EntityStore>, store: Store<EntityStore>, group: GroupComponent, target: UUID) {
        val name = group.memberName(target)
        navigate(ref, store, ConfirmPage(
            playerRef,
            title = groupsTranslation("ui.detail.removeconfirm.title"),
            message = groupsTranslation("ui.detail.removeconfirm.message")
                .param("player", name)
                .param("name", group.name),
            onConfirm = { r, s ->
                val result = groupsApi.removeMember(playerRef, selectedGroup, target)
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
        const val REVOKE = "Revoke"
        const val ROLES = "Roles"
    }
}
