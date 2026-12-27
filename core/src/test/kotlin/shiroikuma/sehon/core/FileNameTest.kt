package shiroikuma.sehon.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.LanguageCodes

class FileNameTest {
    private val book = BookMeta(title = "Quiet harbour at dusk, the", authors = listOf("Ann Example", "Bob Sample"), tags = listOf("history", "Essays", "čeština"), language = "eng", year = 2024)

    @Test fun theTemplate() {
        assertEquals("Quiet harbour at dusk, the (Ann Example & Bob Sample) -- [06][607][007] (2024) Essays, history, čeština.epub", FileName.of(book, "epub"))
    }

    @Test fun theLanguageNumber() {
        assertEquals("677", LanguageCodes.number("cs"))
        assertEquals("677", LanguageCodes.number("cze"))
        assertEquals("677", LanguageCodes.number("ces"))
        assertEquals("007", LanguageCodes.number("en-GB"))
        assertEquals("107", LanguageCodes.number("ger"))
        assertEquals("227", LanguageCodes.number("ja"))
        assertEquals("000", LanguageCodes.number("ita"))
        assertEquals("000", LanguageCodes.number(""))
    }

    @Test fun aTableOfItsOwn() {
        val table = LanguageCodes.decode("ces=677, ita = 555 ,nonsense,=1,xx=")
        assertEquals(mapOf("ces" to "677", "ita" to "555"), table)
        assertEquals("555", LanguageCodes.number("it", table))
        assertEquals(LanguageCodes.DEFAULTS, LanguageCodes.decode(LanguageCodes.encode(LanguageCodes.DEFAULTS)))
        assertTrue(FileName.of(book.copy(language = "it"), "pdf", prefix = "[01]", table = table).contains("-- [01][555] (2024)"))
    }

    @Test fun forbiddenCharactersBecomeUnderscores() {
        val name = FileName.of(book.copy(title = "What? A/B: \"C\" <D> E+F | G\\H * I\tJ", authors = emptyList(), tags = emptyList(), year = null), "PDF")
        assertEquals("What_ A_B_ _C_ _D_ E_F _ G_H _ I_J () -- [06][607][007] ().pdf", name)
    }

    @Test fun tagsInCodePointOrder() {
        // "Z" (U+005A) before "a" (U+0061) before "é" (U+00E9) before "日" (U+65E5) before an astral character.
        val tags = listOf("日本", "éire", "apple", "Zebra", "\uD83D\uDCD6")
        assertTrue(FileName.of(book.copy(tags = tags), "epub").endsWith(" Zebra, apple, éire, 日本, \uD83D\uDCD6.epub"))
    }

    @Test fun aLongNameIsCutInTheMiddle() {
        val long = FileName.of(book.copy(title = "日本語の題名".repeat(40)), "epub")
        assertTrue(long.toByteArray().size <= FileName.LIMIT)
        assertTrue(long.startsWith("日本語の題名"))
        assertTrue(long.endsWith(" Essays, history, čeština.epub"))
        // One code point more would no longer fit.
        assertTrue(long.toByteArray().size > FileName.LIMIT - 4)
    }

    @Test fun aNameThatFitsIsLeftAlone() {
        val name = FileName.of(book, "epub")
        assertEquals(name, FileName.shorten(name.removeSuffix(".epub"), ".epub"))
    }
}
