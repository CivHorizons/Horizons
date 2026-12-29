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
    // Whether players without a bed spawn at random around 0,0
    var randomSpawnEnabled: Boolean = true,
    // How far from 0,0 they spawn at most, in blocks
    var spawnRadius: Int = DEFAULT_SPAWN_RADIUS,
    // Whether players can hurt each other
    var pvpEnabled: Boolean = true,
    // Whether Hytale's world events, such as goblin breaches, run
    var worldEventsEnabled: Boolean = false,
    // Items no recipe can make
    var uncraftableItems: Set<String> = DEFAULT_UNCRAFTABLE_ITEMS,
    // World generator for the default world when it is first created; blank leaves Hytale's
    var worldGen: String = DEFAULT_WORLD_GEN,
    // How far past the border to pregenerate, in blocks
    var pregenerationMargin: Int = DEFAULT_PREGENERATION_MARGIN,
    // Most chunk columns to generate and save at once while pregenerating
    var pregenerationMaxInFlight: Int = DEFAULT_PREGENERATION_MAX_IN_FLIGHT,
    // Pregeneration pauses when the disk has less space left than this
    var pregenerationMinFreeDiskGb: Int = DEFAULT_PREGENERATION_MIN_FREE_DISK_GB,
) {
    companion object {
        const val DEFAULT_BORDER_RADIUS = 5000
        const val DEFAULT_BORDER_VISUAL_DISTANCE = 64

        const val DEFAULT_SPAWN_RADIUS = 400

        // Teleporters link to any warp on the server. Portal Devices open other worlds, and the keys only work in them.
        val DEFAULT_UNCRAFTABLE_ITEMS = setOf(
            "Teleporter",
            "Portal_Device",
            "PortalKey_Taiga",
            "PortalKey_Hederas_Lair",
            "PortalKey_Windsurf_Valley",
        )

        // Five nation continents around a spawn island
        const val DEFAULT_WORLD_GEN = "Horizons"

        // As far as players can see, 32 chunks
        const val DEFAULT_PREGENERATION_MARGIN = 1024
        const val DEFAULT_PREGENERATION_MAX_IN_FLIGHT = 64
        const val DEFAULT_PREGENERATION_MIN_FREE_DISK_GB = 10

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
            .append(KeyedCodec("RandomSpawnEnabled", Codec.BOOLEAN),
                { config, enabled -> config.randomSpawnEnabled = enabled },
                { it.randomSpawnEnabled },
            ).add()
            .append(KeyedCodec("SpawnRadius", Codec.INTEGER),
                { config, radius -> config.spawnRadius = radius },
                { it.spawnRadius },
            ).add()
            .append(KeyedCodec("PvpEnabled", Codec.BOOLEAN),
                { config, enabled -> config.pvpEnabled = enabled },
                { it.pvpEnabled },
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
            .append(KeyedCodec("PregenerationMargin", Codec.INTEGER),
                { config, margin -> config.pregenerationMargin = margin },
                { it.pregenerationMargin },
            ).add()
            .append(KeyedCodec("PregenerationMaxInFlight", Codec.INTEGER),
                { config, max -> config.pregenerationMaxInFlight = max },
                { it.pregenerationMaxInFlight },
            ).add()
            .append(KeyedCodec("PregenerationMinFreeDiskGb", Codec.INTEGER),
                { config, gb -> config.pregenerationMinFreeDiskGb = gb },
                { it.pregenerationMinFreeDiskGb },
            ).add()
            .build()
    }
}
