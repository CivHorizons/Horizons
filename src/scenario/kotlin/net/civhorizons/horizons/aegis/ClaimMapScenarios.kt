package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.aegis.AegisScenarioValues.CITADEL
import net.civhorizons.horizons.aegis.AegisScenarioValues.CLAIMANT_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.CLAIMED
import net.civhorizons.horizons.aegis.AegisScenarioValues.FRONTIER
import net.civhorizons.horizons.aegis.AegisScenarioValues.FRONTIER_BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.seconds

/**
 * Frontier and Citadel fields on the map: colored and named for the group's members, and nobody else.
 *
 * A stranger in the same world shows what the land looks like without color.
 */
@Scenarios
class ClaimMapScenarios : ScenarioSuite {

    @Scenario(ownWorld = true)
    fun `a Frontier's field is colored on its members' maps, exactly to its edge`() = scenario {
        val map = recordMaps()
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", CLAIMANT_SPOT)
        expectColored(map, owner, stranger, CLAIMED, false)

        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, owner.createGroup("Claim"))
        listOf(CLAIMED, LAST_EAST, LAST_WEST).forEach { expectColored(map, owner, stranger, it, true) }
        listOf(PAST_EAST, PAST_WEST).forEach { expectColored(map, owner, stranger, it, false) }
    }

    @Scenario(ownWorld = true)
    fun `the color goes when the field does, and comes back with it`() = scenario {
        val map = recordMaps()
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", CLAIMANT_SPOT)
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, owner.createGroup("Claim"))
        expectColored(map, owner, stranger, CLAIMED, true)

        setAegisStrength(FRONTIER_BLOCK, 0f)
        expectColored(map, owner, stranger, CLAIMED, false)
        setAegisStrength(FRONTIER_BLOCK, 1f)
        expectColored(map, owner, stranger, CLAIMED, true)
    }

    @Scenario(ownWorld = true)
    fun `a player removed from the group loses the color`() = scenario {
        val map = recordMaps()
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val stranger = puppet("Stranger", CLAIMANT_SPOT)
        val group = owner.createGroup("Claim", member)
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        expectColored(map, member, stranger, CLAIMED, true)

        owner.removeMember(group, member)
        expectColored(map, member, stranger, CLAIMED, false)
        expectColored(map, owner, stranger, CLAIMED, true)
    }

    @Scenario(ownWorld = true)
    fun `a second field that meets the first joins it, without a line between them`() = scenario {
        val map = recordMaps()
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", CLAIMANT_SPOT)
        val group = owner.createGroup("Claim")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, group)
        expectColored(map, owner, stranger, LAST_EAST, true)
        expectColored(map, owner, stranger, PAST_EAST, false)
        val edge = at(LAST_EAST)
        val line = map.color(owner.puppet.uuid, edge.x, edge.z)

        owner.placeReinforcedAegis(FRONTIER, SECOND_BLOCK, group)
        expectColored(map, owner, stranger, PAST_EAST, true)
        expect("The line at the first field's edge is gone") {
            map.color(owner.puppet.uuid, edge.x, edge.z) != line
        }
        expectColored(map, owner, stranger, LAST_EAST, true)
    }

    @Scenario(ownWorld = true)
    fun `a subgroup's Citadel is taken out of its parent's Frontier`() = scenario {
        val map = recordMaps()
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", CLAIMANT_SPOT)
        val top = owner.createGroup("Claim")
        val keep = owner.createSubgroup(top, "Keep")
        fun color(at: Pos) = at(at).let { map.color(owner.puppet.uuid, it.x, it.z) }

        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, top)
        expectColored(map, owner, stranger, LAST_NORTH, true)
        expectColored(map, owner, stranger, ON_EDGE, true)
        val line = color(ON_EDGE)
        expect("The Frontier has a line at its edge") { color(LAST_NORTH) == line && color(BY_NORTH) != line }

        owner.teleport(BESIDE_CITADEL)
        owner.placeReinforcedAegis(CITADEL, CITADEL_BLOCK, keep)
        expectColored(map, owner, stranger, PAST_EAST, true)
        expect("The Frontier's line is gone where the Citadel is, and stays elsewhere") {
            color(ON_EDGE) != line && color(LAST_NORTH) == line
        }
    }

    @Scenario(ownWorld = true)
    fun `a field is named on its members' maps, and the name follows the group when it moves`() = scenario {
        val map = recordMaps()
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", CLAIMANT_SPOT)
        val top = owner.createGroup("Claim")
        val keep = owner.createSubgroup(top, "Keep")
        val doors = owner.createSubgroup(top, "Doors")
        owner.placeReinforcedAegis(FRONTIER, FRONTIER_BLOCK, doors)
        expectColored(map, owner, stranger, CLAIMED, true)

        val whites = { "${map.whitePixels(owner.puppet.uuid).size} white pixels" }
        var before = emptySet<Pair<Long, Int>>()
        eventually("The name is on ${owner.name}'s map", MAP_WAIT, whites) {
            before = map.whitePixels(owner.puppet.uuid)
            before.isNotEmpty()
        }
        expect("No name is on ${stranger.name}'s map") { map.whitePixels(stranger.puppet.uuid).isEmpty() }

        action("${owner.name} moves Doors below Keep") {
            check(groups.moveGroup(owner.playerRef, doors.uuid, keep.uuid) == GroupActionResult.Success)
        }
        eventually("The name changes on ${owner.name}'s map", MAP_WAIT, whites) {
            map.whitePixels(owner.puppet.uuid).let { it.isNotEmpty() && it != before }
        }
    }

    private fun HorizonsScenarioContext.recordMaps() = MapPictures().also { onCleanUp(it::stop) }

    private fun HorizonsScenarioContext.expectColored(
        map: MapPictures,
        viewer: Actor,
        stranger: Actor,
        at: Pos,
        colored: Boolean,
    ) {
        val block = at(at)
        var seen: Int? = null
        var plain: Int? = null
        eventually(
            "$at is ${if (colored) "colored" else "plain"} on ${viewer.name}'s map",
            MAP_WAIT,
            { "It is $seen, and $plain on a stranger's" },
        ) {
            seen = map.color(viewer.puppet.uuid, block.x, block.z)
            plain = map.color(stranger.puppet.uuid, block.x, block.z)
            seen != null && plain != null && (seen != plain) == colored
        }
    }

    private companion object {
        // The map is drawn in the background, a few chunks at a time
        val MAP_WAIT = 15.seconds

        // The field reaches 64 blocks each way
        val LAST_EAST = pos(64, 1, 0)
        val SECOND_BLOCK = pos(3, 1, 0)

        // A Citadel here reaches 16 blocks each way, over the Frontier's edge. The spots are clear of any names.
        val CITADEL_BLOCK = pos(60, 1, 0)
        val BESIDE_CITADEL = pos(58, 1, -3)
        val ON_EDGE = pos(64, 1, 10)
        val LAST_NORTH = pos(30, 1, -64)
        val BY_NORTH = pos(30, 1, -63)
        val PAST_EAST = pos(65, 1, 0)
        val LAST_WEST = pos(-64, 1, 0)
        val PAST_WEST = pos(-65, 1, 0)
    }
}
