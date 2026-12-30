package net.civhorizons.horizons.moderation.model

/**
 * Outcome of a moderation action: what was recorded, or why nothing was.
 */
sealed interface ModerationResult<out T> {
    data class Success<T>(val value: T) : ModerationResult<T>

    enum class Error : ModerationResult<Nothing> {
        ALREADY_BANNED,
        NOT_BANNED,
        NO_REASON,
        INVALID_EXPIRY,
        NOT_STANDARD,
    }
}
