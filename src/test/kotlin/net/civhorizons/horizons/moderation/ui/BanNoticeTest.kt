package net.civhorizons.horizons.moderation.ui

import com.hypixel.hytale.server.core.Message
import net.civhorizons.horizons.moderation.ModerationConfig
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Penalty
import java.util.Properties
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class BanNoticeTest {

    private val translations = Properties().apply {
        BanNoticeTest::class.java.getResourceAsStream("/Server/Languages/en-US/horizons-moderation.lang")!!
            .reader().use(::load)
    }
    private val text = ModerationText { translations.getProperty(it) }
    private val cheating = Offense("Cheating", "Using cheats", setOf(BanScope.GAME), listOf(Penalty.PermanentBan))

    private fun message(ban: Ban, appealUrl: String = "https://example.org/appeal"): Message =
        BanNotice(text, mapOf(cheating.id to cheating), appealUrl).message(ban, NOW)

    private fun ban(offense: String? = "Cheating", reason: String = "Seen flying", expiresAt: Long? = null) =
        Ban(
            UUID.randomUUID(), UUID.randomUUID(), "Alice", BanScope.GAME, offense, reason, "Secret", null, NOW,
            expiresAt,
        )

    private fun Message.text(): String = rawText.orEmpty() + children.joinToString("") { it.text() }

    @Test
    fun `it tells the offense, the reason, the end and how to appeal`() {
        val end = NOW + 7.days.inWholeMilliseconds

        assertEquals(
            """
            You are banned until 8 Jan 2027, 00:00 UTC (7 days left).
            Using cheats: Seen flying
            If you think this is wrong, appeal at example.org/appeal
            """.trimIndent(),
            message(ban(expiresAt = end)).text(),
        )
    }

    @Test
    fun `a permanent ban without a standard offense or a place to appeal leaves those out`() {
        assertEquals(
            "You are banned permanently.\nReason: Seen flying",
            message(ban(offense = null), appealUrl = "").text(),
        )
    }

    @Test
    fun `it stays small enough for Hytale to send, whatever the letters`() {
        listOf("cheating ", "\u4f5c\u5f0a ", "\ud83d\ude00").forEach { word ->
            val notice = message(ban(reason = word.repeat(500 / word.length)))

            assertTrue(notice.formattedMessage.computeSize() <= BanNotice.MAX_BYTES)
            assertTrue(notice.text().endsWith("example.org/appeal"))
            assertTrue(notice.text().lines().size <= 4)
        }
    }

    @Test
    fun `the longest reason staff can give is shown in full beside every standard offense`() {
        val reason = "reinforcements ".repeat(20).take(BanNotice.MAX_REASON - 1) + "."
        val offenses = ModerationConfig().readOffenses()

        offenses.keys.forEach { offense ->
            val notice = BanNotice(text, offenses, "https://example.org/appeal").message(ban(offense, reason), NOW)

            assertTrue(reason in notice.text().replace('\n', ' '), "Cut short for $offense")
        }
    }

    @Test
    fun `long text is broken into a few lines`() {
        val lines = BanNotice.wrap("word ".repeat(500)).lines()

        assertEquals(2, lines.size)
        assertTrue(lines.all { it.length <= 130 })
        assertTrue(lines.last().endsWith("\u2026"))
        assertEquals(listOf("x".repeat(130), "xx"), BanNotice.wrap("x".repeat(132)).lines())
        assertEquals("one two", BanNotice.wrap("one\ntwo "))
    }

    private companion object {
        // The start of 2027, in UTC
        const val NOW = 1_798_761_600_000L
    }
}
