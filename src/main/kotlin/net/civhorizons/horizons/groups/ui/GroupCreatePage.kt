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
import net.civhorizons.horizons.groups.GroupActionResult
import net.civhorizons.horizons.groups.groupsTranslation
import net.civhorizons.horizons.groups.toMessage
import java.util.UUID

/**
 * Create a top-level group, or a subgroup of [parent].
 */
class GroupCreatePage(
    playerRef: PlayerRef,
    status: Message? = null,
    private val parent: UUID? = null,
) : BaseGroupsPage(playerRef, status) {

    override val selectedGroup: UUID? get() = parent

    override fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendMain(commands, "Pages/Groups/GroupCreatePage.ui")
        val parentPath = parent?.let { groupsApi.getGroup(it)?.path }
        commands.set(
            "#MainTitle.Text",
            if (parentPath == null) groupsTranslation("ui.create.title")
            else groupsTranslation("ui.create.subtitle").param("parent", parentPath),
        )
        commands.set("#NameInput.PlaceholderText", groupsTranslation("ui.create.name"))
        commands.set("#CreateButton.Text", groupsTranslation("ui.create.submit"))
        commands.set("#CancelButton.Text", groupsTranslation("ui.common.cancel"))

        events.bindAction("#CreateButton", CREATE, capture = "#NameInput.Value")
        events.bindAction("#CancelButton", CANCEL)
    }

    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        when (data.action) {
            CREATE -> {
                val name = data.value.orEmpty()
                val result = if (parent == null) groupsApi.createNewGroup(playerRef, name)
                else groupsApi.createSubgroup(playerRef, parent, name)
                when (result) {
                    is CreateGroupResult.Failed -> showStatus(failureMessage(result.error))
                    is CreateGroupResult.Created -> {
                        val created = groupsTranslation("ui.create.success").param("name", result.group.path)
                        navigate(ref, store, GroupDetailPage(playerRef, result.group.uuid, created))
                    }
                }
            }
            CANCEL -> navigate(ref, store, parent?.let { GroupDetailPage(playerRef, it) } ?: GroupsHomePage(playerRef))
        }
    }

    private fun failureMessage(error: GroupActionResult.Error): Message = when (error) {
        GroupActionResult.Error.TOO_MANY_GROUPS -> error.toMessage().param("limit", groupsApi.maxTopLevelGroups)
        else -> error.toMessage()
    }

    private companion object {
        const val CREATE = "Create"
        const val CANCEL = "Cancel"
    }
}
