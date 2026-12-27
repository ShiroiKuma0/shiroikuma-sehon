package shiroikuma.sehon.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import shiroikuma.sehon.core.input.BookKind

class BookKindTest {
    @Test fun byName() {
        assertEquals(BookKind.PDF, BookKind.of("A book.PDF"))
        assertEquals(BookKind.EPUB, BookKind.of("a.epub", "application/octet-stream"))
        assertEquals(BookKind.FB2_ZIP, BookKind.of("a.fb2.zip", "application/zip"))
        assertEquals(BookKind.FB2, BookKind.of("a.fb2"))
        assertEquals(BookKind.AZW3, BookKind.of("a.azw3"))
        assertEquals(BookKind.MOBI, BookKind.of("a.mobi"))
        assertEquals(BookKind.HTMLZ, BookKind.of("a.htmlz"))
        assertEquals(BookKind.HTML, BookKind.of("a.htm"))
        assertNull(BookKind.of("a.zip", "application/zip"))
        assertNull(BookKind.of("picture.jpg", "image/jpeg"))
    }

    @Test fun byTypeWhereTheNameSaysNothing() {
        assertEquals(BookKind.PDF, BookKind.of("document", "application/pdf"))
        assertEquals(BookKind.EPUB, BookKind.of("1234", "application/epub+zip"))
        assertEquals(BookKind.TXT, BookKind.of("notes", "text/plain; charset=utf-8"))
        assertEquals(BookKind.DOCX, BookKind.of("x", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
    }

    @Test fun whatIsSaved() {
        assertEquals("pdf", BookKind.PDF.output)
        assertEquals("epub", BookKind.FB2.output)
    }

    @Test fun theStemOfAName() {
        assertEquals("A book", BookKind.stem("A book.epub"))
        assertEquals("A book", BookKind.stem("A book.fb2.zip"))
        assertEquals("A. B. Book", BookKind.stem("A. B. Book.pdf"))
        assertEquals("no ending", BookKind.stem("no ending"))
    }
}
