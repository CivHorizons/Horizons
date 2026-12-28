package net.civhorizons.horizons.aegis

import com.hypixel.hytale.protocol.InteractionType
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.BUCKET
import net.civhorizons.horizons.ScenarioItems.WATER_BUCKET
import net.civhorizons.horizons.ScenarioItems.WATER_SOURCE
import net.civhorizons.horizons.aegis.AegisScenarioValues.BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.INSIDE
import net.civhorizons.horizons.aegis.AegisScenarioValues.OUTSIDE
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.PEDESTAL
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_PLACE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STRANGER_SPOT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Buckets in a Citadel's field, which stops strangers pouring water as it stops them placing blocks, and scooping it.
 *
 * Water isn't cleared away between scenarios, so each has a world of its own. The Citadel stands as in
 * [CitadelScenarios]. Water inside its field goes on the stone at [BASIN], into [INSIDE], and a player who works it
 * stands on another stone beside it.
 */
@Scenarios
class AegisBucketScenarios : ScenarioSuite {

    @Scenario(ownWorld = true)
    fun `a stranger can't pour water inside a Citadel's field and is told why`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseCitadel(owner)

        stranger.teleport(INSIDE_SPOT)
        stranger.hold(WATER_BUCKET)
        stranger.interact(InteractionType.Secondary, BASIN)
        expectFluid(INSIDE, null)
        stranger.expectHolding(WATER_BUCKET)
        stranger.expectChat(STOPPED_PLACE)
        expectAegis(BLOCK, worn = true)
    }

    @Scenario(ownWorld = true)
    fun `a stranger can't pour water into a Citadel's field from a block below it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseCitadel(owner)
        stranger.teleport(LEDGE.offset(dx = 2))
        stranger.place(STONE, LEDGE)

        stranger.hold(WATER_BUCKET)
        stranger.interact(InteractionType.Secondary, LEDGE)
        expectFluid(LEDGE.offset(dy = 1), null)
        stranger.expectHolding(WATER_BUCKET)
        stranger.expectChat(STOPPED_PLACE)
        expectAegis(BLOCK, worn = true)
    }

    @Scenario(ownWorld = true)
    fun `members pour water freely inside their Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        raiseCitadel(owner, member)

        member.teleport(INSIDE_SPOT)
        member.hold(WATER_BUCKET)
        member.interact(InteractionType.Secondary, BASIN)
        expectFluid(INSIDE, WATER_SOURCE)
        member.expectHolding(BUCKET)
        expectAegis(BLOCK, worn = false)
    }

    @Scenario(ownWorld = true)
    fun `a stranger pours water freely past the edge of a Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseCitadel(owner)

        stranger.hold(WATER_BUCKET)
        stranger.interact(InteractionType.Secondary, OUTSIDE.offset(dy = -1))
        expectFluid(OUTSIDE, WATER_SOURCE)
        stranger.expectHolding(BUCKET)
        expectAegis(BLOCK, worn = false)
    }

    @Scenario(ownWorld = true)
    fun `a stranger can't scoop water inside a Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseCitadel(owner)
        setFluid(INSIDE, WATER_SOURCE)

        stranger.teleport(INSIDE_SPOT)
        stranger.hold(BUCKET)
        stranger.lookAt(INSIDE)
        stranger.interact(InteractionType.Secondary, BASIN)
        stranger.expectHolding(BUCKET)
        expectFluid(INSIDE, WATER_SOURCE)
    }

    @Scenario(ownWorld = true)
    fun `members scoop water freely inside their Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        raiseCitadel(owner, member)
        setFluid(INSIDE, WATER_SOURCE)

        member.teleport(INSIDE_SPOT)
        member.hold(BUCKET)
        member.lookAt(INSIDE)
        member.interact(InteractionType.Secondary, BASIN)
        member.expectHolding(WATER_BUCKET)
        expectScooped()
        expectAegis(BLOCK, worn = false)
    }

    @Scenario(ownWorld = true)
    fun `a stranger scoops water freely past the edge of a Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", STRANGER_SPOT)
        raiseCitadel(owner)
        setFluid(OUTSIDE, WATER_SOURCE)

        stranger.hold(BUCKET)
        stranger.lookAt(OUTSIDE)
        stranger.interact(InteractionType.Secondary, OUTSIDE.offset(dy = -1))
        stranger.expectHolding(WATER_BUCKET)
        expectAegis(BLOCK, worn = false)
    }

    private fun HorizonsScenarioContext.raiseCitadel(owner: Actor, vararg members: Actor) {
        val group = owner.createGroup("Keep", *members)
        owner.place(STONE, PEDESTAL)
        owner.placeReinforcedAegis(CITADEL, BLOCK, group)
        owner.place(STONE, BASIN)
        owner.place(STONE, INSIDE_SPOT.offset(dy = -1))
    }

    // Water that had flowed out of the source may still be draining
    private fun HorizonsScenarioContext.expectScooped() =
        eventually("the source at $INSIDE is gone", explain = { "It is ${fluidAt(INSIDE)}" }) {
            fluidAt(INSIDE) != WATER_SOURCE
        }

    private companion object {
        val BASIN = INSIDE.offset(dy = -1)
        val INSIDE_SPOT = pos(5, 3, 3)

        // Below the field, with its top against it
        val LEDGE = pos(3, 1, -6)
    }
}
