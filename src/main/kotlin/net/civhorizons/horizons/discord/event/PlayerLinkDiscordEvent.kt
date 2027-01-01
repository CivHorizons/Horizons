package net.civhorizons.horizons.discord.event

import com.hypixel.hytale.event.IEvent
import java.util.UUID

/**
 * A player linked their Discord account. They may be offline. Fired off the game threads, up to half a minute after
 * they did it, and not for links made while the server was down.
 */
class PlayerLinkDiscordEvent(val player: UUID) : IEvent<Void>
