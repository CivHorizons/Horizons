package net.civhorizons.horizons.moderation.ui

import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Penalty
import net.civhorizons.horizons.util.translatedText
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit

/**
 * The texts of the moderation pages, from horizons-moderation.lang, in one [language].
 *
 * They are filled in here instead of by the client, as most have other texts inside them, which UI text doesn't fill
 * in.
 */
@Suppress("TooManyFunctions")
class ModerationText(private val translate: (key: String) -> String) {

    constructor(language: String) : this({ translatedText(language, "horizons-moderation.$it") })

    /**
     * The text at [key], without the file prefix, with its [params] filled in.
     */
    fun get(key: String, vararg params: Pair<String, Any>): String {
        val values = params.toMap()
        // In one pass, so a name or reason that looks like a parameter stays as it is
        return PARAMETER.replace(translate(key)) {
            values[it.groupValues[1]]?.toString() ?: it.value
        }
    }

    /**
     * How many of something, such as "2 bans" or "1 day".
     */
    fun count(noun: String, count: Int): String = get(if (count == 1) "$noun.one" else "$noun.many", "count" to count)

    fun date(time: Long): String = DATE.format(Instant.ofEpochMilli(time))

    /**
     * A date with its time, in UTC.
     */
    fun dateTime(time: Long): String = DATE_TIME.format(Instant.ofEpochMilli(time))

    /**
     * A date without its year, if it's less than a year after [now].
     */
    fun shortDate(time: Long, now: Long): String =
        if ((time - now).milliseconds < YEAR) SHORT_DATE.format(Instant.ofEpochMilli(time)) else date(time)

    /**
     * How long is left until [end], rounded up.
     */
    fun left(end: Long, now: Long): String {
        val left = (end - now).milliseconds
        return if (left > DAY) {
            count("days", ceil(left.toDouble(DurationUnit.DAYS)).toInt())
        } else {
            count("hours", ceil(left.toDouble(DurationUnit.HOURS)).toInt())
        }
    }

    fun length(length: Duration): String {
        val days = length.toDouble(DurationUnit.DAYS)
        return if (days < 1) count("hours", length.toDouble(DurationUnit.HOURS).roundToInt().coerceAtLeast(1)) else {
            count("days", days.roundToInt())
        }
    }

    /**
     * A penalty as a choice, such as "Warning", "7 days" or "Permanent".
     */
    fun penalty(penalty: Penalty): String = when (penalty) {
        Penalty.Warning -> get("entry.warning")
        is Penalty.TemporaryBan -> length(penalty.length)
        Penalty.PermanentBan -> get("length.permanent")
    }

    /**
     * A penalty as what a player was given, such as "Warning" or "Ban, 7 days".
     */
    fun given(penalty: Penalty): String = when (penalty) {
        Penalty.Warning -> get("entry.warning")
        is Penalty.TemporaryBan -> get("entry.ban", "length" to length(penalty.length))
        Penalty.PermanentBan -> get("entry.ban", "length" to get("length.permanent.text"))
    }

    /**
     * A scope by itself, such as "Game and Discord".
     */
    fun scope(scope: BanScope): String = get("scope.${scope.name.lowercase()}")

    /**
     * A scope within a sentence, such as "the game and Discord".
     */
    fun scopeText(scope: BanScope): String = get("scope.text.${scope.name.lowercase()}")

    /**
     * What to call a player, also if their name isn't known.
     */
    fun player(subject: Subject): String =
        subject.name ?: get("player.unknown", "id" to subject.id.toString().take(SHORT_ID))

    private companion object {
        const val SHORT_ID = 8
        val PARAMETER = Regex("""\{(\w+)}""")
        val DATE: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(ZoneOffset.UTC)
        val DATE_TIME: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).withZone(ZoneOffset.UTC)
        val SHORT_DATE: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).withZone(ZoneOffset.UTC)
        val DAY = 1.days
        val YEAR = 365.days
    }
}
