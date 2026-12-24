package net.civhorizons.horizons.player

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Called on the world thread when a player joins for the first time.
 */
fun interface NewPlayerListener {
    fun onNewPlayer(ref: Ref<EntityStore>, store: Store<EntityStore>, playerRef: PlayerRef)
}

/**
 * The players who have joined the server, and their first join.
 */
class PlayerModule(horizons: Horizons) : HorizonsModule(horizons) {

    lateinit var service: PlayerService
        private set

    private val newPlayerListeners = CopyOnWriteArrayList<NewPlayerListener>()

    fun addNewPlayerListener(listener: NewPlayerListener) {
        newPlayerListeners += listener
    }

    override fun setup() {
        val database = horizons.databaseModule
        service = PlayerService(database.writer.register(PlayerWriteDomain))

        val loaded = PlayerRepository(database.dataSource).loadAll()
        service.load(loaded)
        LOGGER.atInfo().log("Loaded %d players", loaded.size)

        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java, ::onPlayerReady)
    }

    private fun onPlayerReady(event: PlayerReadyEvent) {
        val ref = event.playerRef
        val store = ref.store

        // Store access must happen on the world thread
        store.externalData.world.execute {
            if (!ref.isValid) return@execute
            val playerRef = store.getComponent(ref, PlayerRef.getComponentType()) ?: return@execute
            if (service.join(playerRef.uuid)) {
                newPlayerListeners.forEach { it.onNewPlayer(ref, store, playerRef) }
            }
        }
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("PlayerModule")
    }
}
