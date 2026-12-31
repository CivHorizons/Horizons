package net.civhorizons.horizons.moderation

import com.hypixel.hytale.server.core.permissions.PermissionsModule
import com.hypixel.hytale.server.core.permissions.provider.HytalePermissionsProvider.GROUP_ADMIN
import com.hypixel.hytale.server.core.universe.Universe
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.moderation.ModerationModule.Companion.GROUP_MODERATOR
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Penalty
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.PageView
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import kotlin.time.Duration.Companion.days

/**
 * Staff looking up, penalizing and unbanning players on the moderation page.
 *
 * Clicking fills in every field a button sends with the same value, so reasons, notes and days are equal here.
 * Records outlast a run, so these only look at what is newest on them.
 */
@Scenarios
class ModerationPageScenarios : ScenarioSuite {

    private val service get() = Horizons.instance.moderationModule.service

    @Scenario
    fun `only staff can open the moderation page, and not act on it once they no longer are`() = scenario {
        val staff = puppet("Staff")
        val player = puppet("Player")
        cleanUpAfter(player)
        staff.command("moderation")
        staff.expectNoPage()

        addToGroup(staff, GROUP_ADMIN)
        val page = staff.openModeration()
        page.pick(player)
        page.click("#PenalizeButton")
        page.pickCustom("Warning")

        val before = service.getRecord(player.uuid)
        action("${staff.name} is no longer an admin") {
            PermissionsModule.get().removeUserFromGroup(staff.uuid, GROUP_ADMIN)
        }
        page.click("#SubmitButton", "Spamming")
        page.expectTextContaining("#Status", "can't use the moderation page")
        expect("nothing is added to the record") {
            if (service.getRecord(player.uuid) != before) fail("The record changed")
        }
    }

    @Scenario
    fun `an admin bans a player for a standard offense, finds them offline and lifts the ban`() = scenario {
        val staff = puppet("Staff")
        val player = puppet("Player")
        cleanUpAfter(player)
        addToGroup(staff, GROUP_ADMIN)
        val (offense, index) = standardWeekBan()

        val page = staff.openModeration()
        page.pick(player)
        page.expectText("#Summary", "Not banned")
        page.click("#PenalizeButton")
        staff.expectPage("PenalizePage")
        page.choose(page.selectorFor("\"${offense.id}\"", "#OffenseList"))
        page.chooseTile("#PenaltyTiles", "$index")
        if (offense.scopes.size > 1) page.chooseTile("#ScopeTiles", BanScope.GAME.name)
        page.expectTextContaining("#OutcomeDetail", "will be disconnected")

        page.click("#SubmitButton", " ")
        page.expectText("#Status", "Write a reason first.")
        page.expectText("#ReasonRequired", "Required, up to 180 characters")
        page.click("#SubmitButton", "x".repeat(181))
        page.expectTextContaining("#Status", "That reason has 181 characters.")
        page.click("#SubmitButton", "Broke a rule")
        staff.expectPage("ModerationPage")
        page.expectTextContaining("#Status", "Banned ${player.name} from the game")
        eventually("${player.name} is removed", explain = { "${player.name} is still online" }) {
            Universe.get().getPlayer(player.uuid) == null
        }

        page.click("#SearchInput", player.name)
        page.expectText("#PlayerList[0]", "Banned (1)")
        // Still picked
        page.expectShown("#PlayerList[1] #Marker")
        page.expectText("#Summary", "Banned from the game")
        page.expectText("#EntryList[1] #Offense", offense.name)
        page.expectText("#EntryList[1] #Reason", "Broke a rule")
        page.expectText("#EntryList[1] #Notes", "Staff notes: Broke a rule")
        page.expectTextContaining("#EntryList[1] #Given", "by ${staff.name}. Ends")

        page.click("#EntryList[1] #LiftButton")
        page.expectText("#EntryList[1] #LiftHeadline", "${player.name} can join the game again at once")
        page.click("#EntryList[1] #LiftConfirmButton", "Wrong player")
        page.expectText("#Summary", "Not banned")
        page.expectTextContaining("#EntryList[1] #Lifted", "by ${staff.name}: Wrong player")
        page.expectShown("#EntryList[1] #LiftButton", shown = false)
        expect("${player.name} isn't banned") {
            if (service.getActiveBans(player.uuid).isNotEmpty()) fail("They are still banned")
        }
    }

    @Scenario
    fun `a custom ban replaces a shorter one, but can't be given if it adds nothing`() = scenario {
        val staff = puppet("Staff")
        val player = puppet("Player")
        cleanUpAfter(player)
        addToGroup(staff, GROUP_ADMIN)
        action("${player.name} is banned from Discord for 2 days") {
            val end = System.currentTimeMillis() + 2.days.inWholeMilliseconds
            service.ban(player.uuid, player.name, BanScope.DISCORD, "Spamming", staff.uuid, end)
        }

        val page = staff.openModeration()
        page.pick(player)
        page.expectText("#Summary", "Banned from Discord")
        page.click("#PenalizeButton")
        page.pickCustom("Ban")
        page.chooseTile("#LengthTiles", "DAY")
        page.chooseTile("#ScopeTiles", "DISCORD")
        page.expectText("#OutcomeHeadline", "This would add nothing")

        page.chooseTile("#LengthTiles", "OTHER")
        page.click("#SubmitButton", "soon")
        page.expectTextContaining("#Status", "whole number of days")
        page.click("#SubmitButton", "3")
        staff.expectPage("ModerationPage")
        page.expectText("#EntryList[1] #Type", "Ban, 3 days")
        page.click("#EntryList[1] #LiftButton")
        page.expectTextContaining("#EntryList[1] #LiftReplaced", "\"Ban, 2 days\"")
    }

    @Scenario
    fun `an admin can't penalize themselves, and is offered to look up a name nobody has`() = scenario {
        val staff = puppet("Staff")
        addToGroup(staff, GROUP_ADMIN)

        val page = staff.openModeration()
        page.pick(staff)
        page.expectText("#MainTitle", staff.name)
        page.expectShown("#PenalizeButton", shown = false)

        page.click("#SearchInput", "Nobody Has This Name")
        page.expectText("#LookupMessage", "No known player matches \"Nobody Has This Name\".")
        page.expectText("#PlayerList[0] #Name", "Look up Nobody Has This Name")
    }

    @Scenario
    fun `a moderator gives standard penalties short of permanent, and lifts only their own bans`() = scenario {
        val staff = puppet("Staff")
        val player = puppet("Player")
        cleanUpAfter(player)
        addToGroup(staff, GROUP_MODERATOR)
        val offense = service.offenses.values.first {
            Penalty.Warning in it.penalties && Penalty.PermanentBan in it.penalties
        }
        action("an admin bans ${player.name} from Discord") {
            service.ban(player.uuid, player.name, BanScope.DISCORD, "Spamming", issuer = null)
        }

        val page = staff.openModeration()
        page.pick(player)
        page.expectText("#Summary", "Banned from Discord")
        page.expectShown("#EntryList[1] #LiftButton", shown = false)

        page.click("#PenalizeButton")
        staff.expectPage("PenalizePage")
        page.expectShown("#CustomOffense", shown = false)
        page.choose(page.selectorFor("\"${offense.id}\"", "#OffenseList"))
        page.chooseTile("#PenaltyTiles", "${offense.penalties.indexOf(Penalty.PermanentBan)}")
        page.expectText("#OutcomeHeadline", "Only admins can give this penalty.")
        page.chooseTile("#PenaltyTiles", "${offense.penalties.indexOf(Penalty.Warning)}")
        page.click("#SubmitButton", "Be nice")
        staff.expectPage("ModerationPage")
        page.expectTextContaining("#Status", "Gave ${player.name} a warning")
        page.expectText("#EntryList[3] #Confirmed", "The player hasn't confirmed it yet.")

        action("${staff.name} bans ${player.name} from the game") {
            val end = System.currentTimeMillis() + 2.days.inWholeMilliseconds
            service.ban(player.uuid, player.name, BanScope.GAME, "Cheating", staff.uuid, end)
        }
        page.pick(player)
        page.expectText("#Summary", "Banned from the game and Discord")
        page.expectShown("#EntryList[1] #LiftButton", shown = false)
        page.click("#EntryList[2] #LiftButton")
        page.expectText("#EntryList[2] #LiftHeadline", "${player.name} can join the game again at once")
        page.click("#EntryList[2] #LiftConfirmButton", "Wrong player")
        page.expectText("#Summary", "Banned from Discord")
    }

    @Scenario
    fun `a moderator can replace an admin's ban, but not lift their own after that`() = scenario {
        val staff = puppet("Staff")
        val player = puppet("Player")
        cleanUpAfter(player)
        addToGroup(staff, GROUP_MODERATOR)
        action("an admin bans ${player.name} from Discord for 2 days") {
            val end = System.currentTimeMillis() + 2.days.inWholeMilliseconds
            service.ban(player.uuid, player.name, BanScope.DISCORD, "Spamming", issuer = null, expiresAt = end)
        }
        val both = service.offenses.values.first {
            Penalty.TemporaryBan(7.days) in it.penalties && BanScope.GAME_AND_DISCORD in it.scopes
        }

        val page = staff.openModeration()
        page.pick(player)
        page.expectText("#Summary", "Banned from Discord")
        page.click("#PenalizeButton")
        staff.expectPage("PenalizePage")
        page.choose(page.selectorFor("\"${both.id}\"", "#OffenseList"))
        page.chooseTile("#PenaltyTiles", "${both.penalties.indexOf(Penalty.TemporaryBan(7.days))}")
        if (both.scopes.size > 1) page.chooseTile("#ScopeTiles", BanScope.GAME_AND_DISCORD.name)
        page.expectTextContaining("#OutcomeNote", "You can't lift it yourself")
        page.click("#SubmitButton", "Broke a rule")
        staff.expectPage("ModerationPage")
        page.expectText("#EntryList[1] #Type", "Ban, 7 days")
        page.expectShown("#EntryList[1] #LiftButton", shown = false)
    }

    @Scenario
    fun `a moderator can't penalize staff`() = scenario {
        val staff = puppet("Staff")
        val other = puppet("Player")
        cleanUpAfter(other)
        addToGroup(staff, GROUP_MODERATOR)

        val page = staff.openModeration()
        page.pick(other)
        page.expectShown("#PenalizeButton")
        page.click("#PenalizeButton")
        staff.expectPage("PenalizePage")
        val offense = service.offenses.values.first { Penalty.Warning in it.penalties }
        page.choose(page.selectorFor("\"${offense.id}\"", "#OffenseList"))
        page.chooseTile("#PenaltyTiles", "${offense.penalties.indexOf(Penalty.Warning)}")

        addToGroup(other, GROUP_MODERATOR)
        page.click("#SubmitButton", "Be nice")
        page.expectText("#Status", "Only admins can penalize staff.")
        page.click("#CancelButton")
        staff.expectPage("ModerationPage")
        page.expectText("#MainTitle", other.name)
        page.expectShown("#PenalizeButton", shown = false)
    }

    private fun Actor.openModeration(): PageView {
        command("moderation")
        return expectPage("ModerationPage")
    }

    /**
     * A standard offense with a 7 day ban from the game, and the position of that penalty.
     */
    private fun standardWeekBan(): Pair<Offense, Int> {
        val week = Penalty.TemporaryBan(7.days)
        val offense = service.offenses.values.first { week in it.penalties && BanScope.GAME in it.scopes }
        return offense to offense.penalties.indexOf(week)
    }

    private fun HorizonsScenarioContext.addToGroup(player: Actor, group: String) {
        // Puppets keep the same id between runs
        onCleanUp { PermissionsModule.get().removeUserFromGroup(player.uuid, group) }
        action("${player.name} is in $group") { PermissionsModule.get().addUserToGroup(player.uuid, group) }
    }

    private fun HorizonsScenarioContext.cleanUpAfter(player: Actor) = onCleanUp {
        service.getActiveBans(player.uuid).forEach { service.unban(player.uuid, it.id, by = null) }
        service.getRecord(player.uuid).unconfirmedWarnings().forEach { service.confirm(player.uuid, it.id) }
    }
}

private fun PageView.pick(player: Actor) = choose(selectorFor(player.uuid.toString(), "#PlayerList"))

/**
 * Click a row or tile and wait until it's marked, as the server ignores clicks while an update is on its way.
 */
private fun PageView.choose(selector: String, button: String = selector) {
    click(button)
    expectShown("$selector #Marker")
}

/**
 * Pick the tile with [target] in the tiles at [tiles].
 */
private fun PageView.chooseTile(tiles: String, target: String) =
    selectorFor("\"$target\"", tiles).let { choose(it.removeSuffix(" #Button"), button = it) }

private fun PageView.pickCustom(kind: String) {
    expectClickable("#CustomOffense[0]")
    choose("#CustomOffense[0]")
    chooseTile("#PenaltyTiles", kind)
}
