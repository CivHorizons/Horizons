package net.civhorizons.horizons.groups

import net.civhorizons.horizons.groups.Group.GroupRole.Permission
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import java.util.UUID

/**
 * Group roles and their permissions, and removing members.
 */
class GroupRoleScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("each default role sees only the buttons it may use") {
            val owner = puppet("Owner")
            val admin = puppet("Admin", 2, 1, 0)
            val member = puppet("Member", -2, 1, 0)
            val group = createGroup("Club", owner, admin, member)
            assignRole(owner, group, admin, Group.DEFAULT_ADMIN_ROLE)

            openGroup(owner, group)
            expectShown(owner, "#InviteButton")
            expectShown(owner, "#DeleteButton")
            expectShown(owner, "#RolesButton")

            openGroup(admin, group)
            expectShown(admin, "#InviteButton")
            expectShown(admin, "#DeleteButton", shown = false)
            expectShown(admin, "#RolesButton", shown = false)

            openGroup(member, group)
            expectShown(member, "#InviteButton", shown = false)
            expectShown(member, "#DeleteButton", shown = false)
            expectShown(member, "#RolesButton", shown = false)
        },

        scenario("an owner removes a member after confirming") {
            val owner = puppet("Owner")
            val member = puppet("Member", 2, 1, 0)
            val group = createGroup("Club", owner, member)

            val detail = openGroup(owner, group)
            click(owner, detail.selectorFor(member.uuid.toString(), "#MemberList[", "#RemoveButton"))
            expectPage(owner, "ConfirmPage")
            click(owner, "#ConfirmButton")
            expectPage(owner, "GroupDetailPage")

            expectNotMember(group, member)
        },

        scenario("an admin can't remove or re-role another admin or the owner") {
            val owner = puppet("Owner")
            val admin = puppet("Admin", 2, 1, 0)
            val otherAdmin = puppet("Admin2", -2, 1, 0)
            val member = puppet("Member", 0, 1, 2)
            val group = createGroup("Club", owner, admin, otherAdmin, member)
            assignRole(owner, group, admin, Group.DEFAULT_ADMIN_ROLE)
            assignRole(owner, group, otherAdmin, Group.DEFAULT_ADMIN_ROLE)

            val detail = openGroup(admin, group)
            expect("${admin.name} can remove and re-role only ${member.name}") {
                for (target in listOf(owner, otherAdmin)) {
                    val bound = detail.boundTo(target.uuid.toString())
                    if (bound.isNotEmpty()) fail("It can click $bound for ${target.name}")
                }
                val forMember = detail.boundTo(member.uuid.toString())
                val controls = listOf("#RemoveButton", "#RoleDropdown")
                if (!controls.all { control -> forMember.any { it.endsWith(control) } }) {
                    fail("It can't act on ${member.name} either: $forMember")
                }
            }
            expect("removing the other admin through the API is refused") {
                val result = groups.removeMember(checkNotNull(admin.playerRef), group.uuid, otherAdmin.uuid)
                if (result != GroupActionResult.Error.NO_PERMISSION) fail("It returned $result")
            }
            expectMember(group, otherAdmin, Group.DEFAULT_ADMIN_ROLE)
            expectMember(group, owner, Group.DEFAULT_OWNER_ROLE)
        },

        scenario("promoting a member to Admin lets them invite") {
            val owner = puppet("Owner")
            val member = puppet("Member", 2, 1, 0)
            val group = createGroup("Club", owner, member)

            val detail = openGroup(owner, group)
            val adminRole = role(group, Group.DEFAULT_ADMIN_ROLE)
            val dropdown = detail.selectorFor(member.uuid.toString(), "#MemberList[", "#RoleDropdown")
            click(owner, dropdown, adminRole.uuid.toString())
            expectMember(group, member, Group.DEFAULT_ADMIN_ROLE)

            openGroup(member, group)
            expectShown(member, "#InviteButton")
        },

        scenario("a custom role's permissions apply to whoever holds it") {
            val owner = puppet("Owner")
            val member = puppet("Member", 2, 1, 0)
            val group = createGroup("Club", owner, member)

            openGroup(owner, group)
            click(owner, "#RolesButton")
            expectPage(owner, "GroupRolesPage")
            click(owner, "#CreateButton", "Guard")
            val roleNames = { current(group).roles.map { it.name } }
            eventually("${group.name} has a role Guard", explain = { "Roles: ${roleNames()}" }) {
                current(group).roles.any { it.name == "Guard" }
            }
            val guard = role(group, "Guard")

            click(owner, awaitBound(owner, guard.uuid.toString(), "#RoleList[", "#EditButton"))
            expectPage(owner, "GroupRoleEditPage")
            click(owner, "#RenameButton", "Gatekeeper")
            eventually("the role is called Gatekeeper", explain = { "It is ${role(group, guard.uuid)}" }) {
                role(group, guard.uuid) == "Gatekeeper"
            }

            val inviteToggle = "\"${Permission.INVITE_MEMBERS.name}\""
            click(owner, awaitBound(owner, inviteToggle, "#PermissionList[", "#CheckBox"))
            eventually("Gatekeeper may invite", explain = { "It may not" }) {
                current(group).roles.first { it.uuid == guard.uuid }.permissions[Permission.INVITE_MEMBERS] == true
            }

            val detail = openGroup(owner, group)
            val dropdown = detail.selectorFor(member.uuid.toString(), "#MemberList[", "#RoleDropdown")
            click(owner, dropdown, guard.uuid.toString())
            expectMember(group, member, "Gatekeeper")

            openGroup(member, group)
            expectShown(member, "#InviteButton")
            expectShown(member, "#DeleteButton", shown = false)
        },

        scenario("a role can't be moved above the actor's own") {
            val owner = puppet("Owner")
            val admin = puppet("Admin", 2, 1, 0)
            val group = createGroup("Club", owner, admin)
            assignRole(owner, group, admin, Group.DEFAULT_ADMIN_ROLE)
            setPermission(owner, group, Group.DEFAULT_ADMIN_ROLE, Permission.MANAGE_ROLES, granted = true)
            action("${owner.name} creates the role Guard") {
                val result = groups.createRole(checkNotNull(owner.playerRef), group.uuid, "Guard")
                check(result == GroupActionResult.Success) { "It returned $result" }
            }
            val guard = role(group, "Guard")
            val adminRank = { current(group).rankOf(role(group, Group.DEFAULT_ADMIN_ROLE).uuid) }
            val guardRank = { current(group).rankOf(guard.uuid) }

            openGroup(admin, group)
            click(admin, "#RolesButton")
            val roles = expectPage(admin, "GroupRolesPage")
            expect("${admin.name} can edit Guard but not move it up") {
                val bound = roles.boundTo(guard.uuid.toString())
                if (bound.none { it.endsWith("#EditButton") }) fail("It can't edit it: $bound")
                if (bound.any { it.endsWith("#UpButton") }) fail("It can move it up")
            }
            expect("moving Guard up through the API is refused") {
                val result = groups.moveRole(checkNotNull(admin.playerRef), group.uuid, guard.uuid, up = true)
                if (result != GroupActionResult.Error.NO_PERMISSION) fail("It returned $result")
                if (guardRank() <= adminRank()) fail("Guard is at rank ${guardRank()}, Admin at ${adminRank()}")
            }
        },
    )

    private fun GroupSteps.role(group: Group, uuid: UUID): String? =
        current(group).roles.find { it.uuid == uuid }?.name
}
