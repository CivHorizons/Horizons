package net.civhorizons.horizons.aegis.map

import net.civhorizons.horizons.groups.model.Group

/**
 * Land one group claims without a gap, from one field or several that meet.
 *
 * @param name what to call it on the map: the group's path
 */
data class ClaimShape(val name: String, val areas: Set<ClaimArea>) {

    fun contains(x: Int, z: Int): Boolean = areas.any { it.contains(x, z) }

    /**
     * True if it belongs to a subgroup of [other]'s group, at any depth.
     */
    fun isBelow(other: ClaimShape): Boolean = isBelow(name, other.name)

    /**
     * The rectangle inside the shape that scores highest by [score], and the biggest of those that tie. A rectangle
     * must never score lower than one inside it.
     */
    fun bestRoom(score: (ClaimArea) -> Double): ClaimArea {
        val order = compareBy(score).thenBy { it.width.toLong() * it.depth }
        val grid = ClaimGrid(areas)
        val inside = grid.covered(areas)

        var best = areas.first()
        // For each column, how many cells up from this row are inside without a gap. One more, always 0, ends the row.
        val heights = IntArray(grid.columns + 1)
        for (row in 0 until grid.rows) {
            for (column in 0 until grid.columns) {
                heights[column] = if (inside[row][column]) heights[column] + 1 else 0
            }
            // Columns still open to the right, from lowest to highest
            val open = ArrayDeque<Int>()
            for (column in heights.indices) {
                while (open.isNotEmpty() && heights[open.last()] >= heights[column]) {
                    val height = heights[open.removeLast()]
                    if (height == 0) continue
                    val from = open.lastOrNull()?.let { it + 1 } ?: 0
                    val room = grid.area(from, row + 1 - height, column - 1, row)
                    if (order.compare(room, best) > 0) best = room
                }
                open += column
            }
        }
        return best
    }

    companion object {
        /**
         * True if the group at [path] is a subgroup of the one at [other], at any depth.
         */
        fun isBelow(path: String, other: String): Boolean = path.startsWith(other + Group.PATH_SEPARATOR)

        /**
         * Join the [areas] of one group that meet or overlap.
         */
        fun merge(name: String, areas: Collection<ClaimArea>): List<ClaimShape> {
            val left = areas.toMutableSet()
            return buildList {
                while (left.isNotEmpty()) {
                    val joined = linkedSetOf(left.first())
                    var added: List<ClaimArea> = joined.toList()
                    while (added.isNotEmpty()) {
                        left -= added.toSet()
                        added = left.filter { area -> added.any { it.touches(area) } }
                        joined += added
                    }
                    add(ClaimShape(name, joined))
                }
            }
        }
    }
}
