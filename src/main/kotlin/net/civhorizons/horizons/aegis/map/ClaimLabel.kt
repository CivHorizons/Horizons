package net.civhorizons.horizons.aegis.map

import net.civhorizons.horizons.groups.model.Group
import kotlin.math.ceil

/**
 * A name drawn on claimed land, as wide and deep as [area].
 */
data class ClaimLabel(val text: String, val area: ClaimArea) {

    companion object {
        // In blocks. Smaller couldn't be read, and bigger would only hide the land.
        private const val MIN_HEIGHT = 6
        private const val MAX_HEIGHT = 40

        // How much of the room it may take
        private const val MAX_WIDTH_SHARE = 0.8
        private const val MAX_HEIGHT_SHARE = 0.2

        /**
         * A label for each of [shapes] with room for one, where it can be drawn biggest. Where groups' land
         * overlaps, a label moves up or down rather than cover another.
         *
         * @param room the [bestRoom] of a shape
         */
        fun place(
            shapes: Collection<ClaimShape>, font: LabelFont, room: (ClaimShape) -> ClaimArea = { bestRoom(it, font) },
        ): List<ClaimLabel> = buildList {
            shapes.forEach { shape -> place(shape, room(shape), font, map { it.area })?.let(::add) }
        }

        /**
         * Where in [shape] its name can be drawn biggest.
         */
        fun bestRoom(shape: ClaimShape, font: LabelFont): ClaimArea {
            val width = font.width(shape.name)
            return shape.bestRoom { heightIn(it, width) }
        }

        @Suppress("ReturnCount")
        private fun place(
            shape: ClaimShape, room: ClaimArea, font: LabelFont, taken: List<ClaimArea>,
        ): ClaimLabel? {
            val maxWidth = room.width * MAX_WIDTH_SHARE
            if (room.depth < MIN_HEIGHT) return null
            val text = shorten(shape.name, font, maxWidth / MIN_HEIGHT) ?: return null
            val height = heightIn(room, font.width(text)).toInt().coerceIn(MIN_HEIGHT, MAX_HEIGHT)
            val width = ceil(font.width(text) * height).toInt()

            val x = room.minX + (room.width - width) / 2
            val middle = room.minZ + (room.depth - height) / 2
            val spots = (0..(room.depth - height) / 2).flatMap { listOf(middle - it, middle + it) }
                .filter { it >= room.minZ && it + height - 1 <= room.maxZ }
                .map { ClaimArea(x, it, x + width - 1, it + height - 1) }
            return ClaimLabel(text, spots.firstOrNull { spot -> taken.none(spot::overlaps) } ?: spots.first())
        }

        /**
         * How high a text could be drawn in [room], if it is [textWidth] times as wide as it is high.
         */
        private fun heightIn(room: ClaimArea, textWidth: Double): Double =
            minOf(room.width * MAX_WIDTH_SHARE / textWidth, room.depth * MAX_HEIGHT_SHARE)

        /**
         * [name], or as much of its end as fits in [maxWidth]: without the groups above it first, then cut short. The
         * end tells subgroups apart. Null if nothing fits.
         */
        private fun shorten(name: String, font: LabelFont, maxWidth: Double): String? =
            (generateSequence(name) { it.substringAfter(Group.PATH_SEPARATOR, "").ifEmpty { null } } +
                name.indices.asSequence().drop(1).map { "…" + name.drop(it) })
                .firstOrNull { font.width(it) <= maxWidth }
    }
}
