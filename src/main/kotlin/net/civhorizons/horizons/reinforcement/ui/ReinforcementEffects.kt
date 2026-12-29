package net.civhorizons.horizons.reinforcement.ui

import com.hypixel.hytale.protocol.Color
import com.hypixel.hytale.protocol.Direction
import com.hypixel.hytale.protocol.Position
import com.hypixel.hytale.protocol.packets.world.SpawnParticleSystem
import com.hypixel.hytale.server.core.universe.PlayerRef

/**
 * Twinkling star particles on reinforced blocks, sent to a single player and tinted per material.
 *
 * Each effect plays out and ends on its own, so nothing needs cancelling.
 */
object ReinforcementEffects {

    // A few stars twinkling on the block's surface, for info mode. Lasts about a second and a half.
    const val SPARKLE = "Horizons_Reinforcement_Sparkle"

    // A puff of stars bursting out of a block as it's reinforced
    const val BURST = "Horizons_Reinforcement_Burst"

    private const val HALF = 0.5
    private const val HEX_DIGITS = 6
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
    private const val CHANNEL_MASK = 0xff

    private val WHITE = Color(-1, -1, -1)

    fun sparkle(playerRef: PlayerRef, x: Int, y: Int, z: Int, color: Color) = spawn(playerRef, SPARKLE, x, y, z, color)

    fun burst(playerRef: PlayerRef, x: Int, y: Int, z: Int, color: Color) = spawn(playerRef, BURST, x, y, z, color)

    @Suppress("LongParameterList")
    private fun spawn(playerRef: PlayerRef, particleId: String, x: Int, y: Int, z: Int, color: Color) {
        playerRef.packetHandler.write(
            SpawnParticleSystem(
                particleId,
                null,
                Position(x + HALF, y + HALF, z + HALF),
                Direction(0f, 0f, 0f),
                1f,
                color,
                0f,
            ),
        )
    }

    /**
     * Parse `#rrggbb` (the `#` is optional) into a color.
     */
    fun colorOf(hex: String): Color {
        val rgb = hex.trim().removePrefix("#").takeIf { it.length == HEX_DIGITS }?.toIntOrNull(16)
            ?: return Color(WHITE)
        return Color(
            (rgb shr RED_SHIFT and CHANNEL_MASK).toByte(),
            (rgb shr GREEN_SHIFT and CHANNEL_MASK).toByte(),
            (rgb and CHANNEL_MASK).toByte(),
        )
    }
}
