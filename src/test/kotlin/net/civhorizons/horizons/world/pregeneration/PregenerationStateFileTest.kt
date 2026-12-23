package net.civhorizons.horizons.world.pregeneration

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PregenerationStateFileTest {

    @TempDir
    lateinit var folder: Path

    @Test
    fun `reads back what was last written`() {
        val file = PregenerationStateFile(folder)
        assertNull(file.read())

        file.write(PregenerationState(6024, paused = false))
        file.write(PregenerationState(6024, paused = true))
        assertEquals(PregenerationState(6024, paused = true), PregenerationStateFile(folder).read())

        file.delete()
        assertNull(file.read())
    }

    @Test
    fun `a file that makes no sense counts as none`() {
        val damaged = listOf(
            "", "{", "{}", "[]",
            """{"Radius": "far", "Paused": false}""",
            """{"Radius": -5, "Paused": false}""",
        )
        for (text in damaged) {
            Files.writeString(folder.resolve("horizons-pregeneration.json"), text)
            assertNull(PregenerationStateFile(folder).read(), text)
        }
    }
}
