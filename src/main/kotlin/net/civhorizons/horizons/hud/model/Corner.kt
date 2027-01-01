package net.civhorizons.horizons.hud.model

import net.civhorizons.horizons.tasks.model.PinnedTask

/**
 * What a player has in the top right of their screen.
 *
 * @param isWelcome whether they are being welcomed, and told how to open the menu
 * @param pinned the next task of the list they pinned, or null if there is none
 */
data class Corner(val isWelcome: Boolean = false, val pinned: PinnedTask? = null)
