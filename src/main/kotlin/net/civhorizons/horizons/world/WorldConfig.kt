package net.civhorizons.horizons.world

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec

class WorldConfig(
    // Whether players are kept inside the world border
    var borderEnabled: Boolean = true,
    // Radius of the world border, in blocks, measured from 0,0
    var borderRadius: Int = DEFAULT_BORDER_RADIUS,
    // Whether players near the border see it as a wall of wind
    var borderVisualEnabled: Boolean = true,
    // How close to the border, in blocks, a player must be to see the wall
    var borderVisualDistance: Int = DEFAULT_BORDER_VISUAL_DISTANCE,
    // TEMP! Before random spawn.
    var spawnAtOrigin: Boolean = true,
    // Whether Hytale's world events, such as goblin breaches, run
    var worldEventsEnabled: Boolean = false,
    // Items no recipe can make
    var uncraftableItems: Set<String> = DEFAULT_UNCRAFTABLE_ITEMS,
    // World generator for the default world when it is first created; blank leaves Hytale's
    var worldGen: String = DEFAULT_WORLD_GEN,
) {
    companion object {
        const val DEFAULT_BORDER_RADIUS = 5000
        const val DEFAULT_BORDER_VISUAL_DISTANCE = 64

        // Teleporters link to any warp on the server
        val DEFAULT_UNCRAFTABLE_ITEMS = setOf("Teleporter")

        // Five nation continents around a spawn island
        const val DEFAULT_WORLD_GEN = "Horizons"

        val CODEC: BuilderCodec<WorldConfig> = BuilderCodec.builder(WorldConfig::class.java, ::WorldConfig)
            .append(KeyedCodec("BorderEnabled", Codec.BOOLEAN),
                { config, enabled -> config.borderEnabled = enabled },
                { it.borderEnabled },
            ).add()
            .append(KeyedCodec("BorderRadius", Codec.INTEGER),
                { config, radius -> config.borderRadius = radius },
                { it.borderRadius },
            ).add()
            .append(KeyedCodec("BorderVisualEnabled", Codec.BOOLEAN),
                { config, enabled -> config.borderVisualEnabled = enabled },
                { it.borderVisualEnabled },
            ).add()
            .append(KeyedCodec("BorderVisualDistance", Codec.INTEGER),
                { config, distance -> config.borderVisualDistance = distance },
                { it.borderVisualDistance },
            ).add()
            .append(KeyedCodec("SpawnAtOrigin", Codec.BOOLEAN),
                { config, enabled -> config.spawnAtOrigin = enabled },
                { it.spawnAtOrigin },
            ).add()
            .append(KeyedCodec("WorldEventsEnabled", Codec.BOOLEAN),
                { config, enabled -> config.worldEventsEnabled = enabled },
                { it.worldEventsEnabled },
            ).add()
            .append(KeyedCodec("UncraftableItems", Codec.STRING_ARRAY),
                { config, items -> config.uncraftableItems = items.toSet() },
                { it.uncraftableItems.toTypedArray() },
            ).add()
            .append(KeyedCodec("WorldGen", Codec.STRING),
                { config, worldGen -> config.worldGen = worldGen },
                { it.worldGen },
            ).add()
            .build()
    }
}
