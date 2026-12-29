package net.civhorizons.horizons.aegis.map

import com.hypixel.hytale.protocol.Packet
import com.hypixel.hytale.protocol.packets.worldmap.UpdateWorldMap
import com.hypixel.hytale.server.core.universe.PlayerRef
import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Draws each player's claims on their map.
 *
 * Hytale shares its map pictures between players, so they are drawn on their way out to each one.
 */
class ClaimMap(private val font: LabelFont) {

    private class Shown(val world: UUID, val painter: ClaimPainter)

    private val shown = ConcurrentHashMap<UUID, Shown>()

    // Shared between a group's members, since these take the longest to work out
    private val rooms = ConcurrentHashMap<ClaimShape, ClaimArea>()
    private val pictures = LabelPictures(font)

    /**
     * Show [shapes] on [player]'s map of [world], and take any others off it. Only the parts under
     * shapes and names that change are sent again.
     */
    fun show(player: PlayerRef, world: UUID, shapes: Set<ClaimShape>) {
        val before = shown[player.uuid]?.takeIf { it.world == world }?.painter
        if (before?.shapes == shapes) return
        val labels = ClaimLabel.place(shapes.sortedBy { it.name }, font) { shape ->
            rooms.computeIfAbsent(shape) { ClaimLabel.bestRoom(it, font) }
        }
        val after = ClaimPainter(shapes, labels, pictures)
        // Set first, so the pictures sent again have the new claims
        shown[player.uuid] = Shown(world, after)
        // One block more, for the edges of any land beside it
        val changed = changes(before?.shapes.orEmpty(), after.shapes).flatMap { it.areas }.map { it.grown(1) } +
            changes(before?.labels.orEmpty(), after.labels).map { it.area }
        if (changed.isNotEmpty()) {
            player.worldMapTracker.refreshChunks(LongOpenHashSet(changed.flatMap { it.chunks() }))
        }
        forgetUnused()
    }

    /**
     * If another world is showing something new right now it may be forgotten too, and is only worked out again.
     */
    private fun forgetUnused() {
        val painters = shown.values.map { it.painter }
        rooms.keys.retainAll(painters.flatMapTo(HashSet()) { it.shapes })
        pictures.keepOnly(painters.flatMap { it.labels })
    }

    private fun <T> changes(before: Collection<T>, after: Collection<T>): List<T> =
        (after - before.toSet()) + (before - after.toSet())

    /**
     * Draw the claims on [packet] if it holds map pictures. Runs for everything sent to a player, on any thread.
     */
    @Suppress("ReturnCount")
    fun onSent(player: PlayerRef, packet: Packet) {
        val chunks = (packet as? UpdateWorldMap)?.chunks ?: return
        val claims = shown[player.uuid]?.takeIf { it.world == player.worldUuid } ?: return
        chunks.forEach { chunk ->
            chunk.image = chunk.image?.let { claims.painter.paint(it, chunk.chunkX, chunk.chunkZ) }
        }
    }

    /**
     * Forget a player who has left.
     */
    fun forget(player: UUID) {
        shown.remove(player)
    }
}
