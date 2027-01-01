package net.civhorizons.horizons.tasks.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.tick.EntityTickingSystem
import com.hypixel.hytale.protocol.SoundCategory
import com.hypixel.hytale.protocol.packets.interface_.EventTitleStyle
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.SoundUtil
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import com.hypixel.hytale.server.core.util.EventTitleUtil
import net.civhorizons.horizons.tasks.data.TaskTitles
import net.civhorizons.horizons.tasks.model.TaskTitle
import net.civhorizons.horizons.util.WorldSound

/**
 * Shows players a title for each task they did, like the one for a new zone. It waits until they have no menu or bench
 * open, as those would hide it.
 */
class TaskTitleSystem(private val titles: TaskTitles) : EntityTickingSystem<EntityStore>() {

    private val query: Query<EntityStore> = Query.and(Player.getComponentType(), PlayerRef.getComponentType())
    private val sound = WorldSound("SFX_Discovery_Z1_Short")

    override fun getQuery(): Query<EntityStore> = query

    @Suppress("ReturnCount")
    override fun tick(
        dt: Float,
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
    ) {
        val player = chunk.getComponent(index, Player.getComponentType()) ?: return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        // Their client can't show it yet
        if (player.isWaitingForClientReady) return
        if (player.pageManager.customPage != null || player.windowManager.windows.isNotEmpty()) return
        titles.next(playerRef)?.let { show(playerRef, it) }
    }

    private fun show(player: PlayerRef, title: TaskTitle) {
        EventTitleUtil.showEventTitleToPlayer(
            player,
            title.primary,
            title.secondary,
            if (title.isMajor) EventTitleStyle.Major else EventTitleStyle.Default,
            null,
            DURATION,
            FADE,
            FADE,
        )
        sound.index()?.let { SoundUtil.playSoundEvent2dToPlayer(player, it, SoundCategory.UI) }
    }

    private companion object {
        // In seconds, together no longer than TaskTitles.SHOWN_MILLIS
        const val DURATION = 3f
        const val FADE = 0.5f
    }
}
