package net.civhorizons.horizons.surveillance.system

import com.hypixel.hytale.component.AddReason
import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.Holder
import com.hypixel.hytale.component.RemoveReason
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.dependency.Dependency
import com.hypixel.hytale.component.dependency.RootDependency
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.HierarchyScope
import com.hypixel.hytale.component.system.HolderSystem
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.surveillance.component.SurveillanceSection

/**
 * Gives every chunk section a [SurveillanceSection]. It starts loading; [SurveillanceSectionLoadSystem] fills it.
 */
class EnsureSurveillanceSectionSystem(
    private val sectionType: ComponentType<ChunkStore, SurveillanceSection>,
) : HolderSystem<ChunkStore>() {

    private val query: Query<ChunkStore> = Query.and(ChunkSection.getComponentType(), Query.not(sectionType))

    override fun onEntityAdd(holder: Holder<ChunkStore>, reason: AddReason, store: Store<ChunkStore>) {
        holder.addComponent(sectionType, SurveillanceSection())
    }

    override fun onEntityRemoved(holder: Holder<ChunkStore>, reason: RemoveReason, store: Store<ChunkStore>) = Unit

    override fun getHierarchyScope(): HierarchyScope = HierarchyScope.ALL

    override fun getQuery(): Query<ChunkStore> = query

    override fun getDependencies(): Set<Dependency<ChunkStore>> = RootDependency.firstSet()
}
