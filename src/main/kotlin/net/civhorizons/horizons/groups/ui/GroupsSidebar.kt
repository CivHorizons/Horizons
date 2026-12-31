package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.groups.GroupsService
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.menu.ui.bindAction
import java.util.UUID

/**
 * The left pane of every Groups page: the player's groups as trees, their pending invites, and Create.
 * [BaseGroupsPage] handles its actions.
 */
internal object GroupsSidebar {

    // Prefixed so they can't collide with a page's own actions
    const val OPEN = "Sidebar.Open"
    const val CREATE = "Sidebar.Create"
    const val ACCEPT = "Sidebar.Accept"
    const val DECLINE = "Sidebar.Decline"

    fun build(
        playerRef: PlayerRef,
        groupsService: GroupsService,
        selected: UUID?,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        commands.set("#SidebarHeader.Text", groupsTranslation("ui.list.groups"))
        commands.set("#SidebarInvitesHeader.Text", groupsTranslation("ui.list.invites"))
        commands.set("#SidebarEmptyLabel.Text", groupsTranslation("ui.list.none"))
        commands.set("#SidebarCreateButton.Text", groupsTranslation("ui.list.create"))
        events.bindAction("#SidebarCreateButton", CREATE)

        buildGroups(playerRef, groupsService, selected, commands, events)
        buildInvites(playerRef, groupsService, commands, events)
    }

    private fun buildGroups(
        playerRef: PlayerRef,
        groupsService: GroupsService,
        selected: UUID?,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val groups = treeOrder(groupsService.getGroups(playerRef).values)
        commands.set("#SidebarEmptyLabel.Visible", groups.isEmpty())
        val listed = groups.toSet()

        groups.forEachIndexed { i, group ->
            val row = "#SidebarGroupList[$i]"
            // Indented below its parent when that is listed too; otherwise named in full, as nothing above shows
            val shownParents = group.lineage.drop(1).count { it in listed }
            commands.append("#SidebarGroupList", "Pages/Groups/EntryButton.ui")
            TreeIndent.build(row, shownParents, commands)
            commands.set("$row #Name.Text", if (group.parentGroup in listed) group.name else group.path)
            commands.set(
                "$row #Detail.Text",
                groupsTranslation("ui.list.row")
                    .param("role", group.roleOf(playerRef.uuid)?.name.orEmpty())
                    .param("count", group.members.size)
            )
            commands.set("$row #Marker.Visible", group.uuid == selected)
            events.bindAction(row, OPEN, group.uuid.toString())
        }

        // Every page draws the list anew, scrolled to the top
        val selectedRow = groups.indexOfFirst { it.uuid == selected }
        if (selectedRow >= 0) commands.set("#SidebarGroupList.ScrollChildIndexIntoView", selectedRow)
    }

    private fun buildInvites(
        playerRef: PlayerRef,
        groupsService: GroupsService,
        commands: UICommandBuilder,
        events: UIEventBuilder,
    ) {
        val invited = treeOrder(groupsService.getInvitesFor(playerRef).values)
        commands.set("#SidebarInvitesSection.Visible", invited.isNotEmpty())

        invited.forEachIndexed { i, group ->
            val row = "#SidebarInviteList[$i]"
            val invite = group.invites.getValue(playerRef.uuid)
            commands.append("#SidebarInviteList", "Pages/Groups/IncomingInviteRow.ui")
            commands.set("$row #Name.Text", group.path)
            val inviter = group.memberName(invite.inviter)
            commands.set("$row #Detail.Text", groupsTranslation("ui.list.inviterow").param("inviter", inviter))
            commands.set("$row #AcceptButton.Text", groupsTranslation("ui.list.accept"))
            commands.set("$row #DeclineButton.Text", groupsTranslation("ui.list.decline"))
            events.bindAction("$row #AcceptButton", ACCEPT, group.uuid.toString())
            events.bindAction("$row #DeclineButton", DECLINE, group.uuid.toString())
        }
    }

    /**
     * [groups] with each subgroup right after its parent, siblings by name.
     */
    fun treeOrder(groups: Collection<Group>): List<Group> = groups.sortedWith { a, b ->
        val first = a.lineage.toList().asReversed().map { it.name.lowercase() }
        val second = b.lineage.toList().asReversed().map { it.name.lowercase() }
        first.zip(second).map { (x, y) -> x.compareTo(y) }.firstOrNull { it != 0 } ?: first.size.compareTo(second.size)
    }
}
