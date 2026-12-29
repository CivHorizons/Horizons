package net.civhorizons.horizons.reinforcement.model

import net.civhorizons.horizons.groups.model.DefaultRole
import net.civhorizons.horizons.groups.model.RolePermission

/**
 * What a role can allow with the group's reinforcements.
 */
enum class ReinforcementPermission(override val grantedFrom: DefaultRole) : RolePermission {
    REINFORCE(DefaultRole.MEMBER),
    BYPASS(DefaultRole.ADMIN),
    ACCESS(DefaultRole.MEMBER),
}
