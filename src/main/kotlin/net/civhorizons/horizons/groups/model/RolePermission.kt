package net.civhorizons.horizons.groups.model

/**
 * Something a role can allow its members to do. Each module declares its own as an enum, and registers them in a
 * [PermissionSection].
 */
interface RolePermission {
    /**
     * Unique among every module's permissions. Roles are saved with it, so renaming or removing one needs a migration.
     */
    val name: String

    /**
     * The lowest of a new group's roles that has it. Existing roles don't gain a new permission: if they should, grant
     * it in a migration.
     */
    val grantedFrom: DefaultRole
}

/**
 * The roles a new group starts with, highest first.
 */
enum class DefaultRole {
    OWNER,
    ADMIN,
    MEMBER,
}
