package net.civhorizons.horizons.aegis.map

/**
 * The land one group's fields cover.
 *
 * @param path the group's path
 */
data class GroupLand(val path: String, val frontiers: Set<ClaimArea>, val citadels: Set<ClaimArea>) {

    companion object {
        /**
         * The shapes each of [lands] has on the map, in the same order.
         *
         * A group's fields that meet are one shape. A subgroup's land is taken out of the Frontiers of the groups above
         * it, since it says more about who the land is for. Groups that aren't above one another overlap.
         */
        fun shapes(lands: List<GroupLand>): List<List<ClaimShape>> = lands.map { land ->
            val taken = lands.filter { ClaimShape.isBelow(it.path, land.path) }
                .flatMap { it.frontiers + it.citadels }
                .filter { area -> land.frontiers.any(area::overlaps) }
            ClaimShape.merge(land.path, cut(land.frontiers, taken) + land.citadels)
        }

        /**
         * The land of [areas] that isn't in [taken].
         */
        private fun cut(areas: Set<ClaimArea>, taken: List<ClaimArea>): Set<ClaimArea> {
            if (taken.isEmpty()) return areas
            val grid = ClaimGrid(areas + taken)
            val without = grid.covered(taken)
            val left = grid.covered(areas)
            left.forEachIndexed { row, cells -> cells.indices.forEach { if (without[row][it]) cells[it] = false } }
            return grid.areas(left)
        }
    }
}
