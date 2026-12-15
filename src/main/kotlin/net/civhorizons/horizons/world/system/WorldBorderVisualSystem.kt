package net.civhorizons.horizons.world.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.tick.DelayedEntitySystem
import com.hypixel.hytale.protocol.Direction
import com.hypixel.hytale.protocol.Position
import com.hypixel.hytale.protocol.SoundCategory
import com.hypixel.hytale.protocol.ToClientPacket
import com.hypixel.hytale.protocol.packets.world.CancelParticleSystems
import com.hypixel.hytale.protocol.packets.world.SpawnParticleSystem
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.SoundUtil
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.world.WorldConfig
import net.civhorizons.horizons.world.WorldModule
import net.civhorizons.horizons.world.WorldSound
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.random.Random
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shows players near the world border a swirling wall of wind, and plays a howling wind sound.
 *
 * The wall is split into segments, each is one particle system.
 * A segment is rendered for a player when they come in range and fades out when they leave.
 */
class WorldBorderVisualSystem(private val config: () -> WorldConfig) :
    DelayedEntitySystem<EntityStore>(REFRESH_SECONDS) {

    /**
     * The segments one player currently has.
     */
    private class BorderView(val world: String, val radius: Double, val segmentCount: Int, var baseY: Double) {
        val segments = HashMap<Int, Position>()
        var nextHowlAt = 0L
    }

    private val query: Query<EntityStore> = Query.and(
        Player.getComponentType(),
        PlayerRef.getComponentType(),
        TransformComponent.getComponentType(),
    )

    private val views = ConcurrentHashMap<UUID, BorderView>()

    private val howlSound = WorldSound(HOWL_SOUND_ID)

    override fun getQuery(): Query<EntityStore> = query

    override fun tick(
        dt: Float,
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
    ) {
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType())
        val transform = chunk.getComponent(index, TransformComponent.getComponentType())
        if (playerRef == null || transform == null) return

        val config = config()
        val radius = config.borderRadius.toDouble()
        val viewDistance = config.borderVisualDistance.toDouble()
        val position = transform.position
        val distanceFromCenter = sqrt(position.x * position.x + position.z * position.z)
        val visible = config.borderEnabled && config.borderVisualEnabled &&
            radius - distanceFromCenter <= viewDistance

        val packets = ArrayList<ToClientPacket>()
        if (visible) {
            val view = viewFor(playerRef, store.externalData.world.name, radius, position.y, packets)
            updateSegments(view, position.x, position.z, viewDistance, packets)
            howl(view, chunk.getReferenceTo(index), store, position.x, position.y, position.z)
        } else {
            views.remove(playerRef.uuid)?.let {
                clearAll(it, packets)
                WorldModule.LOGGER.atInfo().log("Hiding world border from ${playerRef.username}")
            }
        }
        if (packets.isNotEmpty()) playerRef.packetHandler.write(*packets.toTypedArray())
    }

    /**
     * Forget a player who has left.
     */
    fun forget(uuid: UUID) {
        views.remove(uuid)
    }

    /**
     * The player's current view.
     */
    private fun viewFor(
        playerRef: PlayerRef,
        world: String,
        radius: Double,
        y: Double,
        packets: MutableList<ToClientPacket>,
    ): BorderView {
        val existing = views[playerRef.uuid]
        if (existing != null && existing.world == world && existing.radius == radius) {
            if (abs(y - (existing.baseY + WALL_BELOW_PLAYER)) > HEIGHT_TOLERANCE) {
                // Crossfade the whole stretch to the new height
                clearAll(existing, packets)
                existing.baseY = baseYFor(y)
            }
            return existing
        }

        if (existing != null && existing.world == world) {
            clearAll(existing, packets)
        }

        val segmentCount = (2 * PI * radius / SEGMENT_LENGTH).roundToInt().coerceAtLeast(MIN_SEGMENTS)
        val view = BorderView(world, radius, segmentCount, baseYFor(y))
        views[playerRef.uuid] = view
        WorldModule.LOGGER.atInfo().log("Showing world border to ${playerRef.username}")
        return view
    }

    /**
     * Create the segments that came within range and fade out the ones that left.
     */
    private fun updateSegments(
        view: BorderView,
        x: Double,
        z: Double,
        viewDistance: Double,
        packets: MutableList<ToClientPacket>,
    ) {
        val segmentAngle = 2 * PI / view.segmentCount

        // The player's position along the border, and how many segments either side of it they see
        val playerSegment = atan2(z, x) / segmentAngle
        val halfSpan = viewDistance / (view.radius * segmentAngle)
        val first = floor(playerSegment - halfSpan).toInt()
        val last = ceil(playerSegment + halfSpan).toInt()
        val wanted = (first..last).mapTo(HashSet()) { Math.floorMod(it, view.segmentCount) }

        val gone = view.segments.keys.filter { it !in wanted }
        for (segment in gone) {
            packets.add(cancel(view.segments.remove(segment)!!))
        }

        for (segment in wanted) {
            if (segment in view.segments) continue
            val angle = segment * segmentAngle
            val origin = Position(view.radius * cos(angle), view.baseY, view.radius * sin(angle))
            view.segments[segment] = origin
            packets.add(
                SpawnParticleSystem(
                    PARTICLE_SYSTEM_ID,
                    null,
                    origin,
                    // Turns the segment's local X along the border and its face towards the center of the world (0,0)
                    Direction((PI / 2 - angle).toFloat(), 0f, 0f),
                    1f,
                    null,
                    UNTIL_CANCELLED,
                ),
            )
        }
    }

    /**
     * Plays a wind gust at the stretch of border nearest the player.
     */
    @Suppress("LongParameterList")
    private fun howl(
        view: BorderView,
        ref: Ref<EntityStore>,
        store: Store<EntityStore>,
        x: Double,
        y: Double,
        z: Double,
    ) {
        val now = System.currentTimeMillis()
        if (now < view.nextHowlAt) return
        view.nextHowlAt = now + Random.nextLong(HOWL_INTERVAL_MIN_MS, HOWL_INTERVAL_MAX_MS)
        val sound = howlSound.index() ?: return

        // Nearest point on the border, randomized a bit so gusts come from different places
        val angle = atan2(z, x) + Random.nextDouble(-HOWL_SPREAD, HOWL_SPREAD) / view.radius
        SoundUtil.playSoundEvent3dToPlayer(
            ref,
            sound,
            SoundCategory.Ambient,
            view.radius * cos(angle),
            y,
            view.radius * sin(angle),
            store,
        )
    }

    private fun clearAll(view: BorderView, packets: MutableList<ToClientPacket>) {
        view.segments.values.mapTo(packets, ::cancel)
        view.segments.clear()
    }

    /**
     * Fades out the segment at [origin]
     */
    private fun cancel(origin: Position): CancelParticleSystems = CancelParticleSystems(
        Position(origin.x - CANCEL_MARGIN, origin.y - CANCEL_MARGIN, origin.z - CANCEL_MARGIN),
        Position(origin.x + CANCEL_MARGIN, origin.y + CANCEL_MARGIN, origin.z + CANCEL_MARGIN),
        arrayOf(PARTICLE_SYSTEM_ID),
        false,
    )

    // Snap so small movements up and down don't change the wall's height
    private fun baseYFor(y: Double): Double = floor((y - WALL_BELOW_PLAYER) / HEIGHT_SNAP) * HEIGHT_SNAP

    companion object {
        const val PARTICLE_SYSTEM_ID = "Horizons_World_Border"

        // Only spawns and cancels are sent, so this can be quick without flooding the client.
        private const val REFRESH_SECONDS = 0.5f

        private const val HOWL_SOUND_ID = "SFX_Horizons_World_Border_Howl"

        // The howl clip is ~9s, so these overlap two at a time into a continuous sound
        private const val HOWL_INTERVAL_MIN_MS = 4000L
        private const val HOWL_INTERVAL_MAX_MS = 6000L

        // How far along the wall, in blocks, a gust can come from either side of the player
        private const val HOWL_SPREAD = 16.0

        // No cap from the server; the asset's LifeSpan of 0 keeps it running until canceled.
        private const val UNTIL_CANCELLED = 0f

        // Matches the +/-8 block X emit offset of the wall spawner.
        private const val SEGMENT_LENGTH = 16.0
        private const val MIN_SEGMENTS = 8

        // The wall spans 64 blocks up from its base, which starts this far below the player.
        private const val WALL_BELOW_PLAYER = 16.0
        private const val HEIGHT_SNAP = 8.0

        // How far the player can move vertically from where the wall was placed before it follows.
        private const val HEIGHT_TOLERANCE = 16.0

        // Neighboring origins are 16 blocks apart (over 11 on X or Z), so this box only catches one.
        private const val CANCEL_MARGIN = 1.0
    }
}
