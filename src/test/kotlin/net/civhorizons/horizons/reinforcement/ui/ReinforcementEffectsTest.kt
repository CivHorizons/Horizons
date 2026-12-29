package net.civhorizons.horizons.reinforcement.ui

import com.hypixel.hytale.protocol.Color
import kotlin.test.Test
import kotlin.test.assertEquals

class ReinforcementEffectsTest {

    private fun rgb(color: Color) = Triple(
        color.red.toInt() and 0xff,
        color.green.toInt() and 0xff,
        color.blue.toInt() and 0xff,
    )

    @Test
    fun `parses hex colors with or without a hash`() {
        assertEquals(Triple(255, 0, 0), rgb(ReinforcementEffects.colorOf("#ff0000")))
        assertEquals(Triple(0, 255, 0), rgb(ReinforcementEffects.colorOf("00FF00")))
        assertEquals(Triple(0xff, 0xd3, 0x5c), rgb(ReinforcementEffects.colorOf(" #ffd35c ")))
    }

    @Test
    fun `anything else is white`() {
        listOf("", "#fff", "#gggggg", "#12345678", "red").forEach {
            assertEquals(Triple(255, 255, 255), rgb(ReinforcementEffects.colorOf(it)))
        }
    }

    @Test
    fun `parsed colors are independent copies`() {
        val first = ReinforcementEffects.colorOf("nope")
        first.red = 0

        assertEquals(Triple(255, 255, 255), rgb(ReinforcementEffects.colorOf("nope")))
    }
}
