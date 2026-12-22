package net.civhorizons.horizons.world

import com.hypixel.hytale.builtin.worldgen.HytaleAssetsWorldGenProvider
import com.hypixel.hytale.builtin.worldgen.chunk.ChunkGenerator
import com.hypixel.hytale.server.core.universe.Universe
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The Horizons world: five nation continents around a spawn island, with Zone 4 islands between them,
 * in open sea inside the border.
 */
@Scenarios
class HorizonsWorldGenScenarios : ScenarioSuite {

    @Scenario
    fun `the default world generates with the Horizons generator`() = scenario {
        expect("the default world's generator is $CONFIG") {
            val default = Universe.get().defaultWorld ?: fail("There is no default world")
            val generator = default.worldConfig.worldGenProvider
            if ((generator as? HytaleAssetsWorldGenProvider)?.config != CONFIG) {
                fail("${default.name} generates with $generator")
            }
        }
    }

    @Scenario
    fun `the nations and the spawn island are land, apart, and inside the border`() = scenario {
        val generator = chunkGenerator()

        for (seed in SEEDS) {
            fun zone(at: Pair<Double, Double>) = zoneAt(generator, seed, at)

            expect("seed $seed: a map of the world is saved for review") {
                saveMap(generator, seed)
            }

            expect("seed $seed: most of the spawn island and of each nation is land") {
                val cores = listOf(Triple("spawn island", 0.0 to 0.0, SPAWN_CORE)) +
                    NATION_ANGLES.mapIndexed { i, angle ->
                        Triple("nation ${i + 1}", ringPoint(NATION_DISTANCE, angle), NATION_CORE)
                    }
                val sunk = cores.mapNotNull { (name, centre, radius) ->
                    val samples = discPoints(centre, radius)
                    val land = samples.count { !isSea(zone(it)) }.toDouble() / samples.size
                    if (land < MIN_LAND) "$name (${(land * 100).toInt()}% land)" else null
                }
                if (sunk.isNotEmpty()) fail("Mostly sea: ${sunk.joinToString()}")
            }

            expect("seed $seed: no land joins two nations or a nation to the spawn island") {
                val land = landMasses { zone(it) }
                val masses = listOf("spawn island" to landMassOf(land, 0.0 to 0.0, SPAWN_CORE)) +
                    NATION_ANGLES.mapIndexed { i, angle ->
                        "nation ${i + 1}" to landMassOf(land, ringPoint(NATION_DISTANCE, angle), NATION_CORE)
                    }
                val joined = masses.groupBy({ it.second }, { it.first }).values.filter { it.size > 1 }
                if (joined.isNotEmpty()) {
                    fail("Joined by land: ${joined.joinToString("; ") { it.joinToString(" and ") }}")
                }
            }

            expect("seed $seed: no land near the border") {
                val shore = (0 until BORDER_SAMPLES).map { 360.0 * it / BORDER_SAMPLES }
                    .map { ringPoint(SEA_RADIUS, it) }
                    .filterNot { isSea(zone(it)) }
                if (shore.isNotEmpty()) fail("Land ${shore.size} times at $SEA_RADIUS, first at ${shore.first()}")
            }

            expect("seed $seed: climate runs cold in the north to hot in the south") {
                fun climate(centre: Pair<Double, Double>, radius: Double) = discPoints(centre, radius)
                    .map { zone(it) }.filterNot { isSea(it) }
                    .groupingBy { it.substringBefore('_') }.eachCount().maxBy { it.value }.key
                val north = climate(ringPoint(NATION_DISTANCE, NATION_ANGLES[0]), NATION_CORE)
                val spawn = climate(0.0 to 0.0, SPAWN_CORE)
                val south = NATION_ANGLES.slice(2..3).map { climate(ringPoint(NATION_DISTANCE, it), NATION_CORE) }
                if (north != "Zone3" || spawn != "Zone1" || south.any { it != "Zone2" }) {
                    fail("Mostly: north nation $north, spawn $spawn, south nations $south")
                }
            }
        }
    }

    @Scenario
    fun `Zone 4 islands lie between the spawn island and the nations`() = scenario {
        val generator = chunkGenerator()

        for (seed in SEEDS) {
            fun devastated(cell: Pair<Int, Int>) = zoneAt(generator, seed, cellPoint(cell)).startsWith("Zone4")
            val land = landMasses { zoneAt(generator, seed, it) }
            val mainland = mainlandMasses(land)

            expect("seed $seed: there are at least $MIN_ISLANDS Zone 4 islands") {
                val islands = land.filterValues { it !in mainland }.entries
                    .groupBy({ it.value }, { it.key })
                    .filterValues { cells -> cells.any { devastated(it) } }
                if (islands.size < MIN_ISLANDS) fail("${islands.size} Zone 4 islands")
            }

            expect("seed $seed: no Zone 4 on the spawn island or a nation") {
                val onMainland = land.filter { (cell, mass) -> mass in mainland && devastated(cell) }.keys
                if (onMainland.isNotEmpty()) {
                    fail("Zone 4 at ${onMainland.size} points, first at ${cellPoint(onMainland.first())}")
                }
            }

            expect("seed $seed: no Zone 4 outside the island band") {
                val astray = land.keys.filter { devastated(it) }.map { cellPoint(it) }
                    .filter { hypot(it.first, it.second) !in ISLAND_BAND }
                if (astray.isNotEmpty()) fail("Zone 4 at ${astray.size} points, first at ${astray.first()}")
            }
        }
    }

    private fun chunkGenerator(): ChunkGenerator =
        HytaleAssetsWorldGenProvider(CONFIG).generator as? ChunkGenerator
            ?: error("$CONFIG does not build a Hytale chunk generator")

    private fun zoneAt(generator: ChunkGenerator, seed: Int, at: Pair<Double, Double>): String =
        generator.generateZoneBiomeResultAt(seed, at.first.toInt(), at.second.toInt()).zoneResult.zone.name()

    /**
     * Each land point on a grid inside the border, numbered by the land mass it belongs to.
     */
    private fun landMasses(zone: (Pair<Double, Double>) -> String): Map<Pair<Int, Int>, Int> {
        val steps = (MAP_RADIUS / SCAN_STEP).toInt()
        val land = mutableSetOf<Pair<Int, Int>>()
        for (i in -steps..steps) {
            for (j in -steps..steps) {
                val at = i * SCAN_STEP to j * SCAN_STEP
                if (hypot(at.first, at.second) <= MAP_RADIUS && !isSea(zone(at))) land += i to j
            }
        }
        val mass = mutableMapOf<Pair<Int, Int>, Int>()
        var masses = 0
        for (start in land) {
            if (start in mass) continue
            val id = masses++
            val queue = ArrayDeque(listOf(start))
            mass[start] = id
            while (queue.isNotEmpty()) {
                val (i, j) = queue.removeFirst()
                for (next in listOf(i + 1 to j, i - 1 to j, i to j + 1, i to j - 1)) {
                    if (next in land && next !in mass) {
                        mass[next] = id
                        queue += next
                    }
                }
            }
        }
        return mass
    }

    // The land masses of the spawn island and the nations
    private fun mainlandMasses(masses: Map<Pair<Int, Int>, Int>): Set<Int> =
        (listOf(landMassOf(masses, 0.0 to 0.0, SPAWN_CORE)) +
            NATION_ANGLES.map { landMassOf(masses, ringPoint(NATION_DISTANCE, it), NATION_CORE) })
            .filterNotNull().toSet()

    private fun cellPoint(cell: Pair<Int, Int>) = cell.first * SCAN_STEP to cell.second * SCAN_STEP

    // The land mass most of a core lies on
    private fun landMassOf(masses: Map<Pair<Int, Int>, Int>, centre: Pair<Double, Double>, radius: Double): Int? =
        discPoints(centre, radius, step = SCAN_STEP)
            .mapNotNull { (x, z) -> masses[Math.round(x / SCAN_STEP).toInt() to Math.round(z / SCAN_STEP).toInt()] }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    private fun saveMap(generator: ChunkGenerator, seed: Int) {
        val size = MAP_RADIUS * 2 / MAP_STEP
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        for (px in 0 until size) {
            for (pz in 0 until size) {
                val x = px * MAP_STEP - MAP_RADIUS
                val z = pz * MAP_STEP - MAP_RADIUS
                val colour = if (hypot(x.toDouble(), z.toDouble()) > MAP_RADIUS) {
                    OUTSIDE
                } else {
                    generator.generateZoneBiomeResultAt(seed, x, z).biome.mapColor
                }
                image.setRGB(px, pz, colour)
            }
        }
        val file = File("scenario-results/horizons-world-$seed.png")
        file.parentFile.mkdirs()
        ImageIO.write(image, "png", file)
    }

    companion object {
        private const val CONFIG = "Horizons"
        private val SEEDS = listOf(1, 1797292038, 424242)

        // Matches the centres in Horizons_Continent.json: the first due north, then clockwise
        private const val NATION_DISTANCE = 2900.0
        private val NATION_ANGLES = listOf(-90.0, -18.0, 54.0, 126.0, 198.0)

        // Sea all the way round, short of the 5000 border
        private const val SEA_RADIUS = 4900.0
        private const val BORDER_SAMPLES = 720

        private const val MAP_RADIUS = 5000
        private const val MAP_STEP = 16
        private const val OUTSIDE = 0x000000

        // How much of a nation's or the spawn island's core must be land, lakes allowed
        private const val NATION_CORE = 900.0
        private const val SPAWN_CORE = 250.0
        private const val MIN_LAND = 0.6
        private const val CORE_STEP = 50.0
        private const val SCAN_STEP = 32.0

        // The Zone 4 islands in Horizons_Continent.json, between the spawn island and the nations
        private const val MIN_ISLANDS = 10
        private val ISLAND_BAND = 600.0..2000.0

        private fun isSea(zone: String) = "Ocean" in zone

        private fun discPoints(
            centre: Pair<Double, Double>,
            radius: Double,
            step: Double = CORE_STEP,
        ): List<Pair<Double, Double>> {
            val steps = (radius / step).toInt()
            return (-steps..steps).flatMap { i -> (-steps..steps).map { j -> i * step to j * step } }
                .filter { (dx, dz) -> hypot(dx, dz) <= radius }
                .map { (dx, dz) -> centre.first + dx to centre.second + dz }
        }

        private fun ringPoint(distance: Double, angle: Double) =
            distance * cos(Math.toRadians(angle)) to distance * sin(Math.toRadians(angle))
    }
}
