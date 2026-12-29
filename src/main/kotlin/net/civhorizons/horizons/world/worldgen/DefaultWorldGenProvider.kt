package net.civhorizons.horizons.world.worldgen

import com.hypixel.hytale.builtin.worldgen.HytaleAssetsWorldGenProvider
import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.WorldConfig as HytaleWorldConfig
import com.hypixel.hytale.server.core.universe.world.WorldConfigProvider
import net.civhorizons.horizons.world.WorldModule
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture

/**
 * Loads world configs as [inner] does, and gives the default world, when it is first created, the world generator
 * named by [worldGen].
 */
class DefaultWorldGenProvider(
    private val inner: WorldConfigProvider,
    private val worldGen: String,
) : WorldConfigProvider {

    override fun load(savePath: Path, name: String): CompletableFuture<HytaleWorldConfig> {
        // Decided before loading, which writes no file but a later save does
        val isNew = CONFIG_FILES.none { Files.exists(savePath.resolve(it)) }
        return inner.load(savePath, name).thenApply { config ->
            if (isNew && worldGen.isNotBlank() && name.equals(defaultWorldName(), ignoreCase = true)) {
                config.worldGenProvider = HytaleAssetsWorldGenProvider(worldGen)
                config.markChanged()
                WorldModule.LOGGER.atInfo().log("New world $name generates with $worldGen")
            }
            config
        }
    }

    override fun save(savePath: Path, config: HytaleWorldConfig, world: World): CompletableFuture<Void> =
        inner.save(savePath, config, world)

    private fun defaultWorldName(): String? = HytaleServer.get().config.defaults.world

    companion object {
        // Hytale moves an old config.bson to config.json as it loads
        private val CONFIG_FILES = listOf("config.json", "config.bson")
    }
}
