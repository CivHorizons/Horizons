package net.civhorizons.horizons.groups

import net.civhorizons.horizons.aegis.model.AegisPermission
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.groups.model.GroupPermission
import net.civhorizons.horizons.reinforcement.model.ReinforcementPermission
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.surveillance.model.SurveillancePermission
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import java.util.UUID

/**
 * Group roles and their permissions, and removing members.
 */
@Scenarios
class GroupRoleScenarios : ScenarioSuite {

    @Scenario
    fun `each default role sees only the buttons it may use`() = scenario {
        val owner = puppet("Owner")
        val admin = puppet("Admin", near = owner)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Club", admin, member)
        owner.assignRole(group, admin, Group.DEFAULT_ADMIN_ROLE)

        owner.openGroup(group).apply {
            expectShown("#InviteButton")
            expectShown("#DeleteButton")
            expectShown("#RolesButton")
        }

        admin.openGroup(group).apply {
            expectShown("#InviteButton")
            expectShown("#DeleteButton", shown = false)
            expectShown("#RolesButton", shown = false)
        }

        member.openGroup(group).apply {
            expectShown("#InviteButton", shown = false)
            expectShown("#DeleteButton", shown = false)
            expectShown("#RolesButton", shown = false)
        }
    }

    @Scenario
    fun `an owner removes a member after confirming`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Club", member)

        val detail = owner.openGroup(group)
        owner.click(detail.selectorFor(member.uuid.toString(), "#MemberList[", "#RemoveButton"))
        owner.expectPage("ConfirmPage")
        owner.click("#ConfirmButton")
        owner.expectPage("GroupDetailPage")

        expectNotMember(group, member)
    }

    @Scenario
    fun `an admin can't remove or re-role another admin or the owner`() = scenario {
        val owner = puppet("Owner")
        val admin = puppet("Admin", near = owner)
        val otherAdmin = puppet("Admin2", near = owner)
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Club", admin, otherAdmin, member)
        owner.assignRole(group, admin, Group.DEFAULT_ADMIN_ROLE)
        owner.assignRole(group, otherAdmin, Group.DEFAULT_ADMIN_ROLE)

        val detail = admin.openGroup(group)
        detail.selectorFor(member.uuid.toString(), "#MemberList[", "#RemoveButton")
        detail.selectorFor(member.uuid.toString(), "#MemberList[", "#RoleDropdown")
        detail.expectNothingBoundTo(owner.uuid.toString())
        detail.expectNothingBoundTo(otherAdmin.uuid.toString())
        expect("removing the other admin through the service is refused") {
            val result = groups.removeMember(admin.playerRef, group.uuid, otherAdmin.uuid)
            if (result != GroupActionResult.Error.NO_PERMISSION) fail("It returned $result")
        }
        expectMember(group, otherAdmin, Group.DEFAULT_ADMIN_ROLE)
        expectMember(group, owner, Group.DEFAULT_OWNER_ROLE)
    }

    @Scenario
    fun `promoting a member to Admin lets them invite`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Club", member)

        val detail = owner.openGroup(group)
        val adminRole = role(group, Group.DEFAULT_ADMIN_ROLE)
        val dropdown = detail.selectorFor(member.uuid.toString(), "#MemberList[", "#RoleDropdown")
        owner.click(dropdown, adminRole.uuid.toString())
        expectMember(group, member, Group.DEFAULT_ADMIN_ROLE)

        member.openGroup(group).expectShown("#InviteButton")
    }

    @Scenario
    fun `a custom role's permissions apply to whoever holds it`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Club", member)

        owner.openGroup(group)
        owner.click("#RolesButton")
        val roles = owner.expectPage("GroupRolesPage")
        owner.click("#CreateButton", "Guard")
        val roleNames = { current(group).roles.map { it.name } }
        eventually("${group.name} has a role Guard", explain = { "Roles: ${roleNames()}" }) {
            current(group).roles.any { it.name == "Guard" }
        }
        val guard = role(group, "Guard")

        owner.click(roles.selectorFor(guard.uuid.toString(), "#RoleList[", "#EditButton"))
        val edit = owner.expectPage("GroupRoleEditPage")
        owner.click("#RenameButton", "Gatekeeper")
        eventually("the role is called Gatekeeper", explain = { "It is ${role(group, guard.uuid)}" }) {
            role(group, guard.uuid) == "Gatekeeper"
        }

        val header = edit.selectorFor("\"groups\"", "#PermissionList[", "#SectionHeader")
        owner.click(header)
        // The server ignores clicks until the client has the opened section
        edit.expectShown(header.replace("#SectionHeader", "#Rows"))
        val inviteToggle = "\"${GroupPermission.INVITE_MEMBERS.name}\""
        owner.click(edit.selectorFor(inviteToggle, "#PermissionList[", "#CheckBox"))
        eventually("Gatekeeper may invite", explain = { "It may not" }) {
            current(group).roles.first { it.uuid == guard.uuid }.grants(GroupPermission.INVITE_MEMBERS)
        }

        val detail = owner.openGroup(group)
        val dropdown = detail.selectorFor(member.uuid.toString(), "#MemberList[", "#RoleDropdown")
        owner.click(dropdown, guard.uuid.toString())
        expectMember(group, member, "Gatekeeper")

        member.openGroup(group).apply {
            expectShown("#InviteButton")
            expectShown("#DeleteButton", shown = false)
        }
    }

    @Scenario
    fun `permissions are listed by module, in lists that start collapsed`() = scenario {
        val owner = puppet("Owner")
        val group = owner.createGroup("Club")
        val member = role(group, Group.DEFAULT_MEMBER_ROLE)

        owner.openGroup(group)
        owner.click("#RolesButton")
        val roles = owner.expectPage("GroupRolesPage")
        owner.click(roles.selectorFor(member.uuid.toString(), "#RoleList[", "#EditButton"))
        val edit = owner.expectPage("GroupRoleEditPage")

        val permissions = mapOf(
            "groups" to GroupPermission.INVITE_MEMBERS,
            "reinforcement" to ReinforcementPermission.BYPASS,
            "surveillance" to SurveillancePermission.READ_LOGS,
            "aegis" to AegisPermission.MANAGE_AEGIS,
        )
        val sections = permissions.mapValues { (section, permission) ->
            val header = edit.selectorFor("\"$section\"", "#PermissionList[", "#SectionHeader")
            header.removeSuffix(" #SectionHeader").also {
                edit.selectorFor("\"${permission.name}\"", "$it #Rows[", "#CheckBox")
                edit.expectShown("$it #Rows", shown = false)
                edit.expectShown("$it #ArrowClosed")
            }
        }

        val groupsSection = sections.getValue("groups")
        owner.click("$groupsSection #SectionHeader")
        edit.expectShown("$groupsSection #Rows")
        edit.expectShown("$groupsSection #ArrowOpen")
        edit.expectShown("${sections.getValue("aegis")} #Rows", shown = false)

        // Each section stays as it was after the page is rebuilt, which is when the count changes
        val groupsCount = "$groupsSection #SectionCount"
        edit.expectText(groupsCount, "1 of 7")
        owner.click(edit.selectorFor("\"${GroupPermission.INVITE_MEMBERS.name}\"", "#PermissionList[", "#CheckBox"))
        eventually("Member may invite", explain = { "It may not" }) {
            role(group, Group.DEFAULT_MEMBER_ROLE).grants(GroupPermission.INVITE_MEMBERS)
        }
        edit.expectText(groupsCount, "2 of 7")
        edit.expectShown("$groupsSection #Rows")
        edit.expectShown("${sections.getValue("aegis")} #Rows", shown = false)

        owner.click("$groupsSection #SectionHeader")
        edit.expectShown("$groupsSection #Rows", shown = false)
    }

    @Scenario
    fun `a role can't be moved above the actor's own`() = scenario {
        val owner = puppet("Owner")
        val admin = puppet("Admin", near = owner)
        val group = owner.createGroup("Club", admin)
        owner.assignRole(group, admin, Group.DEFAULT_ADMIN_ROLE)
        owner.setPermission(group, Group.DEFAULT_ADMIN_ROLE, GroupPermission.MANAGE_ROLES, granted = true)
        action("${owner.name} creates the role Guard") {
            val result = groups.createRole(owner.playerRef, group.uuid, "Guard")
            check(result == GroupActionResult.Success) { "It returned $result" }
        }
        val guard = role(group, "Guard")
        val adminRank = { current(group).rankOf(role(group, Group.DEFAULT_ADMIN_ROLE).uuid) }
        val guardRank = { current(group).rankOf(guard.uuid) }

        admin.openGroup(group)
        admin.click("#RolesButton")
        val roles = admin.expectPage("GroupRolesPage")
        roles.selectorFor(guard.uuid.toString(), suffix = "#EditButton")
        expect("${admin.name} can't move Guard up") {
            val up = roles.boundTo(guard.uuid.toString()).filter { it.endsWith("#UpButton") }
            if (up.isNotEmpty()) fail("It can click $up")
        }
        expect("moving Guard up through the service is refused") {
            val result = groups.moveRole(admin.playerRef, group.uuid, guard.uuid, up = true)
            if (result != GroupActionResult.Error.NO_PERMISSION) fail("It returned $result")
            if (guardRank() <= adminRank()) fail("Guard is at rank ${guardRank()}, Admin at ${adminRank()}")
        }
    }

    private fun GroupSteps.role(group: Group, uuid: UUID): String? =
        current(group).roles.find { it.uuid == uuid }?.name
}
