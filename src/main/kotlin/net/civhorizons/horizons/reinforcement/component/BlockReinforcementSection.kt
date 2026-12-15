package net.civhorizons.horizons.reinforcement.component

import com.hypixel.hytale.codec.Codec
import com.hypixel.hytale.codec.KeyedCodec
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.codec.codecs.map.Short2ObjectMapCodec
import com.hypixel.hytale.component.Component
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap
import java.util.UUID

/**
 * The reinforced blocks of one chunk section, keyed by section block index.
 *
 * This component is added to sections via [net.civhorizons.horizons.reinforcement.system.EnsureReinforcementSectionSystem].
 *
 * Not thread safe. Only touch this on the world thread.
 */
class BlockReinforcementSection : Component<ChunkStore> {

    private var reinforcements: Short2ObjectMap<BlockReinforcement>? = null

    val size: Int get() = reinforcements?.size ?: 0

    fun isEmpty(): Boolean = reinforcements == null

    /**
     * The reinforcement on the block at world coordinates [x], [y], [z], which must be inside this section.
     */
    operator fun get(x: Int, y: Int, z: Int): BlockReinforcement? = reinforcements?.get(key(x, y, z))

    fun put(x: Int, y: Int, z: Int, reinforcement: BlockReinforcement) {
        val map = reinforcements ?: Short2ObjectOpenHashMap<BlockReinforcement>().also { reinforcements = it }
        map.put(key(x, y, z), reinforcement)
    }

    fun remove(x: Int, y: Int, z: Int): BlockReinforcement? {
        val map = reinforcements ?: return null
        val removed = map.remove(key(x, y, z))
        if (map.isEmpty()) reinforcements = null
        return removed
    }

    fun forEach(action: (index: Int, reinforcement: BlockReinforcement) -> Unit) {
        reinforcements?.short2ObjectEntrySet()?.forEach { action(it.shortKey.toInt(), it.value) }
    }

    override fun clone(): BlockReinforcementSection = BlockReinforcementSection().also { copy ->
        reinforcements?.let { map ->
            copy.reinforcements = Short2ObjectOpenHashMap<BlockReinforcement>(map.size).apply {
                map.short2ObjectEntrySet().forEach { put(it.shortKey, it.value.copy()) }
            }
        }
    }

    private fun setSerialized(entries: Short2ObjectMap<BlockReinforcement>) {
        // A negative key is bad, possibly corrupt.
        entries.short2ObjectEntrySet().removeIf { it.shortKey < 0 || it.value.health <= 0f }
        reinforcements = entries.takeUnless { it.isEmpty() }
    }

    companion object {
        const val VERSION = 0

        private fun key(x: Int, y: Int, z: Int): Short = ChunkUtil.indexBlock(x, y, z).toShort()

        val CODEC: BuilderCodec<BlockReinforcementSection> = BuilderCodec
            .builder(BlockReinforcementSection::class.java, ::BlockReinforcementSection)
            .versioned()
            .codecVersion(VERSION)
            .append(
                KeyedCodec(
                    "Reinforcements",
                    Short2ObjectMapCodec(BlockReinforcement.CODEC, ::Short2ObjectOpenHashMap, false),
                ),
                { section, entries -> section.setSerialized(entries) },
                { it.reinforcements },
            )
            .documentation("Reinforced blocks by section block index.")
            .add()
            .build()
    }
}

/**
 * One reinforced block.
 *
 * @param group the group that owns it. The group may since have been deleted; nobody can act through it then.
 * @param material the item id it was reinforced with.
 * @param health strength left, in full-block breaks. It never regenerates.
 * @param maxHealth the material's strength when it was applied, so later config changes don't rescale old blocks.
 * @param blockId the block type it was applied to, for display.
 * @param createdAt epoch milliseconds when it was applied.
 */
data class BlockReinforcement(
    var group: UUID = UUID(0, 0),
    var material: String = "",
    var health: Float = 0f,
    var maxHealth: Float = 0f,
    var blockId: String = "",
    var createdAt: Long = 0L,
) {
    companion object {
        val CODEC: BuilderCodec<BlockReinforcement> = BuilderCodec
            .builder(BlockReinforcement::class.java, ::BlockReinforcement)
            .append(KeyedCodec("Group", Codec.UUID_BINARY), { r, v -> r.group = v }, { it.group }).add()
            .append(KeyedCodec("Material", Codec.STRING), { r, v -> r.material = v }, { it.material }).add()
            .append(KeyedCodec("Health", Codec.FLOAT), { r, v -> r.health = v }, { it.health }).add()
            .append(KeyedCodec("MaxHealth", Codec.FLOAT), { r, v -> r.maxHealth = v }, { it.maxHealth }).add()
            .append(KeyedCodec("BlockId", Codec.STRING), { r, v -> r.blockId = v }, { it.blockId }).add()
            .append(KeyedCodec("CreatedAt", Codec.LONG), { r, v -> r.createdAt = v }, { it.createdAt }).add()
            .build()
    }
}
