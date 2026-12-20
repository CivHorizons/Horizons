package net.civhorizons.horizons.surveillance

import kotlin.time.Duration.Companion.milliseconds

/**
 * Block ids, message keys, timings and positions the surveillance scenarios use.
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

    const val BLOCK_X = 0

    // Out of a Sentry's and a Sentinel's range, and inside it
    const val FAR = 25
    const val NEAR = 3

    // Outside a Sentinel's range, inside a Sentry's
    const val SENTINEL_EDGE = 7
}
