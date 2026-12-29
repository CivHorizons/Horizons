package net.civhorizons.horizons.groups

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.model.CreateGroupResult
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupRole
import net.civhorizons.horizons.groups.model.Group.GroupRole.Permission
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.PageView
import net.civhorizons.puppet.scenario.ScenarioContext

/**
 * Scenario steps for groups.
 *
 * The setup steps change groups directly, through the groups service, as the menu would. The menu steps click through
 * it.
 */
@Suppress("TooManyFunctions")
interface GroupSteps : ScenarioContext {

    val groups: GroupsService get() = Horizons.instance.groupsModule.service

    /**
     * Create a group, then invite each of [members], who accept. The group is deleted when the scenario ends.
     *
     * This run's tag is appended to the group name, to prevent clashes. See [uniqueGroupName].
     *
     * @return the group as it is once everyone has joined
     */
    fun Actor.createGroup(name: String, vararg members: Actor): Group {
        val owner = this
        val joining = if (members.isEmpty()) "" else " with ${members.joinToString { it.name }}"

        return action("${owner.name} creates group $name$joining") {
            val result = groups.createNewGroup(owner.playerRef, uniqueGroupName(name))
            val created = checkNotNull((result as? CreateGroupResult.Created)?.group) {
                "${owner.name} couldn't create group $name: $result"
            }

            onCleanUp {
                owner.puppet.playerRef?.let { groups.deleteGroup(it, created.uuid) }
            }

            for (member in members) {
                groups.invitePlayer(owner.playerRef, created.uuid, member.playerRef)
                groups.acceptInvite(member.playerRef, created.uuid)
            }

            // Read it again: the group returned by createNewGroup doesn't list the members who joined since
            current(created)
        }
    }

    /**
     * Create a subgroup of [parent] called [name], then invite each of [members], who accept. It is deleted when
     * the scenario ends.
     *
     * @return the subgroup as it is once everyone has joined
     */
    fun Actor.createSubgroup(parent: Group, name: String, vararg members: Actor): Group {
        val owner = this
        val joining = if (members.isEmpty()) "" else " with ${members.joinToString { it.name }}"

        return action("${owner.name} creates subgroup ${parent.path}/$name$joining") {
            val result = groups.createSubgroup(owner.playerRef, parent.uuid, name)
            val created = checkNotNull((result as? CreateGroupResult.Created)?.group) {
                "${owner.name} couldn't create subgroup $name: $result"
            }

            onCleanUp {
                owner.puppet.playerRef?.let { groups.deleteGroup(it, created.uuid) }
            }

            for (member in members) {
                groups.invitePlayer(owner.playerRef, created.uuid, member.playerRef).succeeded()
                groups.acceptInvite(member.playerRef, created.uuid).succeeded()
            }
            current(created)
        }
    }

    /**
     * [name] with this run's tag appended, as a valid group name: letters and digits only.
     */
    fun uniqueGroupName(name: String): String =
        uniqueName(name).filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }

    /**
     * [group] as it is now.
     */
    fun current(group: Group): Group = checkNotNull(groups.getGroup(group.uuid)) { "Group ${group.name} is gone" }

    /**
     * The role of [group] called [name].
     */
    fun role(group: Group, name: String): GroupRole =
        checkNotNull(current(group).roles.find { it.name == name }) { "${group.name} has no role $name" }

    /**
     * Invite [target] to [group], without the menu.
     */
    fun Actor.invite(group: Group, target: Actor) = action("$name invites ${target.name} to ${group.name}") {
        groups.invitePlayer(playerRef, group.uuid, target.playerRef).succeeded()
    }

    /**
     * Give [target] the role [roleName] in [group], without the menu.
     */
    fun Actor.assignRole(group: Group, target: Actor, roleName: String) =
        action("$name makes ${target.name} $roleName of ${group.name}") {
            groups.setMemberRole(playerRef, group.uuid, target.uuid, role(group, roleName).uuid).succeeded()
        }

    /**
     * Grant or take away [permission] from [roleName] in [group], without the menu.
     */
    fun Actor.setPermission(group: Group, roleName: String, permission: Permission, granted: Boolean) =
        action("$name ${if (granted) "grants $permission to" else "takes $permission from"} $roleName") {
            val role = role(group, roleName)
            groups.setRolePermission(playerRef, group.uuid, role.uuid, permission, granted).succeeded()
        }

    /**
     * Remove [target] from [group], without the menu.
     */
    fun Actor.removeMember(group: Group, target: Actor) =
        action("$name removes ${target.name} from ${group.name}") {
            groups.removeMember(playerRef, group.uuid, target.uuid).succeeded()
        }

    /**
     * Delete [group], without the menu.
     */
    fun Actor.deleteGroup(group: Group) = action("$name deletes ${group.name}") {
        groups.deleteGroup(playerRef, group.uuid).succeeded()
    }

    /**
     * Open /groups, then [group] from the sidebar.
     */
    fun Actor.openGroup(group: Group): PageView {
        command("groups")
        val home = expectPage("GroupsHomePage")
        click(home.selectorFor(group.uuid.toString(), "#SidebarGroupList["))
        return expectPage("GroupDetailPage")
    }

    /**
     * Expect [actor] to be in [group], with the role [roleName] if given.
     */
    fun expectMember(group: Group, actor: Actor, roleName: String? = null) {
        var found = "not a member"
        eventually("${actor.name} is ${roleName ?: "a member"} of ${group.name}", explain = { "It is $found" }) {
            val current = current(group)
            found = current.roleOf(actor.uuid)?.name ?: "not a member"
            current.isMember(actor.uuid) && (roleName == null || found == roleName)
        }
    }

    fun expectNotMember(group: Group, actor: Actor) =
        eventually("${actor.name} isn't a member of ${group.name}", explain = { "It still is" }) {
            !current(group).isMember(actor.uuid)
        }

    private fun GroupActionResult.succeeded() {
        check(this == GroupActionResult.Success) { "It failed: $this" }
    }
}
