package net.civhorizons.horizons.groups.ui

import com.hypixel.hytale.server.core.ui.Anchor
import com.hypixel.hytale.server.core.ui.Value
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder

/**
 * The space before a group listed below its parents, the row's #Indent.
 */
internal object TreeIndent {
    private const val STEP = 16

    // Levels past FULL_STEPS are indented less, so very deep groups keep room for their name
    private const val FULL_STEPS = 10
    private const val DEEP_STEP = 4

    fun build(row: String, level: Int, commands: UICommandBuilder) {
        // Hidden in the .ui file
        if (level <= 0) return
        commands.setObject("$row #Indent.Anchor", Anchor().apply { setWidth(Value.of(width(level))) })
        commands.set("$row #Indent.Visible", true)
    }

    /**
     * How wide the space is [level] levels below the top of the tree.
     */
    fun width(level: Int): Int =
        level.coerceAtMost(FULL_STEPS) * STEP + (level - FULL_STEPS).coerceAtLeast(0) * DEEP_STEP
}
