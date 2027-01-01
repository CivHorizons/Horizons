package net.civhorizons.horizons.menu.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage
import com.hypixel.hytale.server.core.ui.Value
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.menu.MenuModule

/**
 * A page shown inside the full-screen Horizons menu: a bar of tabs across the top, a #Status line under it,
 * and the page's body, which brings its own panels.
 *
 * Subclasses append their layout into the body with [appendBody] and handle their own actions in [handleEvent].
 * Closing is the game's own BackButton, which needs no binding.
 * Tab clicks are handled here.
 *
 * @param tabId the tab this page belongs to, shown as selected
 */
abstract class BaseMenuPage(
    playerRef: PlayerRef,
    private val tabId: String,
    protected var status: Message? = null,
) : HorizonsPage<MenuPageEvent>(playerRef, MenuPageEvent.CODEC) {

    protected val menu: MenuModule get() = Horizons.instance.menuModule

    final override fun build(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        commands.append(FRAME)
        commands.set("#MenuTitle.Text", menuTranslation("title"))
        buildTabs(commands, events)
        buildPage(ref, commands, events, store)
        renderStatus(commands)
    }

    protected abstract fun buildPage(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    )

    /**
     * Append the page's layout to the frame's body.
     */
    protected fun appendBody(commands: UICommandBuilder, document: String) {
        commands.append(BODY, document)
    }

    // A failed action must never break the page. Log it and tell the player.
    @Suppress("TooGenericExceptionCaught")
    final override fun handleDataEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent) {
        try {
            if (data.action == TAB_ACTION) {
                data.target?.let { menu.open(ref, store, playerRef, it) }
            } else {
                handleEvent(ref, store, data)
            }
        } catch (e: Exception) {
            MenuModule.LOGGER.atSevere().withCause(e)
                .log("Error handling %s action %s", javaClass.simpleName, data.action)
            val message = menuTranslation("error.unexpected")
            if (isOpen(ref)) {
                showStatus(message)
            } else {
                // It failed while opening another page, which had already closed this one
                status = message
                navigate(ref, store, this)
            }
        }
    }

    protected abstract fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: MenuPageEvent)

    protected fun navigate(ref: Ref<EntityStore>, store: Store<EntityStore>, page: CustomUIPage) {
        store.getComponent(ref, Player.getComponentType())?.pageManager?.openCustomPage(ref, store, page)
    }

    /**
     * Rebuild the whole page from current data, optionally with a new status.
     */
    protected fun refresh(message: Message? = null) {
        status = message
        rebuild()
    }

    /**
     * Change only the status line.
     */
    protected fun showStatus(message: Message) {
        status = message
        val commands = UICommandBuilder()
        renderStatus(commands)
        sendUpdate(commands, false)
    }

    // Clicking the selected tab is allowed: it returns to that tab's first page.
    private fun buildTabs(commands: UICommandBuilder, events: UIEventBuilder) {
        menu.tabs.forEachIndexed { i, tab ->
            val button = "#MenuTabs[$i]"
            commands.append("#MenuTabs", tab.button)
            val selected = tab.id == tabId
            commands.set("$button #Label.Text", tab.title)
            commands.set("$button #Label.Visible", !selected)
            commands.set("$button #LabelSelected.Text", tab.title)
            commands.set("$button #LabelSelected.Visible", selected)
            commands.set("$button #Selected.Visible", selected)
            if (!selected && tab.isSuggested(playerRef.uuid)) commands.set("$button.Style", GLOW)
            events.bindAction(button, TAB_ACTION, tab.id)
        }
    }

    private fun renderStatus(commands: UICommandBuilder) {
        val message = status
        commands.set("#Status.Visible", message != null)
        if (message != null) {
            commands.set("#Status.Text", message)
        }
    }

    private companion object {
        const val FRAME = "Pages/Menu/MenuFrame.ui"
        const val BODY = "#MenuBody"
        val GLOW: Value<String> = Value.ref("Pages/Menu/MenuTab.ui", "GlowStyle")

        // Page actions are plain words, so this can't collide with them
        const val TAB_ACTION = "Menu.Tab"
    }
}
