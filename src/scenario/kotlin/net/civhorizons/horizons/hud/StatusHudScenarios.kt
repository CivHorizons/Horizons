package net.civhorizons.horizons.hud

import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.hud.model.HudStatus
import net.civhorizons.horizons.hud.model.HudStatus.Reinforcing
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.BASIC
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.Companion.REINFORCED
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * What the status HUD shows.
 */
@Scenarios
class StatusHudScenarios : ScenarioSuite {

    @Scenario
    fun `fortify mode shows the group and counts the material down as it's used`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.clearInventory()
        owner.give(BASIC, 1)

        owner.command("rf ${group.name} $BASIC")
        owner.expectHud(HudStatus(Reinforcing(Mode.FORTIFY, group.path, BASIC, 1)))
        removeWhenDone(BLOCK)
        owner.place(STONE, BLOCK)
        owner.expectHud(HudStatus(Reinforcing(Mode.FORTIFY, group.path, BASIC, 0)))

        owner.command("rf")
        owner.expectHud(HudStatus())
    }

    @Scenario
    fun `reinforce mode shows the material in hand`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.clearInventory()

        owner.command("rr ${group.name}")
        owner.expectHud(HudStatus(Reinforcing(Mode.REINFORCE, group.path)))
        owner.hold(REINFORCED, 5)
        owner.expectHud(HudStatus(Reinforcing(Mode.REINFORCE, group.path, REINFORCED, 5)))
        owner.hold(STONE)
        owner.expectHud(HudStatus(Reinforcing(Mode.REINFORCE, group.path)))
    }

    @Scenario
    fun `info mode, group chat and bypass off are shown`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")

        owner.command("ri")
        owner.command("c ${group.name}")
        owner.command("rb")
        owner.expectHud(HudStatus(Reinforcing(Mode.INFO), group.path, isBypassOff = true))

        owner.command("ri")
        owner.command("c")
        owner.command("rb")
        owner.expectHud(HudStatus())
    }

    @Scenario
    fun `a player removed from the group no longer sees its name`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Keep", member)
        member.clearInventory()

        member.command("rf ${group.name} $BASIC")
        member.command("c ${group.name}")
        member.expectHud(HudStatus(Reinforcing(Mode.FORTIFY, group.path, BASIC, 0), group.path))

        owner.removeMember(group, member)
        member.expectHud(HudStatus(Reinforcing(Mode.FORTIFY, null, BASIC, 0)))
    }

    @Scenario
    fun `the HUD is still there after changing worlds and reconnecting`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val group = owner.createGroup("Keep")
        owner.clearInventory()
        owner.give(BASIC, 3)
        owner.command("rf ${group.name} $BASIC")
        owner.command("c ${group.name}")
        owner.command("rb")
        val status = HudStatus(Reinforcing(Mode.FORTIFY, group.path, BASIC, 3), group.path, isBypassOff = true)
        owner.expectHud(status)

        val other = createWorld()
        owner.teleport(pos(0, 1, 0), other)
        owner.expectHud(status, other)

        owner.rejoin()
        owner.expectHud(status, other)
    }

    private companion object {
        val BLOCK = pos(0, 1, 0)
        val OWNER_SPOT = pos(-2, 1, -3)
    }
}
