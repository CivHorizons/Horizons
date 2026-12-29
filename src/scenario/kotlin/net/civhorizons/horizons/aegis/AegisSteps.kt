package net.civhorizons.horizons.aegis

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.aegis.AegisScenarioValues.BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.PEDESTAL
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT
import net.civhorizons.horizons.aegis.AegisScenarioValues.VAULT_BLOCK
import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.horizons.aegis.model.AegisRules
import net.civhorizons.horizons.groups.GroupSteps
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.ReinforcementSteps
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.world.shape.FaceShape
import net.civhorizons.horizons.world.shape.baseBlockId
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import kotlin.math.abs

/**
 * Scenario steps for Aegis fields, which sit on reinforced blocks.
 */
@Suppress("TooManyFunctions")
interface AegisSteps : GroupSteps, ReinforcementSteps {

    val aegis: AegisService get() = Horizons.instance.aegisModule.service

    private fun keyOf(at: Pos): BlockKey {
        val p = at(at)
        return BlockKey(world.worldConfig.uuid, p.x, p.y, p.z)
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
     * Raise a Citadel at [BLOCK] on its [PEDESTAL], for a new group of this player's with [members] in it.
     */
    fun Actor.raiseCitadel(vararg members: Actor): Group {
        val group = createGroup("Keep", *members)
        place(STONE, PEDESTAL)
        placeReinforcedAegis(CITADEL, BLOCK, group)
        return group
    }

    /**
     * Raise a Vault at [VAULT_BLOCK], for a new group of this player's.
     */
    fun Actor.raiseVault(): Group {
        val group = createGroup("Keep")
        placeReinforcedAegis(VAULT, VAULT_BLOCK, group)
        return group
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
            val type = aegis.config.type(found.kind)
            // One worn to nothing stays down as it matures
            found.damage = if (strength <= 0f) {
                type.strength
            } else {
                AegisRules.maxStrength(found, type, System.currentTimeMillis()) - strength
            }
        }
    }

    /**
     * Age the Aegis at [at] by [hours], as if it had been set up that much earlier, so it matures.
     */
    fun ageAegis(at: Pos, hours: Float) = action("Age the Aegis at $at by $hours hours") {
        onWorld {
            val found = checkNotNull(aegis.at(keyOf(at))) { "There is no Aegis at $at" }
            found.createdAt -= (hours * HOUR_MILLIS).toLong()
        }
    }

    /**
     * End the wear cooldown of the Aegis at [at], as if its cooldown had passed.
     */
    fun endAegisCooldown(at: Pos) = action("End the wear cooldown of the Aegis at $at") {
        onWorld {
            val found = checkNotNull(aegis.at(keyOf(at))) { "There is no Aegis at $at" }
            found.lastWornAt = 0L
        }
    }

    /**
     * Expect the Aegis at [at] to have [strength] now, as it matures and wears, give or take a little for the time
     * the scenario takes.
     */
    fun expectAegisStrength(at: Pos, strength: Float) {
        var found: Float? = null
        eventually(
            "the Aegis at $at has strength $strength",
            explain = { found?.let { "Its strength is $it" } ?: "There is none" },
        ) {
            found = onWorld {
                aegis.at(keyOf(at))?.let {
                    AegisRules.strength(it, aegis.config.type(it.kind), System.currentTimeMillis())
                }
            }
            found?.let { abs(it - strength) < STRENGTH_TOLERANCE } == true
        }
    }

    /**
     * Expect an Aegis at [at], worn down if [worn]. Maturity doesn't count as wear.
     */
    fun expectAegis(at: Pos, worn: Boolean? = null) {
        var found: Aegis? = null
        eventually(
            "there is an Aegis at $at" + when (worn) {
                true -> ", worn down"
                false -> ", unworn"
                null -> ""
            },
            explain = { found?.let { "Its damage is ${it.damage}" } ?: "There is none" },
        ) {
            found = aegisAt(at)
            found != null && when (worn) {
                true -> found!!.damage > 0f
                false -> found!!.damage == 0f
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

private const val HOUR_MILLIS = 3_600_000f

// Strength a young Aegis gains while a scenario runs
private const val STRENGTH_TOLERANCE = 0.5f
