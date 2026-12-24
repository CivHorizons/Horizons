package net.civhorizons.horizons.surveillance.system

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.SectionLoadSystem
import net.civhorizons.horizons.surveillance.SurveillanceLoader
import net.civhorizons.horizons.surveillance.component.SurveillanceSection

/**
 * Asks the [SurveillanceLoader] for the Sentries and Sentinels of each main grid section as it loads.
 */
class SurveillanceSectionLoadSystem(
    sectionType: ComponentType<ChunkStore, SurveillanceSection>,
    loader: SurveillanceLoader,
) : SectionLoadSystem<SurveillanceSection>(sectionType, loader::request, { it.fill(emptyMap()) })
