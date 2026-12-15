package net.civhorizons.horizons.reinforcement.component

import com.hypixel.hytale.codec.ExtraInfo
import com.hypixel.hytale.math.util.ChunkUtil
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlockReinforcementSectionCodecTest {

    private val extraInfo = ExtraInfo.THREAD_LOCAL.get()

    private fun reinforcement(health: Float = 25f) = BlockReinforcement(
        group = UUID.randomUUID(),
        material = "Horizons_Reinforcement_Basic",
        health = health,
        maxHealth = 25f,
        blockId = "Rock_Stone_Brick",
        createdAt = 1_700_000_000_000L,
    )

    private fun encodeDecode(section: BlockReinforcementSection): BlockReinforcementSection {
        val encoded = BlockReinforcementSection.CODEC.encode(section, extraInfo)
        return checkNotNull(BlockReinforcementSection.CODEC.decode(encoded, extraInfo))
    }

    @Test
    fun `encode and decode an empty section`() {
        assertTrue(encodeDecode(BlockReinforcementSection()).isEmpty())
    }

    @Test
    fun `put reinforcements, encodeDecode, and get`() {
        val section = BlockReinforcementSection()
        val first = reinforcement(12.5f)
        val second = reinforcement()
        // World coordinates, including negative ones, all inside one 32-block section
        section.put(-32, 0, -32, first)
        section.put(-1, 31, -1, second)

        val decoded = encodeDecode(section)

        assertEquals(2, decoded.size)
        assertEquals(first, decoded[-32, 0, -32])
        assertEquals(second, decoded[-1, 31, -1])
        assertNull(decoded[-2, 31, -1])
    }

    @Test
    fun `broken through reinforcements are dropped on load`() {
        val section = BlockReinforcementSection()
        section.put(0, 0, 0, reinforcement(0f))

        assertTrue(encodeDecode(section).isEmpty())
    }

    @Test
    fun `removing the last reinforcement empties the section`() {
        val section = BlockReinforcementSection()
        section.put(1, 2, 3, reinforcement())

        assertEquals(reinforcement().material, section.remove(1, 2, 3)?.material)
        assertTrue(section.isEmpty())
    }

    @Test
    fun `forEach visits every reinforcement at its section index`() {
        val section = BlockReinforcementSection()
        val first = reinforcement(1f)
        val second = reinforcement(2f)
        section.put(-32, 5, -1, first)
        section.put(3, 31, 0, second)

        val seen = HashMap<Triple<Int, Int, Int>, BlockReinforcement>()
        section.forEach { index, r ->
            seen[Triple(ChunkUtil.xFromIndex(index), ChunkUtil.yFromIndex(index), ChunkUtil.zFromIndex(index))] = r
        }

        // Local coordinates within the section: -32 -> 0, -1 -> 31
        assertEquals(mapOf(Triple(0, 5, 31) to first, Triple(3, 31, 0) to second), seen)
    }

    @Test
    fun `clones are independent`() {
        val section = BlockReinforcementSection()
        section.put(1, 2, 3, reinforcement())

        val copy = section.clone()
        checkNotNull(copy[1, 2, 3]).health = 1f

        assertEquals(25f, section[1, 2, 3]?.health)
    }
}
