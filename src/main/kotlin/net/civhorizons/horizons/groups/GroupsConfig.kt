package net.civhorizons.horizons.groups

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec

class GroupsConfig(
    // How many levels of subgroups a top-level group can have below it. 2 allows Icenia/Vault/Doors.
    var maxSubgroupDepth: Int = DEFAULT_MAX_SUBGROUP_DEPTH,
    // How many top-level groups a player can be an Owner of before they can't create more.
    var maxTopLevelGroups: Int = DEFAULT_MAX_TOP_LEVEL_GROUPS,
) {
    companion object {
        const val DEFAULT_MAX_SUBGROUP_DEPTH = 2
        const val DEFAULT_MAX_TOP_LEVEL_GROUPS = 10

        val CODEC: BuilderCodec<GroupsConfig> = BuilderCodec
            .builder(GroupsConfig::class.java, ::GroupsConfig)
            .append(KeyedCodec("MaxSubgroupDepth", Codec.INTEGER),
                { config, depth -> config.maxSubgroupDepth = depth },
                { it.maxSubgroupDepth },
            ).add()
            .append(KeyedCodec("MaxTopLevelGroups", Codec.INTEGER),
                { config, limit -> config.maxTopLevelGroups = limit },
                { it.maxTopLevelGroups },
            ).add()
            .build()
    }
}
