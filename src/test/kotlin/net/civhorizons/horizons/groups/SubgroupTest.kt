package net.civhorizons.horizons.groups

import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupRole
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.groups.model.GroupPermission
import net.civhorizons.horizons.reinforcement.model.ReinforcementPermission
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Subgroups: the roles they share, the memberships they inherit, and managing members within them.
 */
class SubgroupTest : GroupFixture() {

    /**
     * A subgroup of [top], linked as GroupsService would.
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
        assertTrue(doors.hasPermission(admin, GroupPermission.REMOVE_MEMBERS))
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
        assertFalse(vault.hasPermission(outsider, ReinforcementPermission.ACCESS))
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
        assertTrue(vault.hasPermission(member, GroupPermission.INVITE_MEMBERS))
        assertFalse(top.hasPermission(member, GroupPermission.INVITE_MEMBERS))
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

        // Bob is a Member of the whole tree, so there is nothing of his on Vault to remove
        assertEquals(GroupActionResult.Error.NOT_MEMBER, vault.removeMember(keeper, member))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, top.removeMember(keeper, member))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, top.setRole(keeper, member, top.addRole("Guard").uuid))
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

        // Doors gives Keeper Member, the same as Vault: raising it to Guard adds something
        assertEquals(GroupActionResult.Success, doors.setRole(owner, keeper, guard.uuid))
        assertEquals(GroupActionResult.Success, vault.setRole(owner, keeper, top.role("Admin").uuid))
        // Vault now gives Admin, so Guard on Doors would take something away
        assertEquals(GroupActionResult.Error.ROLE_INHERITED, doors.setRole(owner, keeper, top.role("Member").uuid))
        assertEquals(top.role("Admin"), doors.roleOf(keeper))
    }

    @Test
    fun `a membership is dropped only if it adds nothing to the inherited role`() {
        val top = group()
        val vault = subgroup(top)
        vault.add(member, top.role("Member"))
        vault.add(admin, top.role("Owner"))

        assertTrue(vault.dropRedundantMembership(member))
        assertFalse(vault.isDirectMember(member))
        assertFalse(vault.dropRedundantMembership(admin))
        assertFalse(vault.dropRedundantMembership(outsider))
    }

    @Test
    fun `a member from a parent is raised on a subgroup with a membership of their own`() {
        val top = group()
        val vault = subgroup(top)

        assertEquals(GroupActionResult.Success, vault.setRole(owner, member, top.role("Admin").uuid))

        assertTrue(vault.isDirectMember(member))
        assertEquals(top.role("Admin"), vault.roleOf(member))
        assertEquals(top.role("Member"), top.roleOf(member))
        assertEquals("Bob", vault.membership.getValue(member).username)
    }

    @Test
    fun `setting a member back to the role they inherit removes their membership on the subgroup`() {
        val top = group()
        val vault = subgroup(top)
        vault.setRole(owner, member, top.role("Admin").uuid)

        assertEquals(GroupActionResult.Success, vault.setRole(owner, member, top.role("Member").uuid))

        assertFalse(vault.isDirectMember(member))
        assertEquals(top.role("Member"), vault.roleOf(member))
        // Already only inherited, so there's nothing to set back
        assertEquals(GroupActionResult.Error.ROLE_INHERITED, vault.setRole(owner, member, top.role("Member").uuid))
    }

    @Test
    fun `a member from a parent is raised only by someone who outranks what they inherit`() {
        val top = group()
        val vault = subgroup(top)
        val guard = top.addRole("Guard")
        val keeper = UUID.randomUUID()
        vault.add(keeper, top.role("Admin"))

        // Keeper is Admin of Vault alone: Bob inherits Member, below them, Dana inherits Admin, not below them
        assertEquals(GroupActionResult.Success, vault.setRole(keeper, member, guard.uuid))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, vault.setRole(keeper, admin, guard.uuid))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, vault.setRole(keeper, member, top.role("Admin").uuid))
        assertEquals(GroupActionResult.Error.NOT_MEMBER, vault.setRole(owner, outsider, guard.uuid))
    }

    @Test
    fun `assignable roles run from below the actor down to what the member inherits`() {
        val top = group()
        val vault = subgroup(top)
        val guard = top.addRole("Guard")
        val keeper = UUID.randomUUID()
        vault.add(keeper, top.role("Admin"))
        val names = { actor: UUID, target: UUID -> vault.assignableRoles(actor, target).map { it.name } }

        assertEquals(listOf("Owner", "Admin", "Guard", "Member"), names(owner, member))
        assertEquals(listOf("Guard", "Member"), names(keeper, member))
        // Dana inherits Admin, so nothing below it is offered, and nothing at all to someone it doesn't rank below
        assertEquals(listOf("Owner", "Admin"), names(owner, admin))
        assertEquals(emptyList(), names(keeper, admin))
        assertEquals(emptyList(), names(owner, owner))
        assertEquals(listOf(guard.name, "Member"), top.assignableRoles(admin, member).map { it.name })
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
        val guard = top.addRole("Guard", GroupPermission.MANAGE_SUBGROUPS)
        top.add(keeper, guard)

        assertEquals(GroupActionResult.Success, top.canDelete(owner))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, top.canDelete(keeper))
        assertEquals(GroupActionResult.Success, vault.canDelete(keeper))
        assertEquals(GroupActionResult.Error.NO_PERMISSION, vault.canDelete(admin))
        assertEquals(0, top.depth)
        assertEquals(2, subgroup(vault, "Doors").depth)
    }
}
