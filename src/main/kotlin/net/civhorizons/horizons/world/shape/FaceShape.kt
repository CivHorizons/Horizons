package net.civhorizons.horizons.world.shape

/**
 * A face of a block that a neighbour can cover.
 *
 * @param letter its letter in a state name
 */
enum class BlockFace(val dx: Int, val dy: Int, val dz: Int, val letter: Char) {
    NORTH(0, 0, -1, 'N'),
    EAST(1, 0, 0, 'E'),
    SOUTH(0, 0, 1, 'S'),
    WEST(-1, 0, 0, 'W'),
    UP(0, 1, 0, 'U'),
    DOWN(0, -1, 0, 'D'),
}

/**
 * The state names of a block that changes shape with its neighbours: each combination of faces against a solid block
 * is a state. A shaped block's own model has every face open, and it defines one state for every other combination.
 */
object FaceShape {

    // The state Hytale calls the block's own, here with every face open
    const val OPEN = "default"

    private const val PREFIX = "Covered_"

    /**
     * The state for a block whose [covered] faces touch a solid block: [OPEN], or `Covered_` and the faces' letters
     * in [BlockFace] order, such as `Covered_NSD`.
     */
    fun stateFor(covered: Set<BlockFace>): String {
        if (covered.isEmpty()) return OPEN
        return PREFIX + BlockFace.entries.filter { it in covered }.joinToString("") { "${it.letter}" }
    }

    /**
     * Every state but [OPEN], one for each combination of covered faces.
     */
    val coveredStates: List<String> = (1 until (1 shl BlockFace.entries.size)).map { mask ->
        stateFor(BlockFace.entries.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet())
    }
}
