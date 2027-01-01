package net.civhorizons.horizons.groups

import com.hypixel.hytale.server.core.HytaleServer
import net.civhorizons.horizons.groups.GroupScenarioValues.INVITE_PENDING
import net.civhorizons.horizons.groups.GroupScenarioValues.INVITE_RECEIVED
import net.civhorizons.horizons.groups.GroupScenarioValues.INVITE_WAIT
import net.civhorizons.horizons.groups.event.PlayerJoinGroupEvent
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Inviting players to a group, and accepting, declining and revoking invites.
 */
@Scenarios
class GroupInviteScenarios : ScenarioSuite {

    @Scenario
    fun `an owner invites a player, who is told and accepts from the Groups menu`() = scenario {
        val owner = puppet("Owner")
        val invitee = puppet("Invitee", near = owner)
        val group = owner.createGroup("Club")

        owner.openGroup(group)
        owner.click("#InviteButton")
        val invitePage = owner.expectPage("GroupInvitePage")
        owner.click(invitePage.selectorFor(invitee.uuid.toString(), "#PlayerList["))
        owner.expectPage("GroupDetailPage")
        invitee.expectNotification(INVITE_RECEIVED)

        invitee.command("groups")
        val home = invitee.expectPage("GroupsHomePage")
        invitee.click(home.selectorFor(group.uuid.toString(), "#SidebarInviteList[", "#AcceptButton"))
        expectMember(group, invitee, Group.DEFAULT_MEMBER_ROLE)
    }

    @Scenario
    fun `creating a group and accepting an invite each fire one join event, with no group locked`() = scenario {
        val owner = puppet("Owner")
        val invitee = puppet("Invitee", near = owner)
        val joins = CopyOnWriteArrayList<Triple<UUID, UUID, Boolean>>()
        val registration = HytaleServer.get().eventBus.registerGlobal(PlayerJoinGroupEvent::class.java) {
            joins += Triple(it.player, it.group.uuid, Thread.holdsLock(it.group.topLevel))
        }
        onCleanUp { registration?.unregister() }

        val group = owner.createGroup("Club")
        owner.invite(group, invitee)
        action("${invitee.name} accepts") { groups.acceptInvite(invitee.playerRef, group.uuid) }
        expect("each joined once") {
            val ours = joins.filter { it.second == group.uuid }
            val expected = listOf(owner, invitee).map { Triple(it.uuid, group.uuid, false) }
            if (ours != expected) fail("Fired: $ours")
        }
    }

    @Scenario
    fun `an invited player declines and doesn't join`() = scenario {
        val owner = puppet("Owner")
        val invitee = puppet("Invitee", near = owner)
        val group = owner.createGroup("Club")
        owner.invite(group, invitee)

        invitee.command("groups")
        val home = invitee.expectPage("GroupsHomePage")
        invitee.click(home.selectorFor(group.uuid.toString(), "#SidebarInviteList[", "#DeclineButton"))

        eventually("${invitee.name}'s invite is gone", explain = { "It is still pending" }) {
            invitee.uuid !in current(group).invites
        }
        expectNotMember(group, invitee)
    }

    @Scenario
    fun `a revoked invite can't be accepted`() = scenario {
        val owner = puppet("Owner")
        val invitee = puppet("Invitee", near = owner)
        val group = owner.createGroup("Club")
        owner.invite(group, invitee)

        val detail = owner.openGroup(group)
        owner.click(detail.selectorFor(invitee.uuid.toString(), "#InviteList[", "#RevokeButton"))
        eventually("${invitee.name}'s invite is revoked", explain = { "It is still pending" }) {
            invitee.uuid !in current(group).invites
        }

        invitee.command("groups")
        val home = invitee.expectPage("GroupsHomePage")
        expect("${invitee.name} has no invite to accept") {
            val accept = home.boundTo(group.uuid.toString()).filter { it.endsWith("#AcceptButton") }
            if (accept.isNotEmpty()) fail("It can still click $accept")
        }
        expect("accepting anyway fails") {
            val result = groups.acceptInvite(invitee.playerRef, group.uuid)
            if (result != GroupActionResult.Error.NOT_INVITED) fail("It returned $result")
        }
        expectNotMember(group, invitee)
    }

    @Scenario
    fun `joining a group closes the invites to its subgroups`() = scenario {
        val owner = puppet("Owner")
        val invitee = puppet("Invitee", near = owner)
        val group = owner.createGroup("Club")
        val vault = owner.createSubgroup(group, "Vault")
        owner.invite(vault, invitee)
        owner.invite(group, invitee)

        invitee.command("groups")
        val home = invitee.expectPage("GroupsHomePage")
        invitee.click(home.selectorFor(group.uuid.toString(), "#SidebarInviteList[", "#AcceptButton"))
        expectMember(group, invitee, Group.DEFAULT_MEMBER_ROLE)

        eventually("${invitee.name}'s invite to ${vault.path} is closed", explain = { "It is still pending" }) {
            invitee.uuid !in current(vault).invites
        }
        invitee.command("groups")
        val after = invitee.expectPage("GroupsHomePage")
        expect("${invitee.name} has no invite to ${vault.path} to accept") {
            val accept = after.boundTo(vault.uuid.toString()).filter { it.endsWith("#AcceptButton") }
            if (accept.isNotEmpty()) fail("It can still click $accept")
        }
    }

    @Scenario
    fun `a player with a pending invite is told when they join`() = scenario {
        val owner = puppet("Owner")
        val invitee = puppet("Invitee", near = owner)
        val group = owner.createGroup("Club")
        owner.invite(group, invitee)

        invitee.rejoin()
        invitee.expectNotification(INVITE_PENDING, within = INVITE_WAIT)
    }
}
