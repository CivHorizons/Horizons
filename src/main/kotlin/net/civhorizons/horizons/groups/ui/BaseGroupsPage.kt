package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.GroupActionResult
import net.civhorizons.horizons.groups.GroupsAPI
import net.civhorizons.horizons.groups.GroupsModule
import net.civhorizons.horizons.groups.groupsTranslation
import net.civhorizons.horizons.groups.toMessage
import net.civhorizons.horizons.menu.ui.BaseMenuPage
import net.civhorizons.horizons.menu.ui.MenuPageEvent
import java.util.UUID

/**
 * A page in the Groups tab of the Horizons menu.
 *
 * Every Groups page shares one layout: the sidebar (the player's groups, their invites, and Create) on the left,
 * built and handled here, and the page itself on the right, appended with [appendMain].
 *
 * Pages hold identifiers only and re-read groups from the API on every build and event,
 * so the server always validates against current data.
 */
abstract class BaseGroupsPage(
    playerRef: PlayerRef,
    status: Message? = null,
) : BaseMenuPage(playerRef, GroupsModule.MENU_TAB, status) {

    protected val groupsApi: GroupsAPI get() = Horizons.instance.groupsModule.api

    /**
     * The group this page is about, marked in the sidebar.
     */
    protected open val selectedGroup: UUID? get() = null

    final override fun buildPage(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendBody(commands, LAYOUT)
        GroupsSidebar.build(playerRef, groupsApi, selectedGroup, commands, events)
        buildMain(ref, commands, events, store)
    }

    /**
     * Build the right-hand pane. Start with [appendMain].
     */
    protected abstract fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    )

    protected fun appendMain(commands: UICommandBuilder, document: String) {
        commands.append(MAIN, document)
    }

    final override fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        when (data.action) {
            GroupsSidebar.OPEN -> data.targetUuid()?.let { navigate(ref, store, GroupDetailPage(playerRef, it)) }
            GroupsSidebar.CREATE -> navigate(ref, store, GroupCreatePage(playerRef))
            GroupsSidebar.ACCEPT -> data.targetUuid()?.let { acceptInvite(ref, store, it) }
            GroupsSidebar.DECLINE -> data.targetUuid()?.let { declineInvite(it) }
            else -> handleMainEvent(ref, store, data)
        }
    }

    protected abstract fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent)

    // Joining opens the group straight away
    private fun acceptInvite(ref: Ref<EntityStore>, store: Store<EntityStore>, groupUuid: UUID) {
        val name = groupsApi.getGroup(groupUuid)?.name.orEmpty()
        when (val result = groupsApi.acceptInvite(playerRef, groupUuid)) {
            GroupActionResult.Success -> {
                val joined = groupsTranslation("ui.list.accepted").param("name", name)
                navigate(ref, store, GroupDetailPage(playerRef, groupUuid, joined))
            }
            is GroupActionResult.Error -> refresh(result.toMessage())
        }
    }

    private fun declineInvite(groupUuid: UUID) {
        val name = groupsApi.getGroup(groupUuid)?.name.orEmpty()
        val result = groupsApi.declineInvite(playerRef, groupUuid)
        refresh(result.toMessage { groupsTranslation("ui.list.declined").param("name", name) })
    }

    private companion object {
        const val LAYOUT = "Pages/Groups/GroupsLayout.ui"
        const val MAIN = "#GroupsMain"
    }
}
