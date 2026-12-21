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
import net.civhorizons.horizons.groups.CreateGroupResult
import net.civhorizons.horizons.groups.groupsTranslation
import net.civhorizons.horizons.groups.toMessage

class GroupCreatePage(playerRef: PlayerRef, status: Message? = null) : BaseGroupsPage(playerRef, status) {

    override fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendMain(commands, "Pages/Groups/GroupCreatePage.ui")
        commands.set("#MainTitle.Text", groupsTranslation("ui.create.title"))
        commands.set("#NameInput.PlaceholderText", groupsTranslation("ui.create.name"))
        commands.set("#CreateButton.Text", groupsTranslation("ui.create.submit"))
        commands.set("#CancelButton.Text", groupsTranslation("ui.common.cancel"))

        events.bindAction("#CreateButton", CREATE, capture = "#NameInput.Value")
        events.bindAction("#CancelButton", CANCEL)
    }

    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        when (data.action) {
            CREATE -> {
                when (val result = groupsApi.createNewGroup(playerRef, data.value.orEmpty())) {
                    is CreateGroupResult.Failed -> showStatus(result.error.toMessage())
                    is CreateGroupResult.Created -> {
                        val created = groupsTranslation("ui.create.success").param("name", result.group.name)
                        navigate(ref, store, GroupDetailPage(playerRef, result.group.uuid, created))
                    }
                }
            }
            CANCEL -> navigate(ref, store, GroupsHomePage(playerRef))
        }
    }

    private companion object {
        const val CREATE = "Create"
        const val CANCEL = "Cancel"
    }
}
