package net.civhorizons.horizons.groups

import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupRole
import net.civhorizons.horizons.groups.model.Group.GroupRole.Permission
import java.util.UUID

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
        val group = Group.createDefault("Test", owner, "Alice")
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
    protected fun Group.addRole(name: String, vararg permissions: Permission): GroupRole {
        val role = GroupRole(name = name, permissions = permissions.associateWith { true })
        roles = roles.toMutableList().apply { add(lastIndex, role) }.toTypedArray()
        return role
    }
}
