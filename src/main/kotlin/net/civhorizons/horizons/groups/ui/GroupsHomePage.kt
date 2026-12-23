package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.groups.groupsTranslation
import net.civhorizons.horizons.menu.ui.MenuPageEvent

/**
 * The Groups tab with no group open: the sidebar and a hint.
 */
class GroupsHomePage(playerRef: PlayerRef, status: Message? = null) : BaseGroupsPage(playerRef, status) {

    override fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendMain(commands, "Pages/Groups/GroupsHomePage.ui")
        commands.set("#MainTitle.Text", groupsTranslation("ui.list.title"))
        val hasGroups = groupsApi.getGroups(playerRef).isNotEmpty()
        commands.set("#Hint.Text", groupsTranslation(if (hasGroups) "ui.home.select" else "ui.list.empty"))
    }

    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) = Unit
}
