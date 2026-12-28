package net.civhorizons.horizons.world.spawn

import com.hypixel.hytale.math.vector.Transform
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.worldmap.WorldMapManager
import com.hypixel.hytale.server.core.universe.world.worldmap.markers.MapMarkerBuilder
import com.hypixel.hytale.server.core.universe.world.worldmap.markers.MarkersCollector

// Stop spawn marker from jumping around on the map
object SpawnAreaMarker : WorldMapManager.MarkerProvider {

    const val KEY = "spawn"

    override fun update(world: World, player: Player, collector: MarkersCollector) {
        if (!world.gameplayConfig.worldMapConfig.isDisplaySpawn) return
        collector.add(
            MapMarkerBuilder("Spawn", "Spawn.png", Transform(0.0, 0.0, 0.0))
                .withName(Message.translation("server.general.spawn"))
                .build(),
        )
    }
}
