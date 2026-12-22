package net.civhorizons.horizons.groups

import net.civhorizons.horizons.groups.Group.GroupRole
import net.civhorizons.horizons.groups.Group.GroupRole.Kind
import net.civhorizons.horizons.groups.Group.GroupRole.Permission
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GroupTest {

    private val owner = UUID.randomUUID()
    private val admin = UUID.randomUUID()
    private val member = UUID.randomUUID()
    private val outsider = UUID.randomUUID()

    /**
     * Owner "Alice", Admin "Dana", Member "Bob".
     */
    private fun group(): Group {
        val group = Group.createDefault("Test", owner, "Alice")
        group.join(admin, "Dana")
        group.join(member, "Bob")
        group.setRole(owner, admin, group.role("Admin").uuid)
        return group
    }

    private fun Group.join(player: UUID, name: String) {
        invites[player] = Group.GroupInviteData(owner, name)
        acceptInvite(player, name)
    }

    private fun Group.role(name: String) = roles.first { it.name == name }

    /**
     * Insert a custom role just above Member without going through createRole.
     */
    private fun Group.addRole(name: String, vararg permissions: Permission): GroupRole {
        val role = GroupRole(name = name, permissions = permissions.associateWith { true })
        roles = roles.toMutableList().apply { add(lastIndex, role) }.toTypedArray()
        return role
    }

    // --- defaults ---

    @Test
    fun `createDefault makes Owner, Admin, Member with the creator as Owner`() {
        val group = Group.createDefault("Test", owner, "Alice")

        assertEquals(listOf("Owner", "Admin", "Member"), group.roles.map { it.name })
        assertEquals(listOf(Kind.OWNER, Kind.CUSTOM, Kind.MEMBER), group.roles.map { it.kind })
        assertEquals(
            setOf(
                Permission.INVITE_MEMBERS,
                Permission.REMOVE_MEMBERS,
                Permission.ASSIGN_ROLES,
                Permission.REINFORCE,
                Permission.BYPASS,
                Permission.ACCESS,
                Permission.RECEIVE_ALERTS,
                Permission.READ_LOGS,
                Permission.MANAGE_SURVEILLANCE,
                Permission.MANAGE_AEGIS,
            ),
            group.role("Admin").permissions.filterValues { it }.keys,
        )
        assertEquals(
            setOf(Permission.REINFORCE, Permission.ACCESS, Permission.RECEIVE_ALERTS, Permission.READ_LOGS),
            group.role("Member").permissions.filterValues { it }.keys,
        )
        assertEquals(setOf(group.role("Owner").uuid), group.membership.getValue(owner).roles)
        assertEquals("Alice", group.membership.getValue(owner).username)
    }

    // --- permissions ---

    @Test
    fun `owner holds every permission even with an empty map`() {
        val group = group()
        group.role("Owner").permissions = mapOf()

        Permission.entries.forEach { assertTrue(group.hasPermission(owner, it)) }
    }

    @Test
    fun `permission requires a true value`() {
        val group = group()
        group.role("Admin").permissions = mapOf(Permission.INVITE_MEMBERS to false)

        assertFalse(group.hasPermission(admin, Permission.INVITE_MEMBERS))
    }

    @Test
    fun `outsiders have no permissions`() {
        assertFalse(group().hasPermission(outsider, Permission.INVITE_MEMBERS))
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
        group.role("Member").permissions = mapOf(Permission.INVITE_MEMBERS to true)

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
        group.role("Admin").permissions += Permission.MANAGE_ROLES to true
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
            group.setRolePermission(admin, builder.uuid, Permission.INVITE_MEMBERS, true),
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
        assertTrue(group.role("Guard").permissions.none { it.value })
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
            group.setRolePermission(admin, memberRole, Permission.INVITE_MEMBERS, true),
        )
        assertTrue(group.hasPermission(member, Permission.INVITE_MEMBERS))
        assertEquals(
            GroupActionResult.Success,
            group.setRolePermission(admin, memberRole, Permission.INVITE_MEMBERS, false),
        )
        assertFalse(group.hasPermission(member, Permission.INVITE_MEMBERS))
    }

    @Test
    fun `cannot grant a permission you do not hold`() {
        val group = managedGroup()

        assertEquals(
            GroupActionResult.Error.NO_PERMISSION,
            group.setRolePermission(admin, group.role("Member").uuid, Permission.DELETE_GROUP, true),
        )
    }

    @Test
    fun `owner permissions cannot be edited`() {
        val group = managedGroup()

        assertEquals(
            GroupActionResult.Error.ROLE_PROTECTED,
            group.setRolePermission(owner, group.role("Owner").uuid, Permission.DELETE_GROUP, false),
        )
    }

    @Test
    fun `role operations report missing roles`() {
        val group = managedGroup()
        val missing = UUID.randomUUID()

        assertEquals(GroupActionResult.Error.ROLE_NOT_FOUND, group.renameRole(owner, missing, "Guard"))
        assertEquals(
            GroupActionResult.Error.ROLE_NOT_FOUND,
            group.setRolePermission(owner, missing, Permission.INVITE_MEMBERS, true),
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

    // --- subgroups ---

    /**
     * A subgroup of [top], linked as GroupsAPI would.
     */
    private fun subgroup(parent: Group, name: String = "Vault"): Group =
        Group(name = name, parent = parent.uuid).also { it.parentGroup = parent }

    private fun Group.add(player: UUID, role: GroupRole) {
        membership[player] = Group.GroupMembershipData(roles = setOf(role.uuid), username = "Player")
    }

    @Test
    fun `a subgroup shares its top-level group's roles and holds none of its own`() {
        val top = group()
        val vault = subgroup(top)

        assertSame(top.roles, vault.roles)
        assertEquals(top.memberRole(), vault.memberRole())
        assertTrue(vault.ownRoles.isEmpty())
        assertTrue(vault.deepCopy().roles.isEmpty())
    }

    @Test
    fun `joining a subgroup gives the tree's Member role`() {
        val top = group()
        val vault = subgroup(top)
        vault.join(member, "Bob")

        assertEquals(top.role("Member"), vault.roleOf(member))
    }

    @Test
    fun `an invite is superseded only once the player belongs through a parent`() {
        val top = group()
        val vault = subgroup(top)
        vault.invite(owner, outsider, "Carol")

        assertEquals(GroupActionResult.Error.NOT_MEMBER, vault.supersedeInvite(outsider))
        assertTrue(vault.invites.containsKey(outsider))

        top.join(outsider, "Carol")
        assertEquals(GroupActionResult.Success, vault.supersedeInvite(outsider))
        assertFalse(vault.invites.containsKey(outsider))
        assertEquals(GroupActionResult.Error.NOT_INVITED, vault.supersedeInvite(outsider))
    }

    @Test
    fun `roles changed through a subgroup change the tree's roles, with the top-level group's permissions`() {
        val top = group()
        val vault = subgroup(top)
        // Owner of the subgroup alone, which grants nothing over the tree's roles
        vault.membership[member] = Group.GroupMembershipData(roles = setOf(top.role("Owner").uuid), username = "Bob")

        assertEquals(GroupActionResult.Error.NO_PERMISSION, vault.createRole(member, "Guard"))
        assertEquals(GroupActionResult.Success, vault.createRole(owner, "Guard"))
        assertEquals(listOf("Owner", "Admin", "Guard", "Member"), top.roles.map { it.name })
        assertTrue(vault.ownRoles.isEmpty())
    }

    @Test
    fun `dropRole moves a subgroup's holders of a role to Member`() {
        val top = group()
        val guard = top.addRole("Guard")
        val vault = subgroup(top)
        vault.membership[member] = Group.GroupMembershipData(roles = setOf(guard.uuid), username = "Bob")

        vault.dropRole(guard.uuid)
        assertEquals(top.role("Member"), vault.roleOf(member))
    }

    // --- inherited memberships ---

    @Test
    fun `a membership applies to the group and everything below it`() {
        val top = group()
        val vault = subgroup(top)
        val doors = subgroup(vault, "Doors")

        assertTrue(doors.isMember(member))
        assertFalse(doors.isDirectMember(member))
        assertEquals(top.role("Member"), doors.roleOf(member))
        assertNull(doors.directRoleOf(member))
        assertTrue(doors.hasPermission(admin, Permission.REMOVE_MEMBERS))
        assertEquals("Bob", doors.memberName(member))
    }

    @Test
    fun `a membership on a subgroup doesn't reach its parents or siblings`() {
        val top = group()
        val vault = subgroup(top)
        val doors = subgroup(vault, "Doors")
        val roads = subgroup(top, "Roads")
        val outsider = UUID.randomUUID()
        doors.add(outsider, top.role("Member"))

        assertTrue(doors.isMember(outsider))
        assertFalse(vault.isMember(outsider))
        assertFalse(top.isMember(outsider))
        assertFalse(roads.isMember(outsider))
        assertFalse(vault.hasPermission(outsider, Permission.ACCESS))
    }

    @Test
    fun `memberships on two branches cover both and nothing else`() {
        val top = group()
        val roads = subgroup(top, "Roads")
        val vault = subgroup(top, "Vault")
        val farms = subgroup(top, "Farms")
        val builder = UUID.randomUUID()
        roads.add(builder, top.role("Member"))
        vault.add(builder, top.role("Member"))

        assertTrue(roads.isMember(builder))
        assertTrue(subgroup(vault, "Doors").isMember(builder))
        assertFalse(farms.isMember(builder))
        assertFalse(top.isMember(builder))
    }

    @Test
    fun `the highest-ranked role along the lineage wins`() {
        val top = group()
        val vault = subgroup(top)
        val doors = subgroup(vault, "Doors")
        // Bob is a Member of the tree and an Admin of Vault
        vault.add(member, top.role("Admin"))
        // Dana is an Admin of the tree and only a Member of Vault, which takes nothing away
        vault.add(admin, top.role("Member"))

        assertEquals(top.role("Admin"), doors.roleOf(member))
        assertEquals(top.role("Member"), top.roleOf(member))
        assertTrue(vault.hasPermission(member, Permission.INVITE_MEMBERS))
        assertFalse(top.hasPermission(member, Permission.INVITE_MEMBERS))
        assertEquals(top.role("Admin"), vault.roleOf(admin))
    }

    @Test
    fun `only a membership on the group itself can be removed from it`() {
        val top = group()
        val vault = subgroup(top)
        vault.add(admin, top.role("Member"))

        assertEquals(GroupActionResult.Error.NOT_MEMBER, vault.removeMember(owner, member))
        assertEquals(GroupActionResult.Success, vault.removeMember(owner, admin))
        // Dana still has her membership on the tree
        assertTrue(vault.isMember(admin))
    }

    @Test
    fun `a subgroup's snapshot keeps each member's own role, not the inherited one`() {
        val top = group()
        val vault = subgroup(top)
        vault.add(admin, top.role("Member"))

        assertEquals(setOf(top.role("Member").uuid), vault.deepCopy().membership.getValue(admin).roles)
    }

    // --- managing members within a subgroup ---

    @Test
    fun `a subgroup admin manages that subgroup and those below it`() {
        val top = group()
        val vault = subgroup(top)
        val doors = subgroup(vault, "Doors")
        val keeper = UUID.randomUUID()
        val newcomer = UUID.randomUUID()
        vault.add(keeper, top.role("Admin"))

        assertEquals(GroupActionResult.Success, doors.invite(keeper, newcomer, "Eve"))
        assertEquals(GroupActionResult.Success, doors.acceptInvite(newcomer, "Eve"))
        assertEquals(GroupActionResult.Success, doors.removeMember(keeper, newcomer))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, top.invite(keeper, newcomer, "Eve"))
    }

    @Test
    fun `a subgroup admin can't act on memberships held on a parent`() {
        val top = group()
        val vault = subgroup(top)
        val keeper = UUID.randomUUID()
        vault.add(keeper, top.role("Admin"))

        // Bob is a Member of the whole tree, so there is nothing of his on Vault to remove or change
        assertEquals(GroupActionResult.Error.NOT_MEMBER, vault.removeMember(keeper, member))
        assertEquals(GroupActionResult.Error.NOT_MEMBER, vault.setRole(owner, member, top.role("Admin").uuid))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, top.removeMember(keeper, member))
    }

    @Test
    fun `a membership on a subgroup is ranked by its own role`() {
        val top = group()
        val vault = subgroup(top)
        val keeper = UUID.randomUUID()
        vault.add(keeper, top.role("Admin"))
        // Dana, an Admin of the tree, also holds a Member membership on Vault, which adds nothing
        vault.add(admin, top.role("Member"))

        // Removing it only takes away what it granted, so another Admin may
        assertEquals(GroupActionResult.Success, vault.removeMember(keeper, admin))
        assertEquals(top.role("Admin"), vault.roleOf(admin))
    }

    @Test
    fun `a role on a subgroup must add to what a parent grants`() {
        val top = group()
        val vault = subgroup(top)
        val guard = top.addRole("Guard")
        val doors = subgroup(vault, "Doors")
        val keeper = UUID.randomUUID()
        vault.add(keeper, top.role("Member"))
        doors.add(keeper, top.role("Member"))

        // Doors gives Keeper Member, the same as Vault: raising it to Guard adds something, Member never does
        assertEquals(GroupActionResult.Success, doors.setRole(owner, keeper, guard.uuid))
        assertEquals(GroupActionResult.Error.ROLE_INHERITED, doors.setRole(owner, keeper, top.role("Member").uuid))
        assertEquals(GroupActionResult.Success, vault.setRole(owner, keeper, top.role("Admin").uuid))
        assertEquals(GroupActionResult.Error.ROLE_INHERITED, doors.setRole(owner, keeper, guard.uuid))
    }

    @Test
    fun `an invite already covered by a parent membership can't be sent or accepted`() {
        val top = group()
        val vault = subgroup(top)
        val newcomer = UUID.randomUUID()

        assertEquals(GroupActionResult.Error.ALREADY_MEMBER, vault.invite(owner, member, "Bob"))
        assertEquals(GroupActionResult.Success, vault.invite(owner, newcomer, "Eve"))
        top.join(newcomer, "Eve")
        assertEquals(GroupActionResult.Error.ALREADY_MEMBER, vault.acceptInvite(newcomer, "Eve"))
        assertFalse(vault.isDirectMember(newcomer))
    }

    @Test
    fun `a top-level group needs Delete Group and a subgroup Manage Subgroups on its parent`() {
        val top = group()
        val vault = subgroup(top)
        val keeper = UUID.randomUUID()
        val guard = top.addRole("Guard", Permission.MANAGE_SUBGROUPS)
        top.add(keeper, guard)

        assertEquals(GroupActionResult.Success, top.canDelete(owner))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, top.canDelete(keeper))
        assertEquals(GroupActionResult.Success, vault.canDelete(keeper))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, vault.canDelete(admin))
        assertEquals(0, top.depth)
        assertEquals(2, subgroup(vault, "Doors").depth)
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
