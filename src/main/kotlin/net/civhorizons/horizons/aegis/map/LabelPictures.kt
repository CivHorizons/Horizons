package net.civhorizons.horizons.aegis.map

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * The pictures of names on the map, shared between every player who sees them.
 */
class LabelPictures(private val font: LabelFont) {

    /**
     * A name's letters and the outline around them. Each pixel's strength is from 0 to [LEVELS], by row.
     */
    class Picture(val width: Int, val height: Int, val fill: ByteArray, val line: ByteArray)

    // In blocks. The scale is how many pixels a block has.
    private data class Key(val text: String, val width: Int, val depth: Int, val scale: Int)

    private val pictures = ConcurrentHashMap<Key, Picture>()

    fun of(label: ClaimLabel, scale: Int): Picture =
        pictures.computeIfAbsent(Key(label.text, label.area.width, label.area.depth, scale)) {
            draw(it.text, it.width * scale, it.depth * scale)
        }

    /**
     * Forget the pictures of any name not in [labels].
     */
    fun keepOnly(labels: Collection<ClaimLabel>) {
        val used = labels.mapTo(HashSet()) { Triple(it.text, it.area.width, it.area.depth) }
        pictures.keys.removeIf { Triple(it.text, it.width, it.depth) !in used }
    }

    private fun draw(text: String, width: Int, height: Int): Picture {
        val fill = font.draw(text, width, height)
        val reach = (height * OUTLINE).roundToInt().coerceAtLeast(1)
        val line = FloatArray(fill.size) { pixel ->
            var most = 0f
            for (dz in -reach..reach) for (dx in -reach..reach) {
                val x = pixel % width + dx
                val z = pixel / width + dz
                if (dx * dx + dz * dz <= reach * reach && x in 0 until width && z in 0 until height) {
                    most = maxOf(most, fill[z * width + x])
                }
            }
            most
        }
        return Picture(width, height, levels(fill), levels(line))
    }

    // In steps, so a map picture doesn't end up with too many colors
    private fun levels(strengths: FloatArray) =
        ByteArray(strengths.size) { (strengths[it] * LEVELS).roundToInt().toByte() }

    companion object {
        const val LEVELS = 4f

        // How thick the outline around letters is, as a share of their height
        private const val OUTLINE = 0.05f
    }
}
