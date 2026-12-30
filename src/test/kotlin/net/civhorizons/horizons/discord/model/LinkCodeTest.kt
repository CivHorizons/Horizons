package net.civhorizons.horizons.discord.model

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LinkCodeTest {

    @Test
    fun `random codes are easy to type and differ`() {
        val codes = List(1000) { LinkCode.random(UUID.randomUUID()).code }

        assertTrue(codes.all { it.length == LinkCode.LENGTH && it.all(LinkCode.CHARACTERS::contains) })
        assertTrue("01OIL".none(LinkCode.CHARACTERS::contains))
        assertEquals(codes.size, codes.toSet().size)
    }
}
