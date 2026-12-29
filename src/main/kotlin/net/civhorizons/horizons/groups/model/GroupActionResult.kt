package net.civhorizons.horizons.groups.model

/**
 * Outcome of a group operation. Errors carry the translation key shown to the player.
 */
sealed interface GroupActionResult {
    data object Success : GroupActionResult

    enum class Error(val translationKey: String) : GroupActionResult {
        NOT_FOUND("horizons-groups.error.notfound"),
        NO_PERMISSION("horizons-groups.error.nopermission"),
        ALREADY_MEMBER("horizons-groups.error.alreadymember"),
        ALREADY_INVITED("horizons-groups.error.alreadyinvited"),
        NOT_INVITED("horizons-groups.error.notinvited"),
        NOT_MEMBER("horizons-groups.error.notmember"),
        MEMBER_THROUGH_PARENT("horizons-groups.error.memberthroughparent"),
        LAST_OWNER("horizons-groups.error.lastowner"),
        ROLE_NOT_FOUND("horizons-groups.error.rolenotfound"),
        ROLE_PROTECTED("horizons-groups.error.roleprotected"),
        INVALID_ROLE_NAME("horizons-groups.error.invalidrolename"),
        ROLE_NAME_TAKEN("horizons-groups.error.rolenametaken"),
        ROLE_INHERITED("horizons-groups.error.roleinherited"),
        INVALID_NAME("horizons-groups.error.invalidname"),
        NAME_TAKEN("horizons-groups.error.nametaken"),
        TOO_MANY_GROUPS("horizons-groups.error.toomanygroups"),
        TOO_DEEP("horizons-groups.error.toodeep"),
        ALREADY_THERE("horizons-groups.error.alreadythere"),
        MOVED_INTO_ITSELF("horizons-groups.error.movedintoitself"),
        OTHER_TOP_LEVEL("horizons-groups.error.othertoplevel"),
        PLAYER_OFFLINE("horizons-groups.error.playeroffline"),
    }
}

/**
 * Outcome of creating a group: the new group, or why it wasn't created.
 */
sealed interface CreateGroupResult {
    data class Created(val group: Group) : CreateGroupResult
    data class Failed(val error: GroupActionResult.Error) : CreateGroupResult
}

/**
 * What moving a group would do, or why it isn't allowed.
 */
sealed interface MovePreview {
    /**
     * @param losing how many players would no longer belong to the group
     * @param gaining how many players would newly belong to it
     */
    data class Allowed(val losing: Int, val gaining: Int) : MovePreview
    data class Failed(val error: GroupActionResult.Error) : MovePreview
}
