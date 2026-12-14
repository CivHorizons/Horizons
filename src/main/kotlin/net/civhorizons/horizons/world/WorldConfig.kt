package net.civhorizons.horizons.world

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec

class WorldConfig(
    // Whether players are kept inside the world border
    var borderEnabled: Boolean = true,
    // Radius of the world border, in blocks, measured from 0,0
    var borderRadius: Int = DEFAULT_BORDER_RADIUS,
    // TEMP! Before random spawn.
    var spawnAtOrigin: Boolean = true,
) {
    companion object {
        const val DEFAULT_BORDER_RADIUS = 5000

        val CODEC: BuilderCodec<WorldConfig> = BuilderCodec.builder(WorldConfig::class.java, ::WorldConfig)
            .append(KeyedCodec("BorderEnabled", Codec.BOOLEAN),
                { config, enabled -> config.borderEnabled = enabled },
                { it.borderEnabled },
            ).add()
            .append(KeyedCodec("BorderRadius", Codec.INTEGER),
                { config, radius -> config.borderRadius = radius },
                { it.borderRadius },
            ).add()
            .append(KeyedCodec("SpawnAtOrigin", Codec.BOOLEAN),
                { config, enabled -> config.spawnAtOrigin = enabled },
                { it.spawnAtOrigin },
            ).add()
            .build()
    }
}
