package net.civhorizons.horizons.surveillance

import net.civhorizons.puppet.scenario.pos
import kotlin.time.Duration.Companion.milliseconds

/**
 * Block ids, message keys, timings and spots the surveillance scenarios use.
 */
internal object SurveillanceScenarioValues {
    const val ALERT = "horizons-surveillance.alert.enter"
    const val SENTRY = "Horizons_Sentry"
    const val SENTINEL = "Horizons_Sentinel"

    const val USE_NOT_YOURS = "horizons-surveillance.use.notyours"
    const val PLACE_INACTIVE = "horizons-surveillance.place.inactive"
    const val NO_BLOCKS = "No Sentries or Sentinels here."

    const val LETHAL = 1000f
    val SETTLE = 500.milliseconds

    // The block under test, and where its group's owner stands, just behind it
    val BLOCK = pos(0, 1, 0)
    val OWNER_SPOT = pos(-2, 1, -3)

    // Out of a Sentry's and a Sentinel's range, and inside it
    val FAR = pos(25, 1, 0)
    val NEAR = pos(3, 1, 0)

    // Outside a Sentinel's range, inside a Sentry's
    val SENTINEL_EDGE = pos(7, 1, 0)
}
