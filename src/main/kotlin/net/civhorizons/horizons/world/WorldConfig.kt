package net.civhorizons.horizons.world

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec

class WorldConfig(
    // Radius of the world border, in blocks
    var borderRadius: Int = DEFAULT_BORDER_RADIUS,
) {
    companion object {
        const val DEFAULT_BORDER_RADIUS = 5000

        val CODEC: BuilderCodec<WorldConfig> = BuilderCodec.builder(WorldConfig::class.java, ::WorldConfig)
            .append(KeyedCodec("BorderRadius", Codec.INTEGER),
                { config, radius -> config.borderRadius = radius },
                { it.borderRadius },
            ).add()
            .build()
    }
}
