package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.HATCHET
import net.civhorizons.horizons.ScenarioItems.PICKAXE
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.aegis.AegisScenarioValues.FRONTIER
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.FORTIFIED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_THROUGH
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BYPASS_OFF
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_FORTIFY
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.MODE_REINFORCE
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.NEXT_BLOCK
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.RECENTLY_HIT
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.surveillance.SurveillanceScenarioValues.SENTRY
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.seconds

/**
 * Breaking reinforced blocks, by hand, with bypass and by explosion.
 *
 * The block under test is at [BLOCK]. Its owner stands behind it, at [OWNER_SPOT], and strangers next to them.
 */
@Suppress("TooManyFunctions")
@Scenarios
class ReinforcementBreakScenarios : ScenarioSuite {

    @Scenario
    fun `a stranger's hit damages the reinforcement, not the block`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        val broke = stranger.hit(BLOCK)
        expect("the hit didn't break the block") { if (broke) fail("It broke") }
        expectBlock(BLOCK, STONE)
        expectDamaged(BLOCK)
    }

    @Scenario
    fun `a stranger breaks through a Basic reinforcement after enough hits`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        val hits = stranger.hitUntilBroken(BLOCK)
        stranger.expectNotification(BREAK_THROUGH)
        expectBlock(BLOCK, null)
        expectNotReinforced(BLOCK)
        expect("it took more than one hit") { if (hits <= 1) fail("It took $hits") }
    }

    @Scenario(ownWorld = true)
    fun `a Frontier or a Sentry barely gives to bare hands, but does to a hatchet`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")

        owner.placeReinforcedAegis(FRONTIER, BLOCK, group)
        owner.placeReinforced(SENTRY, NEXT_BLOCK, group)
        for ((itemId, at) in listOf(FRONTIER to BLOCK, SENTRY to NEXT_BLOCK)) {
            stranger.clearInventory()
            stranger.hit(at)
            val byHand = checkNotNull(reinforcementAt(at)).let { it.maxHealth - it.health }
            stranger.hold(HATCHET)
            stranger.hit(at)
            val byHatchet = checkNotNull(reinforcementAt(at)).let { it.maxHealth - it.health } - byHand
            expect("a hatchet does several times more to $itemId") {
                if (byHand <= 0f || byHatchet < byHand * 5) fail("It did $byHatchet, and a hand $byHand")
            }
        }
    }

    @Scenario
    fun `a bypassing member breaks their block at once and gets the material back`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        owner.clearInventory()

        owner.breakBlock(BLOCK)
        expectBlock(BLOCK, null)
        expectNotReinforced(BLOCK)
        owner.expectCarrying(BASIC, 1)
    }

    @Scenario
    fun `with bypass off, a member has to break through like anyone else`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        owner.command("rb")
        owner.expectChat(BYPASS_OFF)

        owner.breakBlock(BLOCK)
        owner.expectNotification(BREAK_REINFORCED)
        expectBlock(BLOCK, STONE)

        owner.hold(PICKAXE)
        owner.hit(BLOCK)
        expectDamaged(BLOCK)
    }

    @Scenario
    fun `an explosion damages the reinforcement and shields the block behind it`() = scenario {
        val owner = puppet("Owner", pos(-6, 1, -6))
        val group = owner.createGroup("Keep")
        val behind = BLOCK.offset(dz = 1)
        val exposed = pos(-2, 1, -2)
        owner.placeReinforced(STONE, BLOCK, group)
        owner.place(STONE, behind)
        owner.place(STONE, exposed)

        explode(BLOCK.offset(dz = -2), radius = 4, power = 10f)

        expectBlock(exposed, null)
        expectBlock(BLOCK, STONE)
        expectBlock(behind, STONE)
        expectDamaged(BLOCK)
        expectCracks(BLOCK)
    }

    @Scenario
    fun `the cracks on a damaged reinforcement don't fade`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        repeat(3) { stranger.hit(BLOCK) }
        expectCracks(BLOCK)

        // Vanilla starts healing a block 5 seconds after its last hit
        pause(10.seconds)
        expectCracks(BLOCK)
    }

    @Scenario
    fun `a damaged chest keeps its cracks when it's opened`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(CHEST, BLOCK, group)

        stranger.hold(PICKAXE)
        repeat(3) { stranger.hit(BLOCK) }
        expectCracks(BLOCK)

        owner.use(BLOCK)
        pause(1.seconds)
        expectCracks(BLOCK)
    }

    @Scenario
    fun `topping up a damaged reinforcement clears its cracks`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        repeat(3) { stranger.hit(BLOCK) }
        expectCracks(BLOCK)

        endRepairDelay(BLOCK)
        owner.command("rr ${group.name}")
        owner.expectChat(MODE_REINFORCE)
        owner.hold(BASIC)
        owner.hit(BLOCK)
        expectDamaged(BLOCK, damaged = false)
        expectCracks(BLOCK, cracked = false)
    }

    @Scenario
    fun `a block that was just hit can't be topped up`() = scenario { refusesAfterHit(BASIC) }

    @Scenario
    fun `a block that was just hit can't be upgraded`() = scenario { refusesAfterHit(FORTIFIED) }

    private fun HorizonsScenarioContext.refusesAfterHit(material: String) {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        owner.clearInventory()
        owner.command("rr ${group.name}")
        owner.expectChat(MODE_REINFORCE)

        stranger.hold(PICKAXE)
        stranger.hit(BLOCK)

        owner.hold(material)
        owner.hit(BLOCK)
        owner.expectNotification(RECENTLY_HIT)
        owner.expectCarrying(material, 1)
        expectReinforced(BLOCK, group, BASIC)
        expectDamaged(BLOCK)
    }

    @Scenario
    fun `breaking a block that was just hit and placing it again doesn't repair it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        owner.clearInventory()

        stranger.hold(PICKAXE)
        stranger.hit(BLOCK)
        owner.breakBlock(BLOCK)
        expectBlock(BLOCK, null)

        owner.command("rf ${group.name} $BASIC")
        owner.expectChat(MODE_FORTIFY)
        val placed = owner.tryPlace(STONE, BLOCK)
        owner.expectNotification(RECENTLY_HIT)
        expect("the block wasn't placed") { if (placed) fail("It was") }
        owner.expectCarrying(BASIC, 1)

        endRepairDelay(BLOCK)
        owner.place(STONE, BLOCK)
        expectReinforced(BLOCK, group, BASIC)
    }

    @Scenario
    fun `a new block where one was just hit can't be reinforced by hand either`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)
        owner.clearInventory()

        stranger.hold(PICKAXE)
        stranger.hit(BLOCK)
        owner.breakBlock(BLOCK)
        owner.place(STONE, BLOCK)

        owner.command("rr ${group.name}")
        owner.expectChat(MODE_REINFORCE)
        owner.hold(FORTIFIED)
        owner.hit(BLOCK)
        owner.expectNotification(RECENTLY_HIT)
        owner.expectCarrying(FORTIFIED, 1)
        expectNotReinforced(BLOCK)
    }

    @Scenario
    fun `breaking a block gives the material back unless it is badly damaged`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.clearInventory()

        for ((left, refunded) in listOf(0.8f to 1, 0.7f to 0)) {
            owner.placeReinforced(STONE, BLOCK, group)
            wearReinforcement(BLOCK, left)
            owner.clearInventory()
            owner.breakBlock(BLOCK)
            expectNotReinforced(BLOCK)
            owner.expectCarrying(BASIC, refunded)
        }
    }

    @Scenario
    fun `swapping the material gives the old one back unless it is badly damaged`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.command("rr ${group.name}")
        owner.expectChat(MODE_REINFORCE)
        owner.place(STONE, BLOCK)

        for ((left, refunded) in listOf(0.8f to 1, 0.7f to 0)) {
            reinforce(BLOCK, group)
            wearReinforcement(BLOCK, left)
            owner.clearInventory()
            owner.hold(FORTIFIED)
            owner.hit(BLOCK)
            expectReinforced(BLOCK, group, FORTIFIED)
            owner.expectCarrying(BASIC, refunded)
        }
    }

    @Scenario
    fun `a bypassing member can mine their own damaged block`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val stranger = puppet("Stranger", near = owner)
        val group = owner.createGroup("Keep")
        owner.placeReinforced(STONE, BLOCK, group)

        stranger.hold(PICKAXE)
        stranger.hit(BLOCK)
        expectCracks(BLOCK)

        owner.hold(PICKAXE)
        owner.hitUntilBroken(BLOCK, maxHits = 20)
        expectBlock(BLOCK, null)
        expectNotReinforced(BLOCK)
    }
}
