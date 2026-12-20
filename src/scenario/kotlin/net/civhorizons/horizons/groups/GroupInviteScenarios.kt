package net.civhorizons.horizons.groups

import net.civhorizons.horizons.groups.GroupScenarioValues.INVITE_PENDING
import net.civhorizons.horizons.groups.GroupScenarioValues.INVITE_RECEIVED
import net.civhorizons.horizons.groups.GroupScenarioValues.INVITE_WAIT
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * Inviting players to a group, and accepting, declining and revoking invites.
 */
class GroupInviteScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("an owner invites a player, who is told and accepts from the Groups menu") {
            val owner = puppet("Owner")
            val invitee = puppet("Invitee", 2, 1, 0)
            val group = createGroup("Club", owner)

            openGroup(owner, group)
            click(owner, "#InviteButton")
            val invitePage = expectPage(owner, "GroupInvitePage")
            click(owner, invitePage.selectorFor(invitee.uuid.toString(), "#PlayerList["))
            expectPage(owner, "GroupDetailPage")
            expectChat(invitee, INVITE_RECEIVED)

            command(invitee, "groups")
            val home = expectPage(invitee, "GroupsHomePage")
            click(invitee, home.selectorFor(group.uuid.toString(), "#SidebarInviteList[", "#AcceptButton"))
            expectMember(group, invitee, Group.DEFAULT_MEMBER_ROLE)
        },

        scenario("an invited player declines and doesn't join") {
            val owner = puppet("Owner")
            val invitee = puppet("Invitee", 2, 1, 0)
            val group = createGroup("Club", owner)
            invite(owner, group, invitee)

            command(invitee, "groups")
            val home = expectPage(invitee, "GroupsHomePage")
            click(invitee, home.selectorFor(group.uuid.toString(), "#SidebarInviteList[", "#DeclineButton"))

            eventually("${invitee.name}'s invite is gone", explain = { "It is still pending" }) {
                invitee.uuid !in current(group).invites
            }
            expectNotMember(group, invitee)
        },

        scenario("a revoked invite can't be accepted") {
            val owner = puppet("Owner")
            val invitee = puppet("Invitee", 2, 1, 0)
            val group = createGroup("Club", owner)
            invite(owner, group, invitee)

            val detail = openGroup(owner, group)
            click(owner, detail.selectorFor(invitee.uuid.toString(), "#InviteList[", "#RevokeButton"))
            eventually("${invitee.name}'s invite is revoked", explain = { "It is still pending" }) {
                invitee.uuid !in current(group).invites
            }

            command(invitee, "groups")
            val home = expectPage(invitee, "GroupsHomePage")
            expect("${invitee.name} has no invite to accept") {
                val accept = home.boundTo(group.uuid.toString()).filter { it.endsWith("#AcceptButton") }
                if (accept.isNotEmpty()) fail("It can still click $accept")
            }
            expect("accepting anyway fails") {
                val result = groups.acceptInvite(checkNotNull(invitee.playerRef), group.uuid)
                if (result != GroupActionResult.Error.NOT_INVITED) fail("It returned $result")
            }
            expectNotMember(group, invitee)
        },

        scenario("a player with a pending invite is told when they join") {
            val owner = puppet("Owner")
            val invitee = puppet("Invitee", 2, 1, 0)
            val group = createGroup("Club", owner)
            invite(owner, group, invitee)

            val back = rejoin(invitee)
            expectChat(back, INVITE_PENDING, within = INVITE_WAIT)
        },
    )
}
