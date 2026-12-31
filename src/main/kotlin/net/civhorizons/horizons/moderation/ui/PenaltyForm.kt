package net.civhorizons.horizons.moderation.ui

import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Penalty
import kotlin.time.Duration.Companion.days

/**
 * The penalty being put together on the penalize page.
 *
 * @param offense the standard offense it's for, or null for a custom penalty
 */
class PenaltyForm(val offense: Offense?) {

    /**
     * The lengths a custom ban can have. [OTHER] is a number of days typed in, so its penalty isn't known yet.
     */
    enum class Length(val penalty: Penalty?) {
        DAY(Penalty.TemporaryBan(1.days)),
        WEEK(Penalty.TemporaryBan(7.days)),
        MONTH(Penalty.TemporaryBan(30.days)),
        PERMANENT(Penalty.PermanentBan),
        OTHER(null),
    }

    val scopes: List<BanScope> = BanScope.entries.filter { offense == null || it in offense.scopes }

    var scope: BanScope? = scopes.singleOrNull()
        private set

    /**
     * The picked length of a custom ban.
     */
    var length: Length? = null
        private set

    /**
     * Whether a custom penalty is a ban rather than a warning, or null if that isn't picked yet.
     */
    var isCustomBan: Boolean? = null
        private set

    private var standard: Penalty? = offense?.penalties?.singleOrNull()

    /**
     * The picked penalty, or null if nothing is picked or its length is still to be read from the days typed in.
     */
    val penalty: Penalty?
        get() = when {
            offense != null -> standard
            isCustomBan == false -> Penalty.Warning
            isCustomBan == true -> length?.penalty
            else -> null
        }

    val needsDays: Boolean get() = isCustomBan == true && length == Length.OTHER

    /**
     * Whether what's picked is a ban, of whatever length.
     */
    val isBan: Boolean get() = isCustomBan == true || (penalty != null && penalty != Penalty.Warning)

    /**
     * Whether the player reads the reason on the disconnect screen, which only has room for
     * [BanNotice.MAX_REASON] letters.
     */
    val isShownAtLogin: Boolean get() = isBan && scope?.coversGame == true

    fun pickStandard(index: Int) {
        standard = offense?.penalties?.getOrNull(index) ?: standard
    }

    fun pickCustom(isBan: Boolean) {
        if (offense == null) isCustomBan = isBan
    }

    fun pickLength(length: Length) {
        if (offense == null) this.length = length
    }

    fun pickScope(scope: BanScope) {
        if (scope in scopes) this.scope = scope
    }

    /**
     * The penalty to give, with [days] as typed in if it [needsDays]. Null if it isn't a usable number of days.
     */
    fun penalty(days: String?): Penalty? {
        if (!needsDays) return penalty
        val count = days?.trim()?.toIntOrNull()?.takeIf { it in 1..MAX_DAYS }
        return count?.let { Penalty.TemporaryBan(it.days) }
    }

    /**
     * The translation key of what keeps [penalty], as read from this form, from being given, or null if nothing does.
     */
    fun problem(penalty: Penalty?): String? = when {
        penalty == null -> if (needsDays) "error.days" else "outcome.pick"
        penalty != Penalty.Warning && scope == null -> "outcome.pick.scope"
        else -> null
    }

    private companion object {
        const val MAX_DAYS = 99_999
    }
}
