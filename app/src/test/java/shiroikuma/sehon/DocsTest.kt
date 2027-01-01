package shiroikuma.sehon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import shiroikuma.sehon.sk.SkFileKind
import shiroikuma.sehon.store.Docs

class DocsTest {
    /** A backup directory inside the library would show the reader every original as a second book. */
    @Test fun aDirectoryInsideAnotherIsToldByItsPath() {
        val library = "/storage/emulated/0/Books"
        assertTrue(Docs.inside(library, library)); assertTrue(Docs.inside("$library/", library)); assertTrue(Docs.inside("$library/old", library))
        assertTrue(Docs.inside("/storage/emulated/0/books/old", library))
        assertFalse(Docs.inside("/storage/emulated/0/Books 2", library)); assertFalse(Docs.inside("/storage/emulated/0", library))
    }

    @Test fun aBookIsToldByItsWholeName() {
        val names = listOf("a.pdf", "a.DJVU", "a.epub", "a.fb2.zip", "a.zip", "a.apk", "a.azw4", "a.txt")
        assertEquals(listOf("a.pdf", "a.DJVU", "a.epub", "a.fb2.zip", "a.azw4", "a.txt"), names.filter { SkFileKind.BOOK.takes(it) })
        assertTrue(SkFileKind.PICTURE.takes("a.JPG")); assertFalse(SkFileKind.PICTURE.takes("a.pdf"))
    }
}
