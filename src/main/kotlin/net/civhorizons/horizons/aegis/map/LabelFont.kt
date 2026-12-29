package net.civhorizons.horizons.aegis.map

import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.math.floor

/**
 * The letters names are drawn with on the map. They come from an image rather than a font file, since a server may
 * have no font support. It holds every character a group's path can have.
 */
class LabelFont private constructor(private val image: BufferedImage, private val glyphs: Map<Char, Glyph>) {

    private class Glyph(val start: Int, val width: Int)

    /**
     * How wide [text] is, as a multiple of its height.
     */
    fun width(text: String): Double = text.sumOf { glyph(it).width }.toDouble() / image.height

    /**
     * How strongly [text], drawn [height] pixels high, covers each pixel of a [width] by [height] picture, by row,
     * from 0 to 1.
     */
    fun draw(text: String, width: Int, height: Int): FloatArray {
        // For each column of the text, the column of the image it comes from
        val columns = text.flatMap { char -> glyph(char).let { it.start until it.start + it.width } }
        val scale = image.height.toDouble() / height
        return FloatArray(width * height) { pixel ->
            var sum = 0f
            for (i in 0 until SAMPLES * SAMPLES) {
                val x = floor((pixel % width + (i % SAMPLES + HALF) / SAMPLES) * scale).toInt()
                val y = floor((pixel / width + (i / SAMPLES + HALF) / SAMPLES) * scale).toInt()
                columns.getOrNull(x)?.let { sum += image.raster.getSample(it, minOf(y, image.height - 1), 0) }
            }
            sum / (SAMPLES * SAMPLES * OPAQUE)
        }
    }

    private fun glyph(char: Char): Glyph = glyphs[char] ?: glyphs.getValue(MISSING)

    companion object {
        private const val PATH = "/map/label-font"
        private const val MISSING = '…'
        private const val SAMPLES = 3
        private const val HALF = 0.5
        private const val OPAQUE = 255f

        fun load(): LabelFont {
            fun open(file: String) =
                checkNotNull(LabelFont::class.java.getResourceAsStream(file)) { "$file is missing" }
            var start = 0
            val glyphs = open("$PATH.tsv").bufferedReader().useLines { lines ->
                lines.associate { line ->
                    val width = line.substring(2).toInt()
                    line[0] to Glyph(start, width).also { start += width }
                }
            }
            return LabelFont(open("$PATH.png").use(ImageIO::read), glyphs)
        }
    }
}
