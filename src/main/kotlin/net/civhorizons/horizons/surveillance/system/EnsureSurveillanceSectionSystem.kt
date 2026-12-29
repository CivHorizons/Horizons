package net.civhorizons.horizons.surveillance.system

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.section.EnsureSectionSystem
import net.civhorizons.horizons.surveillance.component.SurveillanceSection

/**
 * Gives every chunk section a [SurveillanceSection]. It starts loading; [SurveillanceSectionLoadSystem] fills it.
 */
class EnsureSurveillanceSectionSystem(sectionType: ComponentType<ChunkStore, SurveillanceSection>) :
    EnsureSectionSystem<SurveillanceSection>(sectionType, ::SurveillanceSection)
