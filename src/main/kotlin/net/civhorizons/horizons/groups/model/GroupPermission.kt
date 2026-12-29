package net.civhorizons.horizons.groups.model

/**
 * What a role can allow in the group itself.
 */
enum class GroupPermission(override val grantedFrom: DefaultRole) : RolePermission {
    INVITE_MEMBERS(DefaultRole.ADMIN),
    REMOVE_MEMBERS(DefaultRole.ADMIN),
    ASSIGN_ROLES(DefaultRole.ADMIN),
    MANAGE_ROLES(DefaultRole.OWNER),
    MANAGE_SUBGROUPS(DefaultRole.OWNER),
    DELETE_GROUP(DefaultRole.OWNER),
    SEE_MEMBERS_ON_MAP(DefaultRole.MEMBER),
}
