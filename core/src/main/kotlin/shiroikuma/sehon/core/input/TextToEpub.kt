// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.input

import java.io.File
import java.io.IOException

/**
 * A plain text (".txt") as a plain EPUB. The text's paragraphs are found as the text itself
 * marks them: where its lines are long, a line is a paragraph; where they are cut short, a
 * paragraph ends at an empty line, or begins where a line is set in. Lines of one paragraph
 * are joined — by a space, by nothing between two signs of Chinese or Japanese writing.
 * No letter and no sign of the text is changed.
 */
object TextToEpub {
    private const val LONG = 120
    private val HEADING = Regex("^(chapter|part|book|kapitola|část|díl|kniha|kapitel|teil|chapitre|partie|livre|глава|часть|розділ|частина)\\b.{0,60}$|^第[0-9０-９一二三四五六七八九十百千]+[章部話回編篇節].{0,40}$", RegexOption.IGNORE_CASE)

    private fun wide(c: Char): Boolean = c in '\u3000'..'\u30ff' || c in '\u3400'..'\u4dbf' || c in '\u4e00'..'\u9fff' || c in '\uff00'..'\uffef'

    fun convert(source: File, target: File) {
        val text = TextCharset.text(source.readBytes()).replace("\r\n", "\n").replace('\r', '\n').replace('\u000C', '\n')
        val lines = text.split('\n')
        val full = lines.filter { it.isNotBlank() }
        if (full.isEmpty()) throw IOException("the file holds no text")
        val unwrapped = full.count { it.length > LONG } >= full.size * 0.2
        val indented = !unwrapped && full.count { it[0] == ' ' || it[0] == '\t' || it[0] == '\u3000' }.let { it > 0 && it >= full.size / 40 && it < full.size * 0.9 }
        val paragraphs = ArrayList<String>()
        val now = StringBuilder()
        fun end() { if (now.isNotEmpty()) { paragraphs.add(now.toString()); now.setLength(0) } }
        for (line in lines) {
            if (line.isBlank()) { end(); continue }
            if (unwrapped || (indented && (line[0] == ' ' || line[0] == '\t' || line[0] == '\u3000'))) end()
            val words = line.trim { it.isWhitespace() || it == '\u3000' }
            if (now.isNotEmpty() && !(wide(now.last()) && wide(words[0]))) now.append(' ')
            now.append(words)
        }
        end()
        val book = PlainEpub(source.name.substringBeforeLast('.'), "")
        val body = StringBuilder()
        paragraphs.forEach { p ->
            if (p.length <= 80 && HEADING.matches(p)) {
                val id = "skh" + (book.contents.size + 1)
                book.contents.add(p to id)
                body.append("<h2 id=\"").append(id).append("\">").append(PlainEpub.escape(p)).append("</h2>\n")
            } else body.append("<p>").append(PlainEpub.escape(p)).append("</p>\n")
        }
        book.write(target, body.toString())
    }
}
