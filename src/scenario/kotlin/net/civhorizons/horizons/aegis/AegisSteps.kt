package net.civhorizons.horizons.aegis

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.reinforcement.ReinforcementSteps
import net.civhorizons.horizons.world.shape.FaceShape
import net.civhorizons.horizons.world.shape.baseBlockId
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos

/**
 * Scenario steps for Aegis fields, which sit on reinforced blocks.
 */
interface AegisSteps : ReinforcementSteps {

    val aegis: AegisService get() = Horizons.instance.aegisModule.service

    private fun keyOf(at: Pos): AegisKey {
        val p = at(at)
        return AegisKey(world.worldConfig.uuid, p.x, p.y, p.z)
    }

    /**
     * Place the Aegis block [itemId] at [at]. Unlike [Actor.place], any of its shapes counts, since it takes the shape
     * for its neighbours as soon as it's down.
     */
    fun Actor.placeAegis(itemId: String, at: Pos) {
        tryPlace(itemId, at)
        expect("$at holds $itemId, in any shape") {
            val found = blockAt(at)?.id
            if (baseBlockId(found) != itemId) fail("It holds $found")
        }
    }

    /**
     * Place the Aegis block [itemId] at [at] and reinforce it to [group], raising its field.
     */
    fun Actor.placeReinforcedAegis(itemId: String, at: Pos, group: Group) {
        placeAegis(itemId, at)
        reinforce(at, group)
    }

    /**
     * A copy of the Aegis at [at], or null if there is none active there.
     */
    fun aegisAt(at: Pos): Aegis? = onWorld { aegis.at(keyOf(at))?.copy() }

    /**
     * Set the strength of the Aegis at [at], as if stopped attempts had worn it to that.
     */
    fun setAegisStrength(at: Pos, strength: Float) = action("Set the Aegis at $at to strength $strength") {
        onWorld {
            val found = checkNotNull(aegis.at(keyOf(at))) { "There is no Aegis at $at" }
            found.strength = strength
        }
    }

    /**
     * Expect an Aegis at [at], with less than full strength if [worn].
     */
    fun expectAegis(at: Pos, worn: Boolean? = null) {
        var found: Aegis? = null
        eventually(
            "there is an Aegis at $at" + when (worn) {
                true -> ", worn down"
                false -> ", at full strength"
                null -> ""
            },
            explain = { found?.let { "Its strength is ${it.strength}" } ?: "There is none" },
        ) {
            found = aegisAt(at)
            val full = found?.let { aegis.config.type(it.kind).strength }
            found != null && when (worn) {
                true -> found!!.strength < full!!
                false -> found!!.strength == full
                null -> true
            }
        }
    }

    fun expectNoAegis(at: Pos) =
        eventually("there is no Aegis at $at", explain = { "There still is" }) { aegisAt(at) == null }

    /**
     * Expect the Aegis block at [at] to show [state]: [FaceShape.OPEN], or a covered shape such as `Covered_S`.
     */
    fun expectShape(at: Pos, state: String) {
        var shown: String? = null
        eventually("the Aegis block at $at shows $state", explain = { "It shows $shown" }) {
            shown = blockAt(at)?.let(::stateOf)
            shown == state
        }
    }

    private fun stateOf(type: BlockType): String {
        if (!type.isState) return FaceShape.OPEN
        val base = BlockType.getAssetMap().getAsset(baseBlockId(type.id))
        return base?.getStateForBlock(type) ?: "?${type.id}"
    }
}
