package net.civhorizons.horizons.menu.ui

import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.protocol.packets.interface_.CustomPage
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore

/**
 * A page whose updates only reach the player while it's the page they have open.
 */
abstract class HorizonsPage<T : Any>(playerRef: PlayerRef, codec: BuilderCodec<T>) :
    InteractiveCustomUIPage<T>(playerRef, CustomPageLifetime.CanDismiss, codec) {

    /**
     * Send an update now, or as soon as the player's world can if called from another thread. Dropped if the page is
     * no longer open by then.
     *
     * Hytale's own version always queues it, so a second click in the same tick could open another page first, and the
     * client would be told to change elements it doesn't have. Sent at once, the server ignores further clicks until
     * the client has the update.
     */
    final override fun sendUpdate(commandBuilder: UICommandBuilder?, eventBuilder: UIEventBuilder?, clear: Boolean) {
        val ref = playerRef.reference ?: return
        val world = ref.store.externalData.world
        if (world.isInThread) {
            sendNow(ref, commandBuilder, eventBuilder, clear)
        } else {
            world.execute { sendNow(ref, commandBuilder, eventBuilder, clear) }
        }
    }

    /**
     * Rebuild the whole page, if it's still open.
     */
    final override fun rebuild() {
        val ref = playerRef.reference ?: return
        if (isOpen(ref)) super.rebuild()
    }

    protected fun isOpen(ref: Ref<EntityStore>): Boolean = openIn(ref) != null

    private fun sendNow(
        ref: Ref<EntityStore>,
        commands: UICommandBuilder?,
        events: UIEventBuilder?,
        clear: Boolean,
    ) {
        openIn(ref)?.updateLegacyCustomPage(
            CustomPage(
                javaClass.name,
                false,
                clear,
                lifetime,
                commands?.commands ?: UICommandBuilder.EMPTY_COMMAND_ARRAY,
                events?.events ?: UIEventBuilder.EMPTY_EVENT_BINDING_ARRAY,
            ),
        )
    }

    // The player's pages, if this is the open one
    private fun openIn(ref: Ref<EntityStore>) =
        ref.takeIf { it.isValid }
            ?.let { it.store.getComponent(it, Player.getComponentType()) }
            ?.pageManager
            ?.takeIf { it.customPage === this }
}
