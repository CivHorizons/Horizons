package net.civhorizons.horizons.world.deletion

import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.WorldConfig
import com.hypixel.hytale.server.core.universe.world.WorldConfigProvider
import java.nio.file.Path
import java.util.concurrent.CompletableFuture

/**
 * Loads world configs as [inner] does, and tells [deletions] of each.
 *
 * No event tells of the worlds Hytale deletes as the server starts, only their configs do.
 */
class WorldConfigWatcher(
    private val inner: WorldConfigProvider,
    private val deletions: WorldDeletions,
) : WorldConfigProvider {

    override fun load(savePath: Path, name: String): CompletableFuture<WorldConfig> =
        inner.load(savePath, name).thenApply { config ->
            deletions.configLoaded(config.uuid, savePath, config.isDeleteOnUniverseStart)
            config
        }

    override fun save(savePath: Path, config: WorldConfig, world: World): CompletableFuture<Void> =
        inner.save(savePath, config, world)
}
