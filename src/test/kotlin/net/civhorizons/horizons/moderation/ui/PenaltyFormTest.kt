package net.civhorizons.horizons.moderation.ui

import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Penalty
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class PenaltyFormTest {

    private val week = Penalty.TemporaryBan(7.days)

    @Test
    fun `nothing is picked beforehand when there is a choice`() {
        val scopes = setOf(BanScope.GAME, BanScope.DISCORD)
        val form = PenaltyForm(Offense("Spam", "Spam", scopes, listOf(Penalty.Warning, week)))
        assertNull(form.penalty)
        assertNull(form.scope)

        form.pickStandard(1)
        form.pickScope(BanScope.GAME_AND_DISCORD)
        assertEquals(week, form.penalty("3"))
        assertNull(form.scope)
    }

    @Test
    fun `an offense with one penalty and scope needs no choice`() {
        val form = PenaltyForm(Offense("Evasion", "Evasion", setOf(BanScope.GAME), listOf(Penalty.PermanentBan)))
        assertEquals(Penalty.PermanentBan, form.penalty)
        assertEquals(BanScope.GAME, form.scope)
        assertTrue(form.isBan)
    }

    @Test
    fun `a custom ban can have any whole number of days`() {
        val form = PenaltyForm(null)
        form.pickCustom(isBan = true)
        assertNull(form.penalty)
        form.pickLength(PenaltyForm.Length.OTHER)

        assertTrue(form.needsDays)
        assertEquals(Penalty.TemporaryBan(14.days), form.penalty(" 14 "))
        for (days in listOf(null, "", "0", "-1", "1.5", "a week", "100000")) assertNull(form.penalty(days), days)
    }

    @Test
    fun `a length picked for a ban is ignored once it's a warning`() {
        val form = PenaltyForm(null)
        form.pickCustom(isBan = true)
        form.pickLength(PenaltyForm.Length.OTHER)
        form.pickCustom(isBan = false)

        assertEquals(Penalty.Warning, form.penalty(""))
        assertFalse(form.isBan)
    }
}
