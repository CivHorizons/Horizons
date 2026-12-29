package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.section.EnsureSectionSystem
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection

/**
 * Gives every chunk section a [BlockReinforcementSection]. It starts loading;
 * [ReinforcementSectionLoadSystem] fills it.
 */
class EnsureReinforcementSectionSystem(sectionType: ComponentType<ChunkStore, BlockReinforcementSection>) :
    EnsureSectionSystem<BlockReinforcementSection>(sectionType, ::BlockReinforcementSection)
