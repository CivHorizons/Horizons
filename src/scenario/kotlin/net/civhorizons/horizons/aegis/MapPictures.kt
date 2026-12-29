package net.civhorizons.horizons.aegis

import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.protocol.packets.worldmap.MapImage
import com.hypixel.hytale.protocol.packets.worldmap.UpdateWorldMap
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters
import com.hypixel.hytale.server.core.io.adapter.PacketFilter
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketWatcher
import com.hypixel.hytale.server.core.universe.world.chunk.palette.BitFieldArr
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The map pictures each player was last sent, as they arrive: with anything Horizons colored on them.
 */
class MapPictures {

    private val pictures = ConcurrentHashMap<Pair<UUID, Long>, MapImage>()

    // Added after Horizons' own, so it sees what that made of a picture
    private val filter: PacketFilter = PacketAdapters.registerOutbound(
        PlayerPacketWatcher { player, packet ->
            (packet as? UpdateWorldMap)?.chunks?.forEach { chunk ->
                val key = player.uuid to ChunkUtil.indexChunk(chunk.chunkX, chunk.chunkZ)
                chunk.image?.let { pictures[key] = it } ?: pictures.remove(key)
            }
        },
    )

    /**
     * The color of the block at [x], [z] on [player]'s map, or null if it isn't on there.
     */
    fun color(player: UUID, x: Int, z: Int): Int? {
        val image = pictures[player to ChunkUtil.indexChunkFromBlock(x, z)] ?: return null
        val indices = BitFieldArr(image.bitsPerIndex.toInt(), image.width * image.height)
        indices.set(checkNotNull(image.packedIndices))
        val scale = image.width / ChunkUtil.SIZE
        val pixel = Math.floorMod(z, ChunkUtil.SIZE) * scale * image.width + Math.floorMod(x, ChunkUtil.SIZE) * scale
        return checkNotNull(image.palette)[indices[pixel]]
    }

    /**
     * Where [player]'s map has pure white, which names are drawn in and land isn't: chunks, and pixels within them.
     */
    fun whitePixels(player: UUID): Set<Pair<Long, Int>> = pictures.filterKeys { it.first == player }
        .flatMapTo(HashSet()) { (key, image) ->
            val white = checkNotNull(image.palette).indexOf(WHITE)
            if (white < 0) return@flatMapTo emptyList()
            val indices = BitFieldArr(image.bitsPerIndex.toInt(), image.width * image.height)
            indices.set(checkNotNull(image.packedIndices))
            (0 until image.width * image.height).filter { indices[it] == white }.map { key.second to it }
        }

    fun stop() = PacketAdapters.deregisterOutbound(filter)

    private companion object {
        const val WHITE = -1
    }
}
