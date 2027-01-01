package net.civhorizons.horizons.groups.event

import com.hypixel.hytale.event.IEvent
import net.civhorizons.horizons.groups.model.Group
import java.util.UUID

/**
 * A player joined a group, by creating it or accepting an invite. Can be fired from any thread.
 */
class PlayerJoinGroupEvent(val player: UUID, val group: Group) : IEvent<Void>
