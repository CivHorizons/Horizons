package net.civhorizons.horizons.groups

import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.Horizons
import net.civhorizons.puppet.player.Puppet
import net.civhorizons.puppet.scenario.ScenarioContext

/**
 * Scenario steps for groups.
 */
interface GroupSteps : ScenarioContext {

    val groups: GroupsAPI get() = Horizons.instance.groupsModule.api

    /**
     * [owner] creates a group, then invites each of [members]
     * The group is deleted when the scenario ends.
     *
     * This run's tag is appended to the group name, to prevent clashes
     *
     * @return the group as it is once everyone has joined
     */
    fun createGroup(name: String, owner: Puppet, vararg members: Puppet): Group {
        val joining = if (members.isEmpty()) "" else " with ${members.joinToString { it.name }}"

        return action("${owner.name} creates group $name$joining") {
            val ownerRef = owner.online()
            val created = checkNotNull(groups.createNewGroup(ownerRef, uniqueName(name))) {
                "${owner.name} couldn't create group $name"
            }

            onCleanUp {
                owner.playerRef?.let { groups.deleteGroup(it, created.uuid) }
            }

            for (member in members) {
                val memberRef = member.online()
                groups.invitePlayer(ownerRef, created.uuid, memberRef)
                groups.acceptInvite(memberRef, created.uuid)
            }

            // Read it again: the group returned by createNewGroup doesn't list the members who joined since
            checkNotNull(groups.getActiveGroup(created.uuid)) { "Group $name is gone" }
        }
    }

    private fun Puppet.online(): PlayerRef = checkNotNull(playerRef) { "$name isn't online" }
}
