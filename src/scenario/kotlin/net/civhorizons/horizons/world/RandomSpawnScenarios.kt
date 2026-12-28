package net.civhorizons.horizons.world

import com.hypixel.hytale.builtin.worldgen.HytaleAssetsWorldGenProvider
import com.hypixel.hytale.builtin.worldgen.chunk.ChunkGenerator
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid
import com.hypixel.hytale.server.core.universe.Universe
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.world.spawn.BlockColumn
import net.civhorizons.horizons.world.spawn.RandomSpawnProvider
import net.civhorizons.horizons.world.spawn.SafeGround
import net.civhorizons.horizons.world.spawn.SpawnAreaMarker
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import java.util.UUID
import kotlin.math.hypot
import kotlin.time.Duration.Companion.seconds

/**
 * Where players without a bed spawn.
 */
@Scenarios
class RandomSpawnScenarios : ScenarioSuite {

    @Scenario
    fun `players spawn on top of solid blocks`() = scenario {
        val builder = puppet("Builder", BUILDER_SPOT)

        expect("the bare ground is safe") { expectStandingAt(SPOT) }
        builder.place(STONE, SPOT)
        expect("a stone block is stood on") { expectStandingAt(SPOT.offset(dy = 1)) }
    }

    @Scenario
    fun `players don't spawn in water or lava`() = scenario {
        for (fluid in listOf("Water_Source", "Lava_Source")) {
            action("$fluid is at $SPOT") { setFluid(SPOT, fluid) }
            expect("$fluid is not safe") { expectUnsafe(SPOT) }
        }
    }

    @Scenario
    fun `players don't spawn on trees or on blocks that hurt`() = scenario {
        val builder = puppet("Builder", BUILDER_SPOT)

        for ((i, block) in listOf(TRUNK, LEAVES, CACTUS).withIndex()) {
            val spot = SPOT.offset(dx = i * 2)
            builder.place(block, spot)
            expect("$block is not safe") { expectUnsafe(spot) }
        }
    }

    @Scenario
    fun `the default world spawns players on the spawn island, somewhere new each time`() = scenario {
        val default = Universe.get().defaultWorld ?: fail("There is no default world")
        val provider = expect("the default world spawns at random") {
            default.worldConfig.spawnProvider as? RandomSpawnProvider
                ?: fail("${default.name} spawns with ${default.worldConfig.spawnProvider}")
        }
        val player = UUID.randomUUID()
        val spawns = action("find $SPAWNS spawns") {
            List(SPAWNS) { provider.getSpawnPointAsync(default, player).await(30.seconds).position }
        }

        expect("they are within the radius") {
            val far = spawns.filter { hypot(it.x, it.z) > WorldConfig.DEFAULT_SPAWN_RADIUS + 1 }
            if (far.isNotEmpty()) fail("Too far out: $far")
        }
        expect("they differ") {
            val different = spawns.map { it.x to it.z }.toSet().size
            if (different < SPAWNS / 2) fail("Only $different different spawns")
        }
        expect("they are on safe ground") {
            val ground = SafeGround(default)
            val unsafe = spawns.filter {
                ground.find(BlockColumn(it.x.floor(), it.z.floor())).await(30.seconds) != it.y.floor()
            }
            if (unsafe.isNotEmpty()) fail("Unsafe: $unsafe")
        }
        expect("they are on the spawn island, or a rock just off it") {
            val zones = zones(default)
            val stranded = spawns.filterNot { isNearLand(zones, it.x.floor(), it.z.floor()) }
            if (stranded.isNotEmpty()) fail("Out at sea: $stranded")
        }
    }

    @Scenario
    fun `the map marks the middle of the spawn area`() = scenario {
        expect("the default world has a fixed spawn marker") {
            val default = Universe.get().defaultWorld ?: fail("There is no default world")
            val marker = default.worldMapManager.markerProviders[SpawnAreaMarker.KEY]
            if (marker !== SpawnAreaMarker) fail("The spawn marker is $marker")
        }
    }

    private fun HorizonsScenarioContext.standingY(spot: Pos): Int? {
        val block = at(spot)
        return SafeGround(world).find(BlockColumn(block.x, block.z)).await()
    }

    private fun HorizonsScenarioContext.expectStandingAt(spot: Pos) {
        val y = standingY(spot)
        if (y != at(spot).y) fail("Players stand at $y, not ${at(spot).y}")
    }

    private fun HorizonsScenarioContext.expectUnsafe(spot: Pos) {
        standingY(spot)?.let { fail("Players stand at $it") }
    }

    private fun HorizonsScenarioContext.setFluid(spot: Pos, id: String) {
        fun set(fluidId: Int, level: Int) = onWorld {
            val block = at(spot)
            val chunks = world.chunkStore
            val section = chunks.getChunkSectionReferenceAtBlock(block.x, block.y, block.z)
                ?: fail("$spot is not loaded")
            val fluids = chunks.store.getComponent(section, FluidSection.getComponentType())
                ?: fail("$spot can't hold fluids")
            fluids.setFluid(block.x, block.y, block.z, fluidId, level.toByte())
        }
        val fluid = Fluid.getAssetMap().getAsset(id) ?: fail("There is no fluid $id")
        set(Fluid.getAssetMap().getIndex(id), fluid.maxFluidLevel)
        onCleanUp { set(Fluid.EMPTY_ID, 0) }
    }

    // Whether there is land at a column or a short swim from it
    private fun isNearLand(zones: (Int, Int) -> String, x: Int, z: Int): Boolean {
        val steps = -MAX_SWIM..MAX_SWIM step SWIM_STEP
        return steps.any { dx ->
            steps.any { dz -> hypot(dx.toDouble(), dz.toDouble()) <= MAX_SWIM && "Ocean" !in zones(x + dx, z + dz) }
        }
    }

    // Built once, since each generator the provider gives is a new one
    private fun zones(world: World): (Int, Int) -> String {
        val generator = (world.worldConfig.worldGenProvider as HytaleAssetsWorldGenProvider).generator as ChunkGenerator
        val seed = world.worldConfig.seed.toInt()
        return { x, z -> generator.generateZoneBiomeResultAt(seed, x, z).zoneResult.zone.name() }
    }

    companion object {
        private const val STONE = "Rock_Stone"
        private const val TRUNK = "Wood_Oak_Trunk"
        private const val LEAVES = "Plant_Leaves_Oak"
        private const val CACTUS = "Plant_Cactus_1"

        private const val SPAWNS = 30

        private const val MAX_SWIM = 64
        private const val SWIM_STEP = 8

        private val SPOT = pos(3, 1, 0)
        private val BUILDER_SPOT = pos(3, 1, 3)

        private fun Double.floor(): Int = kotlin.math.floor(this).toInt()
    }
}
