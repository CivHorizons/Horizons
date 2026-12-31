package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder
import org.bson.BsonDocument
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TreeIndentTest {

    @Test
    fun `each level is indented by 16`() {
        assertEquals(listOf(0, 16, 32, 48), (0..3).map(TreeIndent::width))
    }

    @Test
    fun `every level is indented more than the one above it, with room left for the name`() {
        val widths = (0..30).map(TreeIndent::width)
        assertTrue(widths.zipWithNext().all { (parent, child) -> child > parent }, "$widths")
        // A sidebar row has 340 for its content
        assertTrue(widths.last() <= 240, "$widths")
    }

    @Test
    @Tag("integration")
    fun `a subgroup's row gets one space as wide as its depth`() {
        assertEquals(
            listOf(
                "#List[4] #Indent.Anchor" to """{"0": {"Width": 48}}""",
                "#List[4] #Indent.Visible" to """{"0": true}""",
            ),
            commandsFor(level = 3),
        )
    }

    @Test
    @Tag("integration")
    fun `a top-level group's row is left as it is`() {
        assertEquals(emptyList(), commandsFor(level = 0))
    }

    // UICommandBuilder needs HytaleLogger, which only loads in integration tests
    private fun commandsFor(level: Int): List<Pair<String?, String>> {
        val commands = UICommandBuilder()
        TreeIndent.build("#List[4]", level, commands)
        return commands.commands.map { it.selector to BsonDocument.parse(it.data).toJson() }
    }
}
