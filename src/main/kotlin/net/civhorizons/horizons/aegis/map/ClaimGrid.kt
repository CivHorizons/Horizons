package net.civhorizons.horizons.aegis.map

/**
 * Land cut into cells along the edges of [areas], so that each cell is wholly in or out of every one of them.
 */
class ClaimGrid(areas: Collection<ClaimArea>) {

    // Where cells start. The last is where the final cell ends.
    private val xs = areas.flatMap { listOf(it.minX, it.maxX + 1) }.distinct().sorted().toIntArray()
    private val zs = areas.flatMap { listOf(it.minZ, it.maxZ + 1) }.distinct().sorted().toIntArray()

    val columns get() = xs.size - 1
    val rows get() = zs.size - 1

    /**
     * The land from the cell at [left], [top] to the one at [right], [bottom], both included.
     */
    fun area(left: Int, top: Int, right: Int, bottom: Int) =
        ClaimArea(xs[left], zs[top], xs[right + 1] - 1, zs[bottom + 1] - 1)

    /**
     * Which cells are in any of [areas], by row and column. They must be among those the grid was made for.
     */
    fun covered(areas: Collection<ClaimArea>): List<BooleanArray> {
        // Mark where areas start and end, then add up to get how many cover each cell
        val counts = List(zs.size) { IntArray(xs.size) }
        areas.forEach {
            val left = xs.binarySearch(it.minX)
            val right = xs.binarySearch(it.maxX + 1)
            val top = zs.binarySearch(it.minZ)
            val bottom = zs.binarySearch(it.maxZ + 1)
            counts[top][left]++
            counts[top][right]--
            counts[bottom][left]--
            counts[bottom][right]++
        }
        for (row in zs.indices) for (column in 1 until xs.size) counts[row][column] += counts[row][column - 1]
        for (row in 1 until zs.size) for (column in xs.indices) counts[row][column] += counts[row - 1][column]
        return List(rows) { row -> BooleanArray(columns) { counts[row][it] > 0 } }
    }

    /**
     * The land of the cells that are [inside], as areas that don't overlap.
     */
    fun areas(inside: List<BooleanArray>): Set<ClaimArea> = buildSet {
        // Runs of cells in the row above, and the row each started in. One that goes on unchanged is one area.
        var open = emptyMap<IntRange, Int>()
        for (row in 0..rows) {
            val runs = if (row < rows) runs(inside[row]) else emptyList()
            val next = runs.associateWith { open[it] ?: row }
            open.forEach { (run, top) -> if (run !in next) add(area(run.first, top, run.last, row - 1)) }
            open = next
        }
    }

    private fun runs(cells: BooleanArray): List<IntRange> = buildList {
        var start = -1
        for (i in 0..cells.size) {
            val isInside = i < cells.size && cells[i]
            if (isInside && start < 0) start = i
            if (!isInside && start >= 0) {
                add(start until i)
                start = -1
            }
        }
    }
}
