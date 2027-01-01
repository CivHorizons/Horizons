package net.civhorizons.horizons.menu

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.menu.data.MenuPrompts
import net.civhorizons.horizons.menu.ui.BaseMenuPage
import net.civhorizons.horizons.menu.ui.MenuTab
import net.civhorizons.horizons.util.onWorldThread

/**
 * The Horizons menu: a full-screen page with a tab per module, opened with its own key or a module's command.
 *
 * Modules register their tab during setup. Tabs appear in registration order.
 */
class MenuModule(horizons: Horizons) : HorizonsModule(horizons) {

    private val registered = LinkedHashMap<String, MenuTab>()

    val tabs: Collection<MenuTab> get() = registered.values

    val prompts = MenuPrompts()

    override fun setup() {
        horizons.registerInputAction(PlayerInputActionEvent.Started::class.java, OPEN_KEY) {
            val ref = it.playerRef
            toggle(ref, ref.store, it.playerRefComponent)
        }

        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) { event ->
            event.onWorldThread {
                // Those with nothing left to find there know the menu already
                if (tabs.any { tab -> tab.isSuggested(it.uuid) }) prompts.start(it)
                // They may have left since, which nothing would tell us again
                if (!it.packetHandler.stillActive()) prompts.forget(it)
            }
        }
        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) { prompts.forget(it.playerRef) }
    }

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

    /**
     * Open the menu on its first tab, or close it if it's open.
     */
    fun toggle(ref: Ref<EntityStore>, store: Store<EntityStore>, playerRef: PlayerRef) {
        val pages = store.getComponent(ref, Player.getComponentType())?.pageManager ?: return
        if (pages.customPage is BaseMenuPage) {
            pages.closePage(ref, store)
        } else {
            tabs.firstOrNull()?.let { open(ref, store, playerRef, it.id) }
        }
    }

    companion object {
        // The file name of the key's definition in Server/InputActions, also named in MenuFrame.ui and CornerHud.ui
        const val OPEN_KEY = "Horizons_OpenMenu"

        val LOGGER = Horizons.LOGGER.getSubLogger("MenuModule")
    }
}
