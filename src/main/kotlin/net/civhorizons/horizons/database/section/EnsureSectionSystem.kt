package net.civhorizons.horizons.database.section

import com.hypixel.hytale.component.AddReason
import com.hypixel.hytale.component.Component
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

/**
 * Gives every chunk section a [T], the same way Hytale attaches block health. A [SectionLoadSystem] fills it.
 *
 * Hytale registers each system class only once, so every kind of section needs its own subclass.
 */
abstract class EnsureSectionSystem<T : Component<ChunkStore>>(
    private val sectionType: ComponentType<ChunkStore, T>,
    private val create: () -> T,
) : HolderSystem<ChunkStore>() {

    private val query: Query<ChunkStore> = Query.and(ChunkSection.getComponentType(), Query.not(sectionType))

    override fun onEntityAdd(holder: Holder<ChunkStore>, reason: AddReason, store: Store<ChunkStore>) {
        holder.addComponent(sectionType, create())
    }

    override fun onEntityRemoved(holder: Holder<ChunkStore>, reason: RemoveReason, store: Store<ChunkStore>) = Unit

    override fun getHierarchyScope(): HierarchyScope = HierarchyScope.ALL

    override fun getQuery(): Query<ChunkStore> = query

    override fun getDependencies(): Set<Dependency<ChunkStore>> = RootDependency.firstSet()
}
