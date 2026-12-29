package net.civhorizons.horizons.aegis

import com.hypixel.hytale.protocol.InteractionType
import net.civhorizons.horizons.ScenarioItems.HALF_STONE
import net.civhorizons.horizons.ScenarioItems.HAMMER
import net.civhorizons.horizons.ScenarioItems.NEXT_STONE
import net.civhorizons.horizons.ScenarioItems.WHOLE_HALF_STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.BLOCK
import net.civhorizons.horizons.aegis.AegisScenarioValues.INSIDE
import net.civhorizons.horizons.aegis.AegisScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.aegis.AegisScenarioValues.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.STOPPED_PLACE
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Changing the blocks already inside a Citadel's field. Filling a half block counts as building, and hammering doesn't.
 */
@Scenarios
class AegisChangeScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger can't fill a half block inside a Citadel's field and is told why`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.raiseCitadel()
        owner.place(HALF_STONE, INSIDE)

        stranger.hold(HALF_STONE, 2)
        stranger.interact(InteractionType.Secondary, INSIDE)
        stranger.expectNotification(STOPPED_PLACE)
        expectBlock(INSIDE, HALF_STONE)
        stranger.expectHolding(HALF_STONE, quantity = 2)
        expectAegis(BLOCK, worn = true)
    }

    @Scenario
    fun `members fill half blocks inside their Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        owner.raiseCitadel(member)
        owner.place(HALF_STONE, INSIDE)

        member.hold(HALF_STONE, 2)
        member.interact(InteractionType.Secondary, INSIDE)
        expectBlock(INSIDE, WHOLE_HALF_STONE)
        member.expectHolding(HALF_STONE, quantity = 1)
        expectAegis(BLOCK, worn = false)
    }

    @Scenario
    fun `a stranger can hammer a block inside a Citadel's field`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        owner.raiseCitadel()
        owner.place(STONE, INSIDE)

        stranger.hold(HAMMER)
        stranger.interact(InteractionType.Secondary, INSIDE)
        expectBlock(INSIDE, NEXT_STONE)
        stranger.expectNoNotification(STOPPED_PLACE)
        expectAegis(BLOCK, worn = false)
    }
}
