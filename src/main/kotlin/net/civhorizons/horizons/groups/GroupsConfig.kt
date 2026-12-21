package net.civhorizons.horizons.groups

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec

class GroupsConfig(
    // How many levels of subgroups a top-level group can have below it. 2 allows Icenia/Vault/Doors.
    var maxSubgroupDepth: Int = DEFAULT_MAX_SUBGROUP_DEPTH,
) {
    companion object {
        const val DEFAULT_MAX_SUBGROUP_DEPTH = 2

        val CODEC: BuilderCodec<GroupsConfig> = BuilderCodec
            .builder(GroupsConfig::class.java, ::GroupsConfig)
            .append(KeyedCodec("MaxSubgroupDepth", Codec.INTEGER),
                { config, depth -> config.maxSubgroupDepth = depth },
                { it.maxSubgroupDepth },
            ).add()
            .build()
    }
}
