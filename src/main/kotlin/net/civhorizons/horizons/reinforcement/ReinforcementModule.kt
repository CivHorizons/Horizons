package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.server.core.util.Config
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementChunkComponent

class ReinforcementModule(val horizons: Horizons, private val configHandle: Config<ReinforcementConfig>) {

    val config: ReinforcementConfig get() = configHandle.get()

    fun setup() {
        LOGGER.atInfo().log("Reinforcement module starting...")

        configHandle.save()

        val blockReinforcementChunkComponent = horizons.chunkStoreRegistry.registerComponent(
            BlockReinforcementChunkComponent::class.java,
            "BlockReinforcementChunkComponent",
            BlockReinforcementChunkComponent.CODEC,
        )
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("ReinforcementModule")
    }
}
