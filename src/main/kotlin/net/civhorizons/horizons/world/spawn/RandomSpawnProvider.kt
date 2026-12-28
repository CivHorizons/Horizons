package net.civhorizons.horizons.world.spawn

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.math.vector.Transform
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.chunk.heightmap.HeightmapColumn
import com.hypixel.hytale.server.core.universe.world.spawn.FitToHeightMapSpawnProvider
import com.hypixel.hytale.server.core.universe.world.spawn.GlobalSpawnProvider
import com.hypixel.hytale.server.core.universe.world.spawn.ISpawnProvider
import net.civhorizons.horizons.world.WorldConfig
import net.civhorizons.horizons.world.WorldModule
import org.joml.Vector3d
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.random.Random

class RandomSpawnProvider(private var radius: Int = WorldConfig.DEFAULT_SPAWN_RADIUS) : ISpawnProvider {

    private val circle by lazy { SpawnCircle(radius) }

    private val fallback = FitToHeightMapSpawnProvider(
        GlobalSpawnProvider(Transform(BLOCK_CENTER, HeightmapColumn.NO_HEIGHT.toDouble(), BLOCK_CENTER)),
    )

    override fun getSpawnPointAsync(world: World, uuid: UUID): CompletableFuture<Transform> =
        search(world, SafeGround(world), 1).thenCompose { found ->
            if (found != null) return@thenCompose CompletableFuture.completedFuture(found)
            WorldModule.LOGGER.atWarning()
                .log("No safe spawn in $MAX_ATTEMPTS tries within $radius blocks of 0,0, using 0,0")
            fallback.getSpawnPointAsync(world, uuid)
        }

    private fun search(world: World, ground: SafeGround, attempt: Int): CompletableFuture<Transform?> {
        if (attempt > MAX_ATTEMPTS) return CompletableFuture.completedFuture(null)
        val column = circle.randomColumn(Random)
        return ground.find(column)
            .exceptionally { error ->
                WorldModule.LOGGER.atWarning().withCause(error).log("Could not check $column for a spawn")
                null
            }
            .thenCompose { y ->
                if (y == null) {
                    search(world, ground, attempt + 1)
                } else {
                    val spawn = Transform(column.x + BLOCK_CENTER, y.toDouble(), column.z + BLOCK_CENTER)
                    CompletableFuture.completedFuture(spawn)
                }
            }
    }

    // There is no fixed list to choose from
    @Deprecated("Deprecated in Hytale")
    override fun getSpawnPoints(): Array<Transform> = emptyArray()

    override fun isWithinSpawnDistance(position: Vector3d, distance: Double): Boolean =
        circle.distanceTo(position.x, position.z) < distance

    companion object {
        const val ID = "HorizonsRandom"

        private const val MAX_ATTEMPTS = 30
        private const val BLOCK_CENTER = 0.5

        // Hytale saves a world's spawn provider with the world
        val CODEC: BuilderCodec<RandomSpawnProvider> =
            BuilderCodec.builder(RandomSpawnProvider::class.java, ::RandomSpawnProvider)
                .append(KeyedCodec("Radius", Codec.INTEGER),
                    { provider, radius -> provider.radius = radius },
                    { it.radius },
                ).add()
                .build()
    }
}
