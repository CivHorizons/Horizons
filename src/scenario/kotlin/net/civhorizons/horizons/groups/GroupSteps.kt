package net.civhorizons.horizons.groups

import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.groups.Group.GroupRole
import net.civhorizons.horizons.groups.Group.GroupRole.Permission
import net.civhorizons.puppet.player.Puppet
import net.civhorizons.puppet.player.PuppetPage
import net.civhorizons.puppet.scenario.ScenarioContext

/**
 * Scenario steps for groups.
 *
 * The setup steps change groups directly, through the groups API, as the menu would. The menu steps click through it.
 */
@Suppress("TooManyFunctions")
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
            current(created)
        }
    }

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
     * [by] invites [target] to [group], without the menu.
     */
    fun invite(by: Puppet, group: Group, target: Puppet) =
        action("${by.name} invites ${target.name} to ${group.name}") {
            groups.invitePlayer(by.online(), group.uuid, target.online()).succeeded()
        }

    /**
     * [by] gives [target] the role [roleName] in [group], without the menu.
     */
    fun assignRole(by: Puppet, group: Group, target: Puppet, roleName: String) =
        action("${by.name} makes ${target.name} $roleName of ${group.name}") {
            groups.setMemberRole(by.online(), group.uuid, target.uuid, role(group, roleName).uuid).succeeded()
        }

    /**
     * [by] grants or takes away [permission] from [roleName] in [group], without the menu.
     */
    fun setPermission(by: Puppet, group: Group, roleName: String, permission: Permission, granted: Boolean) =
        action("${by.name} ${if (granted) "grants $permission to" else "takes $permission from"} $roleName") {
            val role = role(group, roleName)
            groups.setRolePermission(by.online(), group.uuid, role.uuid, permission, granted).succeeded()
        }

    /**
     * [by] removes [target] from [group], without the menu.
     */
    fun removeMember(by: Puppet, group: Group, target: Puppet) =
        action("${by.name} removes ${target.name} from ${group.name}") {
            groups.removeMember(by.online(), group.uuid, target.uuid).succeeded()
        }

    /**
     * [by] deletes [group], without the menu.
     */
    fun deleteGroup(by: Puppet, group: Group) = action("${by.name} deletes ${group.name}") {
        groups.deleteGroup(by.online(), group.uuid).succeeded()
    }

    /**
     * [puppet] opens /groups, then [group] from the sidebar.
     */
    fun openGroup(puppet: Puppet, group: Group): PuppetPage {
        command(puppet, "groups")
        val home = expectPage(puppet, "GroupsHomePage")
        click(puppet, home.selectorFor(group.uuid.toString(), "#SidebarGroupList["))
        return expectPage(puppet, "GroupDetailPage")
    }

    /**
     * Expect [puppet] to be in [group], with the role [roleName] if given.
     */
    fun expectMember(group: Group, puppet: Puppet, roleName: String? = null) {
        var found = "not a member"
        eventually("${puppet.name} is ${roleName ?: "a member"} of ${group.name}", explain = { "It is $found" }) {
            val current = current(group)
            found = current.roleOf(puppet.uuid)?.name ?: "not a member"
            current.isMember(puppet.uuid) && (roleName == null || found == roleName)
        }
    }

    fun expectNotMember(group: Group, puppet: Puppet) =
        eventually("${puppet.name} isn't a member of ${group.name}", explain = { "It still is" }) {
            !current(group).isMember(puppet.uuid)
        }

    /**
     * The selector on this page bound to [id], such as a group's or player's UUID, that starts with [prefix] and
     * ends with [suffix].
     */
    fun PuppetPage.selectorFor(id: String, prefix: String = "", suffix: String = ""): String =
        boundTo(id).firstOrNull { it.startsWith(prefix) && it.endsWith(suffix) }
            ?: fail("Nothing on $key starting $prefix and ending $suffix is bound to $id. Bound: ${bindings.keys}")

    /**
     * Wait until [puppet]'s page binds something to [id] that starts with [prefix] and ends with [suffix], as a page
     * does once it has been rebuilt with it.
     *
     * @return its selector
     */
    fun awaitBound(puppet: Puppet, id: String, prefix: String = "", suffix: String = ""): String {
        var found: String? = null
        eventually("${puppet.name}'s page has $prefix...$suffix for $id", explain = {
            "Bound: ${puppet.page?.bindings?.keys}"
        }) {
            found = puppet.page?.boundTo(id)?.firstOrNull { it.startsWith(prefix) && it.endsWith(suffix) }
            found != null
        }
        return checkNotNull(found)
    }

    /**
     * Expect the element at [selector] on [puppet]'s page to be shown, or hidden.
     */
    fun expectShown(puppet: Puppet, selector: String, shown: Boolean = true) =
        expect("${puppet.name} ${if (shown) "sees" else "doesn't see"} $selector") {
            val page = puppet.page ?: fail("${puppet.name} has no page open")
            if (page.isVisible(selector) != shown) fail("It is ${if (shown) "hidden" else "shown"}")
        }

    private fun GroupActionResult.succeeded() {
        check(this == GroupActionResult.Success) { "It failed: $this" }
    }

    private fun Puppet.online(): PlayerRef = checkNotNull(playerRef) { "$name isn't online" }
}
