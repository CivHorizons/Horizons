package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.puppet.scenario.pos

/**
 * Block ids, message keys and spots the Aegis scenarios use.
 */
internal object AegisScenarioValues {
    const val CITADEL = "Horizons_Aegis_Citadel"
    const val VAULT = "Horizons_Aegis_Vault"
    const val FRONTIER = "Horizons_Aegis_Frontier"
    const val STONE = "Rock_Stone_Brick"

    const val STOPPED_PLACE = "horizons-aegis.stopped.place"
    const val STOPPED_REINFORCE = "horizons-aegis.stopped.reinforce"
    const val USE_NOT_YOURS = "horizons-aegis.use.notyours"
    const val NO_AEGIS = "No Aegis here."

    // A Citadel's repair item
    const val CITADEL_REPAIR = "Horizons_Reinforcement_Reinforced"

    // The Aegis under test, raised on a stone so there is room below it, and where its group's owner stands
    val PEDESTAL = pos(0, 1, 0)
    val BLOCK = pos(0, 2, 0)
    val OWNER_SPOT = pos(-2, 1, -3)

    // Where strangers start, outside the field
    val STRANGER_SPOT = pos(20, 1, 0)

    // Inside a Citadel's field, below it, and past its edge
    val INSIDE = pos(3, 3, 3)
    val BELOW = pos(3, 1, 3)
    val OUTSIDE = pos(18, 1, 0)

    // A Vault's field reaches 4 blocks every way: a spot beside it, the ground beneath that, and a spot past its reach
    val VAULT_BLOCK = pos(0, 1, 0)
    val VAULT_NEAR = pos(2, 1, 0)
    val VAULT_GROUND = pos(2, 0, 0)
    val VAULT_PAST = pos(7, 1, 0)

    // A Frontier's field is wide: a spot well inside it, and where a stranger stands next to that
    val FRONTIER_BLOCK = pos(0, 1, 0)
    val CLAIMED = pos(10, 1, 0)
    val CLAIMANT_SPOT = pos(12, 1, 3)

    // A second Aegis, farther than BLOCK from INSIDE but with INSIDE in its field, on its own pedestal
    val SECOND_PEDESTAL = pos(-4, 1, 0)
    val SECOND_BLOCK = pos(-4, 2, 0)

    // More spots inside a Citadel's field, nearer BLOCK than SECOND_BLOCK
    val INSIDE_2 = pos(3, 3, 2)
    val INSIDE_3 = pos(3, 3, 1)

    // Beside the Aegis, on its south (+Z) face
    val SOUTH_OF_BLOCK = pos(0, 2, 1)
}
