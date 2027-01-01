package net.civhorizons.horizons.reinforcement

import net.civhorizons.puppet.scenario.pos

/**
 * Message keys and spots the reinforcement scenarios use.
 */
internal object ReinforcementScenarioValues {
    const val BREAK_THROUGH = "horizons-reinforcement.break.through"
    const val BREAK_REINFORCED = "horizons-reinforcement.break.reinforced"
    const val BYPASS_OFF = "horizons-reinforcement.bypass.off"
    const val USE_LOCKED = "horizons-reinforcement.use.locked"
    const val UPGRADE_BLOCKED = "horizons-reinforcement.upgrade.blocked"
    const val MODE_FORTIFY = "horizons-reinforcement.mode.fortify"
    const val MODE_REINFORCE = "horizons-reinforcement.mode.reinforce"
    const val MODE_INFO = "horizons-reinforcement.mode.info"
    const val RECENTLY_HIT = "horizons-reinforcement.reinforce.recentlyhit"
    const val FORTIFY_OUT = "horizons-reinforcement.fortify.outofmaterial"
    const val ERROR_NO_GROUP = "horizons-reinforcement.error.nogroup"
    const val ERROR_UNKNOWN_GROUP = "horizons-reinforcement.error.unknowngroup"
    const val ERROR_UNKNOWN_MATERIAL = "horizons-reinforcement.error.unknownmaterial"

    // The block under test, another beside it, and where its group's owner stands, behind it
    val BLOCK = pos(0, 1, 0)
    val NEXT_BLOCK = pos(2, 1, 0)
    val OWNER_SPOT = pos(-2, 1, -3)
}
