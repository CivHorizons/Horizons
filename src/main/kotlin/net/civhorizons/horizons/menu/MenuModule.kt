package net.civhorizons.horizons.menu

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons

/**
 * One tab in the Horizons menu.
 *
 * @param id stable identifier, used in UI events
 * @param title the window title while the tab is open, and the tab button's tooltip
 * @param button the tab button's .ui document: a Button with a `#Selected` child the menu shows on the open tab.
 *   See Pages/Groups/GroupsTab.ui.
 * @param open builds the page the tab opens on
 */
class MenuTab(
    val id: String,
    val title: Message,
    val button: String,
    val open: (PlayerRef) -> CustomUIPage,
)

/**
 * The Horizons menu: a full-screen window with a tab per module.
 *
 * Modules register their tab during setup. Tabs appear in registration order.
 */
class MenuModule {

    private val registered = LinkedHashMap<String, MenuTab>()

    val tabs: Collection<MenuTab> get() = registered.values

    fun register(tab: MenuTab) {
        require(tab.id !in registered) { "Menu tab ${tab.id} is already registered" }
        registered[tab.id] = tab
    }

    fun getTab(id: String): MenuTab? = registered[id]

    /**
     * Open the menu on the given tab's first page.
     */
    fun open(ref: Ref<EntityStore>, store: Store<EntityStore>, playerRef: PlayerRef, tabId: String) {
        val tab = getTab(tabId) ?: return
        store.getComponent(ref, Player.getComponentType())?.pageManager?.openCustomPage(ref, store, tab.open(playerRef))
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("MenuModule")
    }
}

/**
 * A message from horizons-menu.lang. Pass the key without the file prefix.
 */
fun menuTranslation(key: String): Message = Message.translation("horizons-menu.$key")
