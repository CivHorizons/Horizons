package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.codec.codecs.map.MapCodec

class ReinforcementConfig(
    // Items that can reinforce blocks, by item id
    var materials: Map<String, MaterialConfig> = DEFAULT_MATERIALS,
    // Explosion damage to a reinforcement is multiplied by this. 0 makes reinforced blocks explosion-proof.
    var explosionDamageMultiplier: Float = 1f,
    // How long after a reinforcement is damaged its position can't be reinforced again, by repairing it or by placing a
    // new block there. 0 allows it at once.
    var repairDelaySeconds: Float = DEFAULT_REPAIR_DELAY,
    // How much of its strength a reinforcement can have lost and still give its material back, from 0 to 1
    var maxRefundDamage: Float = DEFAULT_MAX_REFUND_DAMAGE,
    // Block type ids that can never be reinforced
    var nonReinforceableBlocks: Array<String> = emptyArray(),
    // Whether reinforced blocks sparkle in info mode and burst into stars when reinforced
    var effectsEnabled: Boolean = true,
    // How far, in blocks, info mode makes reinforced blocks sparkle
    var infoRadius: Int = DEFAULT_INFO_RADIUS,
    // Most blocks sparkling at once, nearest first. Each is a particle effect, so keep it modest.
    var infoMaxBlocks: Int = DEFAULT_INFO_MAX_BLOCKS,
    // Sparkle color, as #rrggbb, for blocks reinforced to groups the player can't access
    var foreignParticleColor: String = DEFAULT_FOREIGN_PARTICLE_COLOR,
) {
    /**
     * The material config for an item, or null if the item can't reinforce.
     */
    fun material(itemId: String?): MaterialConfig? = itemId?.let { materials[it] }

    /**
     * The star color for blocks reinforced with [itemId], as #rrggbb.
     */
    fun particleColor(itemId: String): String =
        materials[itemId]?.particleColor ?: DEFAULT_MATERIALS[itemId]?.particleColor ?: DEFAULT_PARTICLE_COLOR


    /**
     * A reinforcing material.
     *
     * @param strength how much damage, in full block breaks, it takes to break through
     * @param refund whether the item is given back when a member breaks or replaces the reinforcement, unless it has
     *   lost more than [maxRefundDamage]
     * @param particleColor star color, as #rrggbb, for blocks reinforced with it. Unset uses the built-in color for
     *   the default materials, or white.
     */
    class MaterialConfig(
        var strength: Float = 1f,
        var refund: Boolean = true,
        var particleColor: String? = null,
    ) {
        companion object {
            val CODEC: BuilderCodec<MaterialConfig> = BuilderCodec.builder(MaterialConfig::class.java, ::MaterialConfig)
                .append(KeyedCodec("Strength", Codec.FLOAT),
                    { material, strength -> material.strength = strength },
                    { it.strength },
                ).add()
                .append(KeyedCodec("Refund", Codec.BOOLEAN),
                    { material, refund -> material.refund = refund },
                    { it.refund },
                ).add()
                .append(KeyedCodec("ParticleColor", Codec.STRING),
                    { material, color -> material.particleColor = color },
                    { it.particleColor },
                ).add()
                .build()
        }
    }

    companion object {
        const val BASIC = "Horizons_Reinforcement_Basic"
        const val IRONCLAD = "Horizons_Reinforcement_Ironclad"
        const val FORTIFIED = "Horizons_Reinforcement_Fortified"

        private const val BASIC_STRENGTH = 50f
        private const val IRONCLAD_STRENGTH = 600f
        private const val FORTIFIED_STRENGTH = 3000f

        const val DEFAULT_REPAIR_DELAY = 30f
        const val DEFAULT_MAX_REFUND_DAMAGE = 0.25f

        const val DEFAULT_INFO_RADIUS = 16
        const val DEFAULT_INFO_MAX_BLOCKS = 96
        const val DEFAULT_FOREIGN_PARTICLE_COLOR = "#ff5a5a"
        const val DEFAULT_PARTICLE_COLOR = "#ffffff"

        val DEFAULT_MATERIALS: Map<String, MaterialConfig>
            get() = linkedMapOf(
                BASIC to MaterialConfig(BASIC_STRENGTH, particleColor = "#d8d8d8"),
                IRONCLAD to MaterialConfig(IRONCLAD_STRENGTH, particleColor = "#8cc8ff"),
                FORTIFIED to MaterialConfig(FORTIFIED_STRENGTH, particleColor = "#ffd35c"),
            )

        val CODEC: BuilderCodec<ReinforcementConfig> = BuilderCodec
            .builder(ReinforcementConfig::class.java, ::ReinforcementConfig)
            .append(KeyedCodec("Materials", MapCodec(MaterialConfig.CODEC, ::LinkedHashMap)),
                { config, materials -> config.materials = materials },
                { it.materials },
            ).add()
            .append(KeyedCodec("ExplosionDamageMultiplier", Codec.FLOAT),
                { config, multiplier -> config.explosionDamageMultiplier = multiplier },
                { it.explosionDamageMultiplier },
            ).add()
            .append(KeyedCodec("RepairDelaySeconds", Codec.FLOAT),
                { config, seconds -> config.repairDelaySeconds = seconds },
                { it.repairDelaySeconds },
            ).add()
            .append(KeyedCodec("MaxRefundDamage", Codec.FLOAT),
                { config, damage -> config.maxRefundDamage = damage },
                { it.maxRefundDamage },
            ).add()
            .append(KeyedCodec("NonReinforceableBlocks", Codec.STRING_ARRAY),
                { config, blocks -> config.nonReinforceableBlocks = blocks },
                { it.nonReinforceableBlocks },
            ).add()
            .append(KeyedCodec("EffectsEnabled", Codec.BOOLEAN),
                { config, enabled -> config.effectsEnabled = enabled },
                { it.effectsEnabled },
            ).add()
            .append(KeyedCodec("InfoRadius", Codec.INTEGER),
                { config, radius -> config.infoRadius = radius },
                { it.infoRadius },
            ).add()
            .append(KeyedCodec("InfoMaxBlocks", Codec.INTEGER),
                { config, max -> config.infoMaxBlocks = max },
                { it.infoMaxBlocks },
            ).add()
            .append(KeyedCodec("ForeignParticleColor", Codec.STRING),
                { config, color -> config.foreignParticleColor = color },
                { it.foreignParticleColor },
            ).add()
            .build()
    }
}
