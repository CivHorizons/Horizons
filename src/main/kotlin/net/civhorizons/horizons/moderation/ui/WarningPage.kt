package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.moderation.ModerationService
import net.civhorizons.horizons.moderation.ui.ModerationPageEvent.Companion.bind

/**
 * Tells a player about their warnings, one at a time, until they have confirmed all of them. It can be closed without
 * confirming, as nothing protects the player while it's open.
 */
class WarningPage(playerRef: PlayerRef, private val service: ModerationService) :
    InteractiveCustomUIPage<ModerationPageEvent>(playerRef, CustomPageLifetime.CanDismiss, ModerationPageEvent.CODEC) {

    private val text = ModerationText(playerRef.language)

    override fun build(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder,
        events: UIEventBuilder,
        store: Store<EntityStore>,
    ) {
        commands.append("Pages/Moderation/WarningPage.ui")
        val warnings = service.getRecord(playerRef.uuid).unconfirmedWarnings()
        val warning = warnings.firstOrNull() ?: return
        val offense = warning.offense?.let { service.offenses[it]?.name ?: it }
        commands.set(
            "#PageTitle.Text",
            if (warnings.size == 1) text.get("warning.title") else {
                text.get("warning.title.many", "count" to warnings.size)
            },
        )
        commands.set("#Offense.Text", offense ?: text.get("warning.nooffense"))
        commands.set("#Reason.Text", warning.reason)
        commands.set("#Given.Text", text.get("warning.given", "date" to text.date(warning.createdAt)))
        commands.set("#Explanation.Text", text.get("warning.explanation"))
        commands.set("#ConfirmButton.Text", text.get("warning.confirm"))
        events.bind("#ConfirmButton", CONFIRM, warning.id.toString())
    }

    override fun handleDataEvent(ref: Ref<EntityStore>, store: Store<EntityStore>, data: ModerationPageEvent) {
        if (data.action != CONFIRM) return
        data.targetUuid()?.let { service.confirm(playerRef.uuid, it) }
        if (service.getRecord(playerRef.uuid).unconfirmedWarnings().isEmpty()) close() else rebuild()
    }

    private companion object {
        const val CONFIRM = "Confirm"
    }
}
