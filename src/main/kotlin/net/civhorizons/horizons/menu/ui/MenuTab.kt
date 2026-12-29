package net.civhorizons.horizons.menu.ui

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage
import com.hypixel.hytale.server.core.universe.PlayerRef

/**
 * One tab in the Horizons menu.
 *
 * @param id stable identifier, used in UI events
 * @param title the tab's name in the top bar
 * @param button the tab button's .ui document: a MenuTab from Pages/Menu/MenuTab.ui with the tab's icon.
 *   See Pages/Groups/GroupsTab.ui.
 * @param open builds the page the tab opens on
 */
class MenuTab(
    val id: String,
    val title: Message,
    val button: String,
    val open: (PlayerRef) -> CustomUIPage,
)
