package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.codec.builder.BuilderCodec

// No settings yet
@Suppress("UtilityClassWithPublicConstructor")
class ReinforcementConfig {
    companion object {
        val CODEC: BuilderCodec<ReinforcementConfig> = BuilderCodec
            .builder(ReinforcementConfig::class.java, ::ReinforcementConfig)
            .build()
    }
}
