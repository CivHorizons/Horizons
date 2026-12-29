package net.civhorizons.horizons.aegis.model

import net.civhorizons.horizons.groups.model.DefaultRole
import net.civhorizons.horizons.groups.model.RolePermission

/**
 * What a role can allow with the group's Aegis blocks.
 */
enum class AegisPermission(override val grantedFrom: DefaultRole) : RolePermission {
    MANAGE_AEGIS(DefaultRole.ADMIN),
}
