package net.civhorizons.horizons.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WelcomeTest {

    @Test
    fun `the book is written the way Books and Papers reads it, signed`() {
        val book = WelcomeBook("Hello", "Staff", listOf(WelcomeBookPage("One", "First <b>page</b>")))

        val data = book.toBookData("Alice")

        assertEquals("Hello", data.getString("Title").value)
        assertEquals("Staff", data.getString("Author").value)
        assertTrue(data.getBoolean("Signed").value)
        val page = data.getArray("Pages").single().asDocument()
        assertEquals("One", page.getString("Title").value)
        assertEquals("First <b>page</b>", page.getString("Content").value)
    }

    @Test
    fun `the player's name is filled in wherever the book asks for it`() {
        val data = WelcomeBook().toBookData("Alice")

        assertEquals("Welcome, Alice!", data.getString("Title").value)
        assertEquals("Welcome, Alice!", data.getArray("Pages").first().asDocument().getString("Title").value)
    }

    @Test
    fun `the default pages keep their paragraphs and lines, and join the lines within a paragraph`() {
        val paragraphs = WelcomeBook.DEFAULT_PAGES.first().content.split("\n\n")

        assertEquals(
            "Horizons is a <b>civilization server</b>: a shared world where players found towns and nations, " +
                "make their own laws, trade, and go to war. You protect what's yours yourself, with locks, walls " +
                "and allies.",
            paragraphs[0],
        )
        assertEquals(
            listOf(
                "It's a fresh take on the genre, built on three promises:",
                "<b>Simple rules, fair play.</b>",
                "<b>Community first.</b>",
                "<b>Radical transparency.</b>",
            ),
            paragraphs[1].lines(),
        )
        assertEquals("Thank you for helping us test it!", paragraphs[2])
    }

    @Test
    fun `a blank book item gives no book`() {
        assertNull(WelcomeConfig(bookItem = "").bookItemStack("Alice"))
    }

    @Test
    fun `the default book survives the config codec`() {
        val decoded = PlayerConfig.CODEC.decode(PlayerConfig.CODEC.encode(PlayerConfig()))!!.welcome

        assertEquals(WelcomeBook.DEFAULT_PAGES.map { it.title }, decoded.book.pages.map { it.title })
        assertEquals(WelcomeConfig.DEFAULT_BOOK_ITEM, decoded.bookItem)
    }
}
