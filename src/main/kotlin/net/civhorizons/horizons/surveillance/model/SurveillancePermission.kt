package net.civhorizons.horizons.surveillance.model

import net.civhorizons.horizons.groups.model.DefaultRole
import net.civhorizons.horizons.groups.model.RolePermission

/**
 * What a role can allow with the group's Sentries and Sentinels.
 */
enum class SurveillancePermission(override val grantedFrom: DefaultRole) : RolePermission {
    RECEIVE_ALERTS(DefaultRole.MEMBER),
    READ_LOGS(DefaultRole.MEMBER),
    MANAGE_SURVEILLANCE(DefaultRole.ADMIN),
}
