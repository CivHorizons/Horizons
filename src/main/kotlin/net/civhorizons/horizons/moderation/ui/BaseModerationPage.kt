package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.protocol.packets.interface_.CustomPage
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.moderation.ModerationModule
import net.civhorizons.horizons.moderation.ModerationService
import net.civhorizons.horizons.moderation.model.ModerationResult
import net.civhorizons.horizons.moderation.model.StaffRank

/**
 * A moderation screen: a list to pick from on the left, what it's about on the right, and a status line above.
 *
 * Hytale doesn't close a page when its player loses a permission, so every click checks it again.
 */
abstract class BaseModerationPage(playerRef: PlayerRef, protected var status: String? = null) :
    InteractiveCustomUIPage<ModerationPageEvent>(playerRef, CustomPageLifetime.CanDismiss, ModerationPageEvent.CODEC) {

    protected val text = ModerationText(playerRef.language)
    protected val service: ModerationService get() = Horizons.instance.moderationModule.service
    protected val names = PlayerNames(Horizons.instance.playerModule.service, service)
    protected val entries = EntryText(text, service, names)

    final override fun build(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        commands.append("Pages/Moderation/ModerationLayout.ui")
        if (isAllowed) {
            buildPanes(commands, events)
            render(commands, events)
        } else {
            status = text.get("error.notallowed")
        }
        renderStatus(commands)
    }

    /**
     * Add the page's panes, with everything in them that never changes.
     */
    protected abstract fun buildPanes(commands: UICommandBuilder, events: UIEventBuilder)

    /**
     * Fill in everything that depends on what was picked. Called again after clicks, so it mustn't touch the text
     * fields.
     */
    protected abstract fun render(commands: UICommandBuilder, events: UIEventBuilder)

    protected abstract fun handleEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: ModerationPageEvent)

    // A failed action must never break the page. Log it and tell the player.
    @Suppress("TooGenericExceptionCaught")
    final override fun handleDataEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: ModerationPageEvent) {
        if (!isAllowed) return rebuild()
        try {
            handleEvent(ref, store, data)
        } catch (e: Exception) {
            ModerationModule.LOGGER.atSevere().withCause(e)
                .log("Error handling %s action %s", javaClass.simpleName, data.action)
            update(text.get("error.unexpected"))
        }
    }

    /**
     * The rank of whoever has the page open, or null if they are no longer staff.
     */
    protected val rank: StaffRank? get() = ModerationModule.rankOf(playerRef.uuid)

    protected val isAllowed: Boolean get() = rank != null

    protected fun mayPenalize(subject: Subject): Boolean =
        subject.id != playerRef.uuid && rank?.mayPenalize(ModerationModule.rankOf(subject.id)) == true

    protected fun isOpen(ref: Ref<EntityStore>): Boolean =
        ref.isValid && ref.store.getComponent(ref, Player.getComponentType())?.pageManager?.customPage === this

    /**
     * Show what changed, and [message] in the status line.
     *
     * @param render what may have changed, by default everything [render] fills in
     */
    protected fun update(
        message: String? = null,
        render: (UICommandBuilder, UIEventBuilder) -> Unit = ::render,
    ) {
        status = message
        val commands = UICommandBuilder()
        val events = UIEventBuilder()
        render(commands, events)
        renderStatus(commands)
        // sendUpdate would queue it, so a second click in the same tick could open another page before it's sent
        val ref = playerRef.reference ?: return
        ref.store.getComponent(ref, Player.getComponentType())?.pageManager?.updateLegacyCustomPage(
            CustomPage(javaClass.name, false, false, lifetime, commands.commands, events.events),
        )
    }

    protected fun navigate(ref: Ref<EntityStore>, store: Store<EntityStore>, page: CustomUIPage) {
        store.getComponent(ref, Player.getComponentType())?.pageManager?.openCustomPage(ref, store, page)
    }

    private fun renderStatus(commands: UICommandBuilder) = commands.setOptional("#Status", status)

    protected fun errorText(error: ModerationResult.Error): String =
        text.get("error.${error.name.lowercase().replace("_", "")}")
}

/**
 * Set a label's text, or hide it if there is none.
 */
internal fun UICommandBuilder.setOptional(selector: String, value: String?) {
    set("$selector.Visible", !value.isNullOrEmpty())
    if (!value.isNullOrEmpty()) set("$selector.Text", value)
}
