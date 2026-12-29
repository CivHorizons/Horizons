package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.section.SectionLoadSystem
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.data.ReinforcementLoader

/**
 * Asks the [ReinforcementLoader] for the reinforcements of each main grid section as it loads.
 */
class ReinforcementSectionLoadSystem(
    sectionType: ComponentType<ChunkStore, BlockReinforcementSection>,
    loader: ReinforcementLoader,
) : SectionLoadSystem<BlockReinforcementSection>(sectionType, loader, { it.fill(emptyMap()) })
