package net.civhorizons.horizons.groups

import net.civhorizons.horizons.aegis.model.AegisPermission
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupRole
import net.civhorizons.horizons.groups.model.GroupPermission
import net.civhorizons.horizons.groups.model.RolePermission
import net.civhorizons.horizons.reinforcement.model.ReinforcementPermission
import net.civhorizons.horizons.surveillance.model.SurveillancePermission
import java.util.UUID

/**
 * Every module's permissions, as they're registered on a running server.
 */
val ALL_PERMISSIONS: List<RolePermission> =
    GroupPermission.entries + ReinforcementPermission.entries + SurveillancePermission.entries + AegisPermission.entries

/**
 * A new group as a player would create it, with every module's permissions registered.
 */
fun defaultGroup(name: String, creator: UUID, creatorName: String): Group =
    Group.createDefault(name, creator, creatorName, ALL_PERMISSIONS)

/**
 * Players and a group to test groups with.
 */
abstract class GroupFixture {

    protected val owner = UUID.randomUUID()
    protected val admin = UUID.randomUUID()
    protected val member = UUID.randomUUID()
    protected val outsider = UUID.randomUUID()

    /**
     * Owner "Alice", Admin "Dana", Member "Bob".
     */
    protected fun group(): Group {
        val group = defaultGroup("Test", owner, "Alice")
        group.join(admin, "Dana")
        group.join(member, "Bob")
        group.setRole(owner, admin, group.role("Admin").uuid)
        return group
    }

    protected fun Group.join(player: UUID, name: String) {
        invites[player] = Group.GroupInviteData(owner, name)
        acceptInvite(player, name)
    }

    protected fun Group.role(name: String) = roles.first { it.name == name }

    /**
     * Insert a custom role just above Member without going through createRole.
     */
    protected fun Group.addRole(name: String, vararg permissions: RolePermission): GroupRole {
        val role = GroupRole(name = name, permissions = permissions.map { it.name }.toSet())
        roles = roles.toMutableList().apply { add(lastIndex, role) }.toTypedArray()
        return role
    }
}
