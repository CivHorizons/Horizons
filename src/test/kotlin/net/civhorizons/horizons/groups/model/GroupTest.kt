package net.civhorizons.horizons.groups.model

import net.civhorizons.horizons.aegis.model.AegisPermission
import net.civhorizons.horizons.groups.ALL_PERMISSIONS
import net.civhorizons.horizons.groups.GroupFixture
import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.groups.model.Group.GroupRole.Kind
import net.civhorizons.horizons.reinforcement.model.ReinforcementPermission
import net.civhorizons.horizons.surveillance.model.SurveillancePermission
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupTest : GroupFixture() {

    // --- defaults ---

    @Test
    fun `createDefault makes Owner, Admin, Member with the creator as Owner`() {
        val group = defaultGroup("Test", owner, "Alice")

        assertEquals(listOf("Owner", "Admin", "Member"), group.roles.map { it.name })
        assertEquals(listOf(Kind.OWNER, Kind.CUSTOM, Kind.MEMBER), group.roles.map { it.kind })
        assertEquals(
            setOf(
                GroupPermission.INVITE_MEMBERS,
                GroupPermission.REMOVE_MEMBERS,
                GroupPermission.ASSIGN_ROLES,
                ReinforcementPermission.REINFORCE,
                ReinforcementPermission.BYPASS,
                ReinforcementPermission.ACCESS,
                SurveillancePermission.RECEIVE_ALERTS,
                SurveillancePermission.READ_LOGS,
                SurveillancePermission.MANAGE_SURVEILLANCE,
                AegisPermission.MANAGE_AEGIS,
                GroupPermission.SEE_MEMBERS_ON_MAP,
            ),
            grantsOf(group.role("Admin")),
        )
        assertEquals(
            setOf(
                ReinforcementPermission.REINFORCE,
                ReinforcementPermission.ACCESS,
                SurveillancePermission.RECEIVE_ALERTS,
                SurveillancePermission.READ_LOGS,
                GroupPermission.SEE_MEMBERS_ON_MAP,
            ),
            grantsOf(group.role("Member")),
        )
        assertEquals(setOf(group.role("Owner").uuid), group.membership.getValue(owner).roles)
        assertEquals("Alice", group.membership.getValue(owner).username)
    }

    private fun grantsOf(role: Group.GroupRole) = ALL_PERMISSIONS.filter { it.name in role.permissions }.toSet()

    // --- permissions ---

    @Test
    fun `owner holds every permission without being granted any`() {
        val group = group()
        group.role("Owner").permissions = setOf()

        ALL_PERMISSIONS.forEach { assertTrue(group.hasPermission(owner, it)) }
    }

    @Test
    fun `everyone else needs the permission granted`() {
        val group = group()
        group.role("Admin").permissions -= GroupPermission.INVITE_MEMBERS.name

        assertFalse(group.hasPermission(admin, GroupPermission.INVITE_MEMBERS))
    }

    @Test
    fun `outsiders have no permissions`() {
        assertFalse(group().hasPermission(outsider, GroupPermission.INVITE_MEMBERS))
    }

    @Test
    fun `members without permissions cannot manage`() {
        val group = group()

        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.invite(member, outsider, "Carol"))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.revokeInvite(member, outsider))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.removeMember(member, owner))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.setRole(member, admin, group.role("Member").uuid))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.canDelete(member))
    }

    @Test
    fun `granting a permission to Member lets members use it`() {
        val group = group()
        group.role("Member").permissions = setOf(GroupPermission.INVITE_MEMBERS.name)

        assertEquals(GroupActionResult.Success, group.invite(member, outsider, "Carol"))
    }

    @Test
    fun `delete group requires DELETE_GROUP`() {
        val group = group()

        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.canDelete(admin))
        assertEquals(GroupActionResult.Success, group.canDelete(owner))
    }

    // --- ranking ---

    @Test
    fun `owners outrank every role, others only roles below their own`() {
        val group = group()

        group.roles.forEach { assertTrue(group.outranksRole(owner, it.uuid)) }
        assertFalse(group.outranksRole(admin, group.role("Owner").uuid))
        assertFalse(group.outranksRole(admin, group.role("Admin").uuid))
        assertTrue(group.outranksRole(admin, group.role("Member").uuid))
        assertFalse(group.outranksRole(admin, UUID.randomUUID()))
        assertFalse(group.outranksRole(outsider, group.role("Member").uuid))
    }

    @Test
    fun `nobody outranks themselves as a member`() {
        val group = group()

        assertFalse(group.outranksMember(owner, owner))
        assertTrue(group.outranksMember(owner, admin))
        assertTrue(group.outranksMember(admin, member))
        assertFalse(group.outranksMember(admin, owner))
    }

    // --- invites ---

    @Test
    fun `admins can invite`() {
        val group = group()

        assertEquals(GroupActionResult.Success, group.invite(admin, outsider, "Carol"))
        val invite = checkNotNull(group.invites[outsider])
        assertEquals(admin to "Carol", invite.inviter to invite.username)
        assertEquals(GroupActionResult.Success, group.revokeInvite(admin, outsider))
    }

    @Test
    fun `cannot invite a member or invite twice`() {
        val group = group()

        assertEquals(GroupActionResult.Error.ALREADY_MEMBER, group.invite(owner, member, "Bob"))
        group.invite(owner, outsider, "Carol")
        assertEquals(GroupActionResult.Error.ALREADY_INVITED, group.invite(owner, outsider, "Carol"))
    }

    @Test
    fun `accepting adds the member role and removes the invite`() {
        val group = group()
        group.invite(owner, outsider, "Carol")

        assertEquals(GroupActionResult.Success, group.acceptInvite(outsider, "Carol"))
        assertFalse(group.invites.containsKey(outsider))
        assertEquals(setOf(group.role("Member").uuid), group.membership.getValue(outsider).roles)
        assertEquals("Carol", group.membership.getValue(outsider).username)
    }

    @Test
    fun `accepting finds Member by kind, not name`() {
        val group = group()
        group.role("Member").name = "Citizen"
        group.invite(owner, outsider, "Carol")

        assertEquals(GroupActionResult.Success, group.acceptInvite(outsider, "Carol"))
        assertEquals(Kind.MEMBER, group.roleOf(outsider)?.kind)
    }

    @Test
    fun `accept and decline require an invite`() {
        val group = group()

        assertEquals(GroupActionResult.Error.NOT_INVITED, group.acceptInvite(outsider, "Carol"))
        assertEquals(GroupActionResult.Error.NOT_INVITED, group.declineInvite(outsider))
        assertFalse(group.isMember(outsider))
    }

    @Test
    fun `decline and revoke remove the invite`() {
        val group = group()
        group.invite(owner, outsider, "Carol")
        assertEquals(GroupActionResult.Success, group.declineInvite(outsider))
        assertFalse(group.invites.containsKey(outsider))

        group.invite(owner, outsider, "Carol")
        assertEquals(GroupActionResult.Success, group.revokeInvite(owner, outsider))
        assertFalse(group.invites.containsKey(outsider))
        assertEquals(GroupActionResult.Error.NOT_INVITED, group.revokeInvite(owner, outsider))
    }

    // --- removing members ---

    @Test
    fun `admins remove members below them`() {
        val group = group()

        assertEquals(GroupActionResult.Success, group.removeMember(admin, member))
        assertFalse(group.isMember(member))
        assertEquals(GroupActionResult.Error.NOT_MEMBER, group.removeMember(admin, member))
    }

    @Test
    fun `admins cannot remove owners or other admins`() {
        val group = group()
        group.join(outsider, "Carol")
        group.setRole(owner, outsider, group.role("Admin").uuid)

        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.removeMember(admin, owner))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.removeMember(admin, outsider))
    }

    @Test
    fun `nobody can remove themselves, so the last owner stays`() {
        val group = group()

        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.removeMember(owner, owner))
        assertTrue(group.isMember(owner))
    }

    @Test
    fun `owners can remove other owners`() {
        val group = group()
        group.setRole(owner, admin, group.role("Owner").uuid)

        assertEquals(GroupActionResult.Success, group.removeMember(admin, owner))
    }

    // --- leaving ---

    @Test
    fun `members leave whatever their role`() {
        val group = group()

        assertEquals(GroupActionResult.Success, group.leave(admin))
        assertEquals(GroupActionResult.Success, group.leave(member))
        assertFalse(group.isMember(admin))
        assertFalse(group.isMember(member))
        assertEquals(GroupActionResult.Error.NOT_MEMBER, group.leave(member))
    }

    @Test
    fun `the last owner can't leave until there is another`() {
        val group = group()

        assertEquals(GroupActionResult.Error.LAST_OWNER, group.leave(owner))
        assertTrue(group.isMember(owner))

        group.setRole(owner, admin, group.role("Owner").uuid)
        assertEquals(GroupActionResult.Success, group.leave(owner))
        assertEquals(GroupActionResult.Error.LAST_OWNER, group.leave(admin))
    }

    // --- assigning roles ---

    @Test
    fun `admins assign only roles below their own`() {
        val group = group()
        val builder = group.addRole("Builder")

        assertEquals(GroupActionResult.Success, group.setRole(admin, member, builder.uuid))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.setRole(admin, member, group.role("Admin").uuid))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.setRole(admin, member, group.role("Owner").uuid))
    }

    @Test
    fun `admins cannot change the role of owners`() {
        val group = group()

        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.setRole(admin, owner, group.role("Member").uuid))
    }

    @Test
    fun `nobody can change their own role, so the last owner stays`() {
        val group = group()

        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.setRole(owner, owner, group.role("Member").uuid))
        assertEquals(Kind.OWNER, group.roleOf(owner)?.kind)
    }

    @Test
    fun `owners can promote to owner and demote other owners`() {
        val group = group()

        assertEquals(GroupActionResult.Success, group.setRole(owner, member, group.role("Owner").uuid))
        assertEquals(GroupActionResult.Success, group.setRole(member, owner, group.role("Member").uuid))
        assertEquals(Kind.MEMBER, group.roleOf(owner)?.kind)
        assertEquals(Kind.OWNER, group.roleOf(member)?.kind)
    }

    @Test
    fun `setRole leaves exactly one role`() {
        val group = group()

        group.setRole(owner, member, group.role("Owner").uuid)

        assertEquals(setOf(group.role("Owner").uuid), group.membership.getValue(member).roles)
        assertEquals("Owner", group.roleOf(member)?.name)
    }

    @Test
    fun `setRole validates target and role`() {
        val group = group()

        assertEquals(GroupActionResult.Error.NOT_MEMBER, group.setRole(owner, outsider, group.role("Owner").uuid))
        assertEquals(GroupActionResult.Error.ROLE_NOT_FOUND, group.setRole(owner, member, UUID.randomUUID()))
    }

    // --- managing roles ---

    /**
     * group() plus MANAGE_ROLES for Admin.
     */
    private fun managedGroup(): Group {
        val group = group()
        group.role("Admin").permissions += GroupPermission.MANAGE_ROLES.name
        return group
    }

    @Test
    fun `managing roles requires MANAGE_ROLES`() {
        val group = group()
        val builder = group.addRole("Builder")

        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.createRole(admin, "Guard"))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.renameRole(admin, builder.uuid, "Guard"))
        assertEquals(
            GroupActionResult.Error.NO_PERMISSION,
            group.setRolePermission(admin, builder.uuid, GroupPermission.INVITE_MEMBERS, true),
        )
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.deleteRole(admin, builder.uuid))
        assertFalse(group.canManageRole(admin, builder.uuid))
    }

    @Test
    fun `createRole inserts just above Member`() {
        val group = managedGroup()

        assertEquals(GroupActionResult.Success, group.createRole(admin, "  Guard  "))
        assertEquals(listOf("Owner", "Admin", "Guard", "Member"), group.roles.map { it.name })
        assertEquals(Kind.CUSTOM, group.role("Guard").kind)
        assertEquals(setOf(), group.role("Guard").permissions)
    }

    @Test
    fun `role names are validated and unique ignoring case`() {
        val group = managedGroup()

        assertEquals(GroupActionResult.Error.INVALID_ROLE_NAME, group.createRole(owner, "   "))
        assertEquals(GroupActionResult.Error.INVALID_ROLE_NAME, group.createRole(owner, "x".repeat(33)))
        assertEquals(GroupActionResult.Error.ROLE_NAME_TAKEN, group.createRole(owner, "admin"))
        assertEquals(
            GroupActionResult.Error.ROLE_NAME_TAKEN,
            group.renameRole(owner, group.role("Admin").uuid, "MEMBER"),
        )
    }

    @Test
    fun `renameRole changes the name, including protected roles`() {
        val group = managedGroup()
        val memberRole = group.role("Member").uuid

        assertEquals(GroupActionResult.Success, group.renameRole(owner, memberRole, "Citizen"))
        assertEquals("Citizen", group.findRole(memberRole)?.name)
        assertEquals(GroupActionResult.Success, group.renameRole(owner, memberRole, "CITIZEN"))
        assertEquals(GroupActionResult.Success, group.renameRole(owner, group.role("Owner").uuid, "Mayor"))
    }

    @Test
    fun `cannot manage roles at or above your own`() {
        val group = managedGroup()

        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.renameRole(admin, group.role("Admin").uuid, "Boss"))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.renameRole(admin, group.role("Owner").uuid, "Boss"))
        assertTrue(group.canManageRole(admin, group.role("Member").uuid))
        assertFalse(group.canManageRole(admin, group.role("Admin").uuid))
    }

    @Test
    fun `setRolePermission grants and revokes`() {
        val group = managedGroup()
        val memberRole = group.role("Member").uuid

        assertEquals(
            GroupActionResult.Success,
            group.setRolePermission(admin, memberRole, GroupPermission.INVITE_MEMBERS, true),
        )
        assertTrue(group.hasPermission(member, GroupPermission.INVITE_MEMBERS))
        assertEquals(
            GroupActionResult.Success,
            group.setRolePermission(admin, memberRole, GroupPermission.INVITE_MEMBERS, false),
        )
        assertFalse(group.hasPermission(member, GroupPermission.INVITE_MEMBERS))
    }

    @Test
    fun `cannot grant a permission you do not hold`() {
        val group = managedGroup()

        assertEquals(
            GroupActionResult.Error.NO_PERMISSION,
            group.setRolePermission(admin, group.role("Member").uuid, GroupPermission.DELETE_GROUP, true),
        )
    }

    @Test
    fun `owner permissions cannot be edited`() {
        val group = managedGroup()

        assertEquals(
            GroupActionResult.Error.ROLE_PROTECTED,
            group.setRolePermission(owner, group.role("Owner").uuid, GroupPermission.DELETE_GROUP, false),
        )
    }

    @Test
    fun `role operations report missing roles`() {
        val group = managedGroup()
        val missing = UUID.randomUUID()

        assertEquals(GroupActionResult.Error.ROLE_NOT_FOUND, group.renameRole(owner, missing, "Guard"))
        assertEquals(
            GroupActionResult.Error.ROLE_NOT_FOUND,
            group.setRolePermission(owner, missing, GroupPermission.INVITE_MEMBERS, true),
        )
        assertEquals(GroupActionResult.Error.ROLE_NOT_FOUND, group.moveRole(owner, missing, up = true))
        assertEquals(GroupActionResult.Error.ROLE_NOT_FOUND, group.deleteRole(owner, missing))
    }

    @Test
    fun `moveRole swaps custom roles`() {
        val group = managedGroup()
        group.addRole("Builder")
        group.addRole("Guard")

        assertEquals(GroupActionResult.Success, group.moveRole(owner, group.role("Guard").uuid, up = true))
        assertEquals(listOf("Owner", "Admin", "Guard", "Builder", "Member"), group.roles.map { it.name })
        assertEquals(GroupActionResult.Success, group.moveRole(admin, group.role("Guard").uuid, up = false))
        assertEquals(listOf("Owner", "Admin", "Builder", "Guard", "Member"), group.roles.map { it.name })
    }

    @Test
    fun `moveRole keeps Owner first, Member last, and roles below the actor`() {
        val group = managedGroup()
        val builder = group.addRole("Builder")

        assertEquals(
            GroupActionResult.Error.ROLE_PROTECTED,
            group.moveRole(owner, group.role("Owner").uuid, up = false),
        )
        assertEquals(
            GroupActionResult.Error.ROLE_PROTECTED,
            group.moveRole(owner, group.role("Member").uuid, up = true),
        )
        assertEquals(GroupActionResult.Error.ROLE_PROTECTED, group.moveRole(owner, group.role("Admin").uuid, up = true))
        assertEquals(GroupActionResult.Error.ROLE_PROTECTED, group.moveRole(owner, builder.uuid, up = false))
        // Moving Builder up would swap it with Admin, lifting it to the actor's own rank
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.moveRole(admin, builder.uuid, up = true))
        assertFalse(group.canMoveRole(admin, builder.uuid, up = true))
        assertTrue(group.canMoveRole(owner, builder.uuid, up = true))
    }

    @Test
    fun `deleteRole moves its members to Member`() {
        val group = managedGroup()
        val builder = group.addRole("Builder")
        group.setRole(owner, member, builder.uuid)

        assertEquals(GroupActionResult.Success, group.deleteRole(admin, builder.uuid))
        assertNull(group.findRole(builder.uuid))
        assertEquals(Kind.MEMBER, group.roleOf(member)?.kind)
    }

    @Test
    fun `Owner and Member cannot be deleted`() {
        val group = managedGroup()

        assertEquals(GroupActionResult.Error.ROLE_PROTECTED, group.deleteRole(owner, group.role("Owner").uuid))
        assertEquals(GroupActionResult.Error.ROLE_PROTECTED, group.deleteRole(owner, group.role("Member").uuid))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, group.deleteRole(admin, group.role("Admin").uuid))
    }

    // --- names ---

    @Test
    fun `validateName trims and bounds length`() {
        val max = Group.MAX_NAME_LENGTH
        assertEquals("Town", Group.validateName("  Town  "))
        assertNull(Group.validateName("   "))
        assertNull(Group.validateName("x".repeat(max + 1)))
        assertEquals("x".repeat(max), Group.validateName("x".repeat(max)))
    }

    @Test
    fun `validateGroupName accepts only letters and digits`() {
        assertEquals("Icenia", Group.validateGroupName(" Icenia "))
        assertEquals("Vault2", Group.validateGroupName("Vault2"))
        assertNull(Group.validateGroupName("Icenia/Vault"))
        assertNull(Group.validateGroupName("New Icenia"))
        assertNull(Group.validateGroupName("Icenia-2"))
        assertNull(Group.validateGroupName("Ασ"))
        assertNull(Group.validateGroupName("Café"))
        assertNull(Group.validateGroupName("   "))
        // Role names may still contain it
        assertEquals("Roads/Rails", Group.validateName("Roads/Rails"))
    }

    @Test
    fun `memberName prefers stored username`() {
        assertEquals("Bob", group().memberName(member))
    }

    @Test
    fun `deepCopy shares nothing that changes`() {
        val group = group()
        val copy = group.deepCopy()

        group.name = "Renamed"
        group.role("Admin").name = "Officer"
        group.removeMember(owner, member)
        group.invite(owner, outsider, "Eve")

        assertEquals("Test", copy.name)
        assertEquals("Admin", copy.roles[1].name)
        assertTrue(copy.isMember(member))
        assertTrue(copy.invites.isEmpty())
    }
}
