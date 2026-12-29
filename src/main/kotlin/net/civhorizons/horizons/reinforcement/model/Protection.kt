package net.civhorizons.horizons.reinforcement.model

/**
 * How well a block is protected, as far as is known, from least to most.
 */
enum class Protection {
    NONE,

    // Its reinforcements haven't loaded, so it might be reinforced. Protect it, and look again later.
    LOADING,

    REINFORCED,
}
