package net.civhorizons.horizons.aegis

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.codec.codecs.map.EnumMapCodec
import net.civhorizons.horizons.reinforcement.ReinforcementConfig
import java.util.EnumMap

class AegisConfig(
    // Claims land: keeps rival groups from settling, but lets anyone build
    var frontier: AegisType = defaultFrontier(),
    // Protects a city from being built over, from the ground to the sky
    var citadel: AegisType = defaultCitadel(),
    // Protects a bunker or vault from being built or dug into
    var vault: AegisType = defaultVault(),
) {
    fun type(kind: AegisKind): AegisType = when (kind) {
        AegisKind.FRONTIER -> frontier
        AegisKind.CITADEL -> citadel
        AegisKind.VAULT -> vault
    }

    /**
     * The settings of one [AegisKind]: its field's shape, strength, and what it stops non-members doing.
     *
     * The field is a box centred on the block: [radius] blocks out in each horizontal direction, [below] blocks down
     * and [above] blocks up. [UNLIMITED] reaches the bottom of the world or the sky.
     *
     * @param stops the actions the field stops, with the strength each stopped attempt costs it
     * @param repairItem the item a member spends to restore strength. Unset means it can't be repaired.
     * @param repairStrength how much strength each [repairItem] restores
     */
    @Suppress("LongParameterList")
    class AegisType(
        var radius: Int = 0,
        var below: Int = 0,
        var above: Int = 0,
        var strength: Float = 1f,
        var stops: Map<AegisAction, Float> = emptyMap(),
        var repairItem: String? = null,
        var repairStrength: Float = 0f,
    ) {
        companion object {
            val CODEC: BuilderCodec<AegisType> = BuilderCodec.builder(AegisType::class.java, ::AegisType)
                .append(KeyedCodec("Radius", Codec.INTEGER),
                    { type, radius -> type.radius = radius },
                    { it.radius },
                ).add()
                .append(KeyedCodec("Below", Codec.INTEGER),
                    { type, below -> type.below = below },
                    { it.below },
                ).add()
                .append(KeyedCodec("Above", Codec.INTEGER),
                    { type, above -> type.above = above },
                    { it.above },
                ).add()
                .append(KeyedCodec("Strength", Codec.FLOAT),
                    { type, strength -> type.strength = strength },
                    { it.strength },
                ).add()
                .append(KeyedCodec("Stops", EnumMapCodec(AegisAction::class.java, Codec.FLOAT)),
                    { type, stops -> type.stops = stops },
                    { it.stops },
                ).add()
                .append(KeyedCodec("RepairItem", Codec.STRING),
                    { type, item -> type.repairItem = item },
                    { it.repairItem },
                ).add()
                .append(KeyedCodec("RepairStrength", Codec.FLOAT),
                    { type, strength -> type.repairStrength = strength },
                    { it.repairStrength },
                ).add()
                .build()
        }
    }

    companion object {
        // Reaches the bottom of the world, or the sky
        const val UNLIMITED = -1

        private fun stops(vararg costs: Pair<AegisAction, Float>): Map<AegisAction, Float> =
            EnumMap<AegisAction, Float>(AegisAction::class.java).apply { putAll(costs) }

        // Starting values, to be balanced
        fun defaultFrontier() = AegisType(
            radius = 64,
            below = UNLIMITED,
            above = UNLIMITED,
            strength = 50f,
            stops = stops(AegisAction.REINFORCE to 1f),
            repairItem = ReinforcementConfig.BASIC,
            repairStrength = 5f,
        )

        fun defaultCitadel() = AegisType(
            radius = 16,
            below = 0,
            above = UNLIMITED,
            strength = 200f,
            stops = stops(AegisAction.PLACE to 1f),
            repairItem = ReinforcementConfig.REINFORCED,
            repairStrength = 10f,
        )

        fun defaultVault() = AegisType(
            radius = 4,
            below = 4,
            above = 4,
            strength = 1000f,
            stops = stops(AegisAction.PLACE to 1f, AegisAction.BREAK to 2f),
            repairItem = ReinforcementConfig.FORTIFIED,
            repairStrength = 25f,
        )

        val CODEC: BuilderCodec<AegisConfig> = BuilderCodec
            .builder(AegisConfig::class.java, ::AegisConfig)
            .append(KeyedCodec("Frontier", AegisType.CODEC),
                { config, type -> config.frontier = type },
                { it.frontier },
            ).add()
            .append(KeyedCodec("Citadel", AegisType.CODEC),
                { config, type -> config.citadel = type },
                { it.citadel },
            ).add()
            .append(KeyedCodec("Vault", AegisType.CODEC),
                { config, type -> config.vault = type },
                { it.vault },
            ).add()
            .build()
    }
}
