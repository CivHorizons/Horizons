package net.civhorizons.horizons.groups

import com.hypixel.hytale.codec.builder.BuilderCodec

// No settings yet
@Suppress("UtilityClassWithPublicConstructor")
class GroupsConfig {
    companion object {
        val CODEC: BuilderCodec<GroupsConfig> = BuilderCodec
            .builder(GroupsConfig::class.java, ::GroupsConfig)
            .build()
    }
}
