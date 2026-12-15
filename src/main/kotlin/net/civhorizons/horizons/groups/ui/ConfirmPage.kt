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
import java.util.UUID
import net.civhorizons.horizons.groups.groupsTranslation

typealias PageAction = (Ref<EntityStore>, Store<EntityStore>) -> Unit

/**
 * Asks the player to confirm a destructive action. The caller decides where each choice leads.
 */
class ConfirmPage(
    playerRef: PlayerRef,
    private val title: Message,
    private val message: Message,
    private val onConfirm: PageAction,
    private val onCancel: PageAction,
    override val selectedGroup: UUID? = null,
) : BaseGroupsPage(playerRef) {

    override fun buildMain(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        appendMain(commands, "Pages/Groups/ConfirmPage.ui")
        commands.set("#MainTitle.Text", title)
        commands.set("#Message.Text", message)
        commands.set("#ConfirmButton.Text", groupsTranslation("ui.confirm.confirm"))
        commands.set("#CancelButton.Text", groupsTranslation("ui.common.cancel"))

        events.bindAction("#ConfirmButton", CONFIRM)
        events.bindAction("#CancelButton", CANCEL)
    }

    override fun handleMainEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        when (data.action) {
            CONFIRM -> onConfirm(ref, store)
            CANCEL -> onCancel(ref, store)
        }
    }

    private companion object {
        const val CONFIRM = "Confirm"
        const val CANCEL = "Cancel"
    }
}
