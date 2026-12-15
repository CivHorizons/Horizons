package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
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
import net.civhorizons.horizons.groups.toMessage
import java.util.UUID

/**
 * Pick an online player to invite. Lists players who are neither members nor already invited.
 */
class GroupInvitePage(
    playerRef: PlayerRef,
    override val selectedGroup: UUID,
    status: Message? = null,
) : BaseGroupsPage(playerRef, status) {

    private var search = ""

    override fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendMain(commands, "Pages/Groups/GroupInvitePage.ui")
        commands.set("#MainTitle.Text", groupsTranslation("ui.invite.title"))
        commands.set("#SearchInput.PlaceholderText", groupsTranslation("ui.invite.search"))
        commands.set("#SearchInput.Value", search)
        commands.set("#EmptyLabel.Text", groupsTranslation("ui.invite.empty"))
        commands.set("#BackButton.Text", groupsTranslation("ui.common.back"))
        events.bindAction("#BackButton", BACK)
        events.bindValueChanged("#SearchInput", SEARCH, capture = "#SearchInput.Value")

        val group = groupsApi.getMemberGroup(playerRef, selectedGroup)
        if (group == null) {
            commands.set("#EmptyLabel.Visible", false)
            status = GroupActionResult.Error.NOT_FOUND.toMessage()
            return
        }
        buildPlayerList(group, commands, events)
    }

    private fun buildPlayerList(group: GroupComponent, commands: UICommandBuilder, events: UIEventBuilder) {
        val query = search.trim().lowercase()
        val candidates = Universe.get().players
            .filter { !group.isMember(it.uuid) && !group.invites.containsKey(it.uuid) }
            .filter { it.username.lowercase().contains(query) }
            .sortedBy { it.username.lowercase() }

        commands.clear("#PlayerList")
        commands.set("#EmptyLabel.Visible", candidates.isEmpty())
        candidates.forEachIndexed { i, player ->
            val row = "#PlayerList[$i]"
            commands.append("#PlayerList", "Pages/Groups/EntryButton.ui")
            commands.set("$row #Name.Text", player.username)
            commands.set("$row #Detail.Text", "")
            events.bindAction(row, INVITE, player.uuid.toString())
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
            SEARCH -> {
                // Patch only the list so the search field keeps focus
                search = data.value.orEmpty()
                val commands = UICommandBuilder()
                val events = UIEventBuilder()
                buildPlayerList(group, commands, events)
                sendUpdate(commands, events, false)
            }
            INVITE -> data.targetUuid()?.let { invite(ref, store, it) }
        }
    }

    private fun invite(ref: Ref<EntityStore>, store: Store<EntityStore>, targetUuid: UUID) {
        val target = Universe.get().getPlayer(targetUuid)
        if (target == null) {
            refresh(GroupActionResult.Error.PLAYER_OFFLINE.toMessage())
            return
        }

        when (val result = groupsApi.invitePlayer(playerRef, selectedGroup, target)) {
            GroupActionResult.Success -> {
                val sent = groupsTranslation("ui.invite.sent").param("player", target.username)
                navigate(ref, store, GroupDetailPage(playerRef, selectedGroup, sent))
            }
            is GroupActionResult.Error -> refresh(result.toMessage())
        }
    }

    private companion object {
        const val BACK = "Back"
        const val SEARCH = "Search"
        const val INVITE = "Invite"
    }
}
