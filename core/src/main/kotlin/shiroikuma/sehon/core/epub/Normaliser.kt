package shiroikuma.sehon.core.epub

import java.io.File
import java.time.ZonedDateTime
import java.util.Locale
import shiroikuma.sehon.core.css.CssScanner
import shiroikuma.sehon.core.css.DeclarationFilter
import shiroikuma.sehon.core.css.Rule
import shiroikuma.sehon.core.css.Selector
import shiroikuma.sehon.core.css.Sheet
import shiroikuma.sehon.core.css.StyleSettings
import shiroikuma.sehon.core.css.Tally
import shiroikuma.sehon.core.drm.DrmDetector
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.report.ChangeReport
import shiroikuma.sehon.core.xhtml.Doc
import shiroikuma.sehon.core.xhtml.Entities
import shiroikuma.sehon.core.xhtml.Kind
import shiroikuma.sehon.core.xhtml.Splitter
import shiroikuma.sehon.core.xhtml.Tag
import shiroikuma.sehon.core.xhtml.TextStats

/**
 * How a book is to come out: [lineHeight] of the page, [gap] above and below a paragraph and
 * [indent] of its first line in em, [limit] the largest text file in bytes, [contrast] the least
 * a colour must stand out from black. [cover] is a new cover as a JPEG, null to keep the book's
 * own. [flatten] is handed every PNG and gives back the picture on a white ground where it is
 * dark on a clear one, null to leave it. [note] takes a line for the diagnostics.
 */
class NormaliseOptions(
    val lineHeight: Double = 1.0, val gap: Double = 0.5, val indent: Double = 1.5, val limit: Int = 55 * 1024, val contrast: Double = 4.5,
    val maker: String = OpfWriter.MAKER, val now: ZonedDateTime = ZonedDateTime.now(),
    val cover: ByteArray? = null, val flatten: ((ByteArray) -> ByteArray?)? = null, val note: (String) -> Unit = {},
)

/**
 * Makes an EPUB one that reads well in 白い熊 書籍閲覧 on a black page: the base text without a
 * font, a size, a colour or margins of its own, no backgrounds, no fixed line heights, no
 * justified lines; the colours the book chose kept and made readable; no text file larger than
 * the limit, each entry of the contents at the start of a file; notes marked so that the reader
 * shows them where they are called; the package of version 3 with both tables of contents.
 *
 * The text is never rewritten: not a letter of it is changed, and the letters are counted before
 * and after. The source is only read.
 */
object Normaliser {
    /** The sheet the app adds to every book: the base of the page, under everything the book says itself. */
    const val SHEET = "shiroikuma-sehon.css"

    /** What the app writes into a sheet as a comment. */
    private const val MARK = "白い熊 製本"

    /** The class a "div" gets that is a paragraph. Without a hyphen: the reader's paged view counts one as a word more. */
    const val PARAGRAPH = "skp"

    private const val XHTML = "http://www.w3.org/1999/xhtml"
    private const val OPS = "http://www.idpf.org/2007/ops"
    private const val DOCTYPE = "<!DOCTYPE html>"
    private val ENCODING = Regex("encoding\\s*=\\s*[\"']([^\"']+)[\"']")
    private val SPACE = Regex("\\s+")
    private val HEADINGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")
    private val BODY_ATTRIBUTES = setOf("text", "link", "vlink", "alink", "background")
    private val NOTE_BLOCKS = setOf("p", "div", "li", "aside", "dd", "td", "section", "blockquote")
    private val URL = Regex("url\\(\\s*(\"[^\"]*\"|'[^']*'|[^)]*)\\s*\\)", RegexOption.IGNORE_CASE)
    private val CDATA = Regex("^(\\s*<!\\[CDATA\\[)(.*?)(]]>\\s*)$", RegexOption.DOT_MATCHES_ALL)
    private val DATA = Regex("^data:(image/[A-Za-z0-9.+-]+);base64,(.*)$", RegexOption.DOT_MATCHES_ALL)
    private val FONT_SIZES = mapOf("1" to "0.63em", "2" to "0.82em", "4" to "1.13em", "5" to "1.5em", "6" to "2em", "7" to "3em", "-2" to "0.63em", "-1" to "0.82em", "+1" to "1.13em", "+2" to "1.5em", "+3" to "2em", "+4" to "3em")

    private fun number(v: Double): String = String.format(Locale.ROOT, "%.2f", v).trimEnd('0').trimEnd('.')

    /** The sheet itself. It stands first, and with the least weight a rule can have, so that whatever the book still says wins over it. */
    fun sheet(o: NormaliseOptions): String =
        "/* $MARK */\nbody { margin: 0; padding: 0; line-height: ${number(o.lineHeight)}; font-family: sans-serif; text-align: left; }\n" +
            "p, .$PARAGRAPH { margin: ${number(o.gap)}em 0; text-indent: ${number(o.indent)}em; }\n"

    /** A text file of the book, cut into its pieces, and the files it comes out as. */
    private class Page(val item: Item, val doc: Doc) {
        val dir: String = Paths.dir(item.path)
        val ids = HashMap<String, Int>()
        var cuts: List<Int> = emptyList()
        var names: List<String> = listOf(item.path)
        val pieceOfId = HashMap<String, Int>()

        /** The file the piece at [token] comes out in. */
        fun piece(token: Int): Int { var n = 0; for (c in cuts) if (c <= token) n++ else break; return n }
    }

    private class StyleBlock(val page: Page, val token: Int, val sheet: Sheet, val head: String, val inner: String, val tail: String)
    private class Added(val id: String, val path: String, val mediaType: String, val bytes: ByteArray, val properties: Set<String> = emptySet())

    fun run(source: File, target: File, meta: BookMeta, o: NormaliseOptions = NormaliseOptions()): ChangeReport = EpubBook(source).use { book ->
        DrmDetector.check(book)?.let { throw EpubProblem(it, "the book is locked") }
        Work(book, meta, o).run(source, target)
    }

    private class Work(val book: EpubBook, val meta: BookMeta, val o: NormaliseOptions) {
        val pages = LinkedHashMap<String, Page>()
        val stats = TextStats()
        val sheets = LinkedHashMap<String, Sheet>()
        val blocks = ArrayList<StyleBlock>()
        val tally = Tally()
        val families = HashSet<String>()
        val added = ArrayList<Added>()
        val replaced = HashMap<String, ByteArray>()
        val takenPaths = HashSet<String>()
        val takenIds = HashSet<String>()
        var set = StyleSettings(o.contrast)
        val sheetPath = unique((if (book.opfDir.isEmpty()) "" else book.opfDir + "/") + SHEET)
        var inlineStyles = 0; var oldMarkup = 0; var paragraphs = 0; var emptyTags = 0; var dataImages = 0; var notes = 0; var tocNested = 0
        var fontFaces = 0; var repeated = 0L; var coverPage = false; var coverState = 0; var flattened = 0
        var coverId: String? = null

        var sharedStyles = 0
        val dataPaths = HashMap<String, String>()

        init {
            book.names.forEach { takenPaths.add(it.lowercase()) }
            book.items.forEach { takenIds.add(it.id) }
            // The old tables of contents go, and their names and ids are free again.
            val inSpine = book.spine.map { it.first.path }.toSet()
            listOfNotNull(book.ncxItem, book.navItem?.takeIf { it.path !in inSpine }).forEach { takenPaths.remove(it.path.lowercase()); takenIds.remove(it.id) }
        }

        /** A path no file of the book has, as near to [path] as can be. */
        fun unique(path: String): String {
            if (takenPaths.add(path.lowercase())) return path
            val stem = path.substringBeforeLast('.'); val ext = path.substringAfterLast('.', "")
            var n = 2
            while (true) { val p = "$stem-$n" + if (ext.isEmpty()) "" else ".$ext"; if (takenPaths.add(p.lowercase())) return p; n++ }
        }

        fun fresh(id: String): String { if (takenIds.add(id)) return id; var n = 2; while (!takenIds.add("$id-$n")) n++; return "$id-$n" }

        fun page(path: String?): Page? = path?.let { pages[it] ?: book.entry(it)?.let { e -> pages[e] } }

        /** The page and the element a link [href] written in [from] leads to; null for a link out of the book, or to no named place. */
        fun target(from: Page, href: String): Pair<Page, Int>? {
            val (path, fragment) = Paths.split(href.trim())
            if (fragment.isNullOrEmpty()) return null
            val to = if (path.isEmpty()) from else page(Paths.resolve(from.dir, path)) ?: return null
            val at = to.ids[fragment] ?: to.ids[Paths.decode(fragment)] ?: return null
            return to to at
        }

        fun run(source: File, target: File): ChangeReport {
            val started = System.nanoTime()
            // The old navigation document gives way to a new one, unless it is also a page of the book.
            val inSpine = book.spine.map { it.first.path }.toSet()
            book.items.filter { it.xhtml && !(it === book.navItem && it.path !in inSpine) }.forEach { item ->
                val text = book.text(item.path) ?: return@forEach
                pages.putIfAbsent(item.path, Page(item, Doc(Entities.numeric(text) ?: text)))
            }
            pages.values.forEach { p ->
                stats.add(p.doc)
                p.doc.tokens.forEachIndexed { i, t ->
                    if (t.kind == Kind.OPEN) {
                        p.doc.attr(i, "id")?.takeIf { it.isNotEmpty() }?.let { p.ids.putIfAbsent(it, i) }
                        if (t.name == "a") p.doc.attr(i, "name")?.takeIf { it.isNotEmpty() }?.let { p.ids.putIfAbsent(it, i) }
                    }
                }
            }
            val brokenBefore = pages.values.sumOf { p -> broken(p.doc, p.dir, p.item.path) { path, fragment -> page(path)?.let { fragment == null || fragment in it.ids || Paths.decode(fragment) in it.ids } ?: (book.entry(path) != null) } }
            val largestBefore = pages.values.maxOfOrNull { book.size(it.item.path).toInt() } ?: 0

            book.items.filter { it.css }.forEach { item -> book.text(item.path)?.let { sheets.putIfAbsent(item.path, CssScanner.parse(it)) } }
            pages.values.forEach { p ->
                p.doc.tokens.forEachIndexed { i, t ->
                    if (t.kind == Kind.RAW && i > 0 && p.doc.tokens[i - 1].name == "style") {
                        val raw = p.doc.source(i)
                        val m = CDATA.matchEntire(raw)
                        val inner = m?.groupValues?.get(2) ?: raw
                        blocks.add(StyleBlock(p, i, CssScanner.parse(inner), m?.groupValues?.get(1).orEmpty(), inner, m?.groupValues?.get(3).orEmpty()))
                    }
                }
            }
            val all = sheets.values + blocks.map { it.sheet }
            set = profile(all)
            all.forEach(::filter)
            pages.values.forEach(::edit)
            val fontFiles = fonts()
            blocks.forEach { b -> b.sheet.render().let { if (it != b.inner) b.page.doc.replace(b.token, b.head + it + b.tail) } }
            shareStyles()

            markNotes()
            var toc = book.toc.toMutableList()
            if (toc.isEmpty()) toc = fromHeadings()
            toc = nest(toc)
            cover()

            // Cutting: the places the contents lead to, then by size.
            val targets = HashMap<Page, ArrayList<Int>>()
            toc.asSequence().flatMap { it.all() }.forEach { e ->
                val p = page(e.path) ?: return@forEach
                targets.getOrPut(p) { ArrayList() }.add(e.fragment?.takeIf { it.isNotEmpty() }?.let { p.ids[it] ?: p.ids[Paths.decode(it)] } ?: -1)
            }
            pages.values.forEach { p ->
                val d = p.doc
                if (d.body < 0) return@forEach
                val overhead = d.bytes(0, d.bodyStart) + d.bytes(d.bodyEnd, d.tokens.size)
                // A link to a place in a file that is cut gets the name of the piece: it grows by that much at most.
                val own = Paths.encode(p.item.path.substringAfterLast('/')).length + 7
                val extra = IntArray(d.tokens.size)
                for (i in d.bodyStart until d.bodyEnd) {
                    val t = d.tokens[i]
                    if (t.kind != Kind.OPEN || (t.name != "a" && t.name != "area")) continue
                    val href = d.attr(i, "href")?.trim() ?: continue
                    val path = Paths.split(href).first
                    if (path.isEmpty()) { extra[i] = own; continue }
                    val to = page(Paths.resolve(p.dir, path) ?: continue) ?: continue
                    // The name is written anew, with what a link may not hold as it is put in "%" form.
                    extra[i] = maxOf(0, Paths.encode(to.item.path.substringAfterLast('/')).length - path.substringAfterLast('/').length) + 7
                }
                p.cuts = Splitter.cuts(d, targets[p].orEmpty(), o.limit, overhead, extra)
                if (p.cuts.isNotEmpty()) {
                    val stem = p.item.path.substringBeforeLast('.'); val ext = p.item.path.substringAfterLast('.', "xhtml")
                    p.names = listOf(p.item.path) + p.cuts.indices.map { unique("${stem}_sk%03d.$ext".format(it + 1)) }
                }
                val bounds = listOf(d.bodyStart) + p.cuts + listOf(d.bodyEnd)
                for (k in 0 until bounds.size - 1) for (i in bounds[k] until bounds[k + 1]) {
                    if (d.tokens[i].kind != Kind.OPEN) continue
                    d.attr(i, "id")?.takeIf { it.isNotEmpty() }?.let { p.pieceOfId.putIfAbsent(it, k) }
                    if (d.tokens[i].name == "a") d.attr(i, "name")?.takeIf { it.isNotEmpty() }?.let { p.pieceOfId.putIfAbsent(it, k) }
                }
            }
            pages.values.forEach(::fixLinks)

            // Writing.
            val out = LinkedHashMap<String, String>()
            pages.values.forEach { p -> render(p).forEachIndexed { k, text -> out[p.names[k]] = text } }
            // What came out is read once more, one file at a time: a large book's files are never all held in pieces at once.
            var textAfter = -repeated
            val idsAfter = HashMap<String, Set<String>>()
            out.forEach { (path, text) ->
                val d = Doc(text)
                textAfter += letters(d)
                idsAfter[path] = HashSet<String>().apply { d.tokens.forEachIndexed { i, t -> if (t.kind == Kind.OPEN) { d.attr(i, "id")?.let(::add); if (t.name == "a") d.attr(i, "name")?.let(::add) } } }
            }
            val brokenAfter = out.entries.sumOf { (path, text) -> broken(Doc(text), Paths.dir(path), path) { to, fragment -> idsAfter[to]?.let { fragment == null || fragment in it || Paths.decode(fragment) in it } ?: (book.entry(to) != null) } }
            val limitBytes = o.limit
            val sizes = out.values.map { Doc.utf8(it) }

            val place: (String?, String?) -> String? = { path, fragment -> page(path)?.let { pg -> pg.names[fragment?.let { f -> pg.pieceOfId[f] ?: pg.pieceOfId[Paths.decode(f)] } ?: 0] } ?: path }
            fun moved(entries: List<TocEntry>): MutableList<TocEntry> = entries.map { e -> TocEntry(e.title, place(e.path, e.fragment), e.fragment, moved(e.children)) }.toMutableList()
            val finalToc = moved(toc).ifEmpty { mutableListOf(TocEntry(FileName.title(meta), book.spine.firstOrNull()?.first?.path, null)) }
            val marks = (book.landmarks.ifEmpty { book.guide }).map { Landmark(it.type, it.title, place(it.path, it.fragment) ?: it.path, it.fragment) }
            val pageList = book.pages.map { TocEntry(it.title, place(it.path, it.fragment), it.fragment) }

            val navPath = unique((if (book.opfDir.isEmpty()) "" else book.opfDir + "/") + "nav.xhtml")
            val ncxPath = unique((if (book.opfDir.isEmpty()) "" else book.opfDir + "/") + "toc.ncx")
            val navId = fresh("nav"); val ncxId = fresh("ncx"); val sheetId = fresh("shiroikuma-sehon-css")
            val language = LanguageCodes.iso2(meta.language)
            val title = FileName.title(meta)

            EpubWriter(target).use { w ->
                w.put("META-INF/container.xml", EpubWriter.container(book.opfPath))
                encryption(fontFiles)?.let { w.put("META-INF/encryption.xml", it) }
                book.bytes("META-INF/com.apple.ibooks.display-options.xml")?.let { w.put("META-INF/com.apple.ibooks.display-options.xml", it) }
                w.put(book.opfPath, opf(fontFiles, navPath, navId, ncxPath, ncxId, sheetId, marks))
                w.put(navPath, NavWriter.nav(Paths.dir(navPath), title, language, finalToc, marks.filter { it.type.isNotEmpty() && it.path in out }, pageList.filter { it.path != null }))
                w.put(ncxPath, NavWriter.ncx(Paths.dir(ncxPath), title, language, book.uniqueId, finalToc, pageList.filter { it.path != null }))
                w.put(sheetPath, sheet(o))
                out.forEach { (path, text) -> w.put(path, text) }
                // A sheet of which nothing was kept stays, with a word in it: the pages name it, and an empty file is a fault to a strict program.
                sheets.forEach { (path, sheet) -> w.put(path, sheet.render().ifBlank { "/* $MARK */\n" }) }
                book.items.forEach { item ->
                    if (item.xhtml || item.css || item.path in fontFiles || item === book.ncxItem || item === book.navItem) return@forEach
                    var bytes = replaced[item.path] ?: book.bytes(item.path) ?: return@forEach
                    if (o.flatten != null && item.path !in replaced && item.id != coverId && (item.mediaType == "image/png" || item.path.endsWith(".png", true))) {
                        runCatching { o.flatten?.invoke(bytes) }.getOrNull()?.let { bytes = it; flattened++ }
                    }
                    w.put(item.path, bytes)
                }
                added.forEach { w.put(it.path, it.bytes) }
            }
            val report = ChangeReport(
                fonts = tally.fonts, fontFaces = fontFaces, fontFiles = fontFiles.size, sizes = tally.sizes, coloursRemoved = tally.coloursRemoved, coloursAdjusted = tally.coloursAdjusted,
                backgrounds = tally.backgrounds, lineHeights = tally.lineHeights, justified = tally.justified, important = tally.important, layout = tally.layout, spacing = tally.spacing,
                frames = tally.frames, inlineStyles = inlineStyles, oldMarkup = oldMarkup, paragraphs = paragraphs, emptyTags = emptyTags,
                filesBefore = pages.size, filesAfter = out.size, largestBefore = largestBefore, largestAfter = sizes.maxOrNull() ?: 0, oversize = sizes.count { it > limitBytes },
                notes = notes, tocEntries = finalToc.sumOf { it.all().count() }, tocNested = tocNested, dataImages = dataImages, flattened = flattened, cover = coverState, coverPage = coverPage,
                textBefore = stats.total, textAfter = textAfter, brokenBefore = brokenBefore, brokenAfter = brokenAfter, bytesBefore = source.length(), bytesAfter = target.length(),
            )
            o.note("normalised in ${(System.nanoTime() - started) / 1_000_000} ms: files ${report.filesBefore}→${report.filesAfter}, largest ${report.largestBefore}→${report.largestAfter}, base ${number(set.basePx)}px × ${number(set.scale)} in ${set.families.size} families, " +
                "text ${report.textBefore}→${report.textAfter}, links broken ${report.brokenBefore}→${report.brokenAfter}, ${report.encode()}")
            return report
        }

        /** The letters in the body of [d]. */
        fun letters(d: Doc): Long {
            if (d.body < 0) return 0
            var n = 0L
            for (i in d.bodyStart until d.bodyEnd) { val t = d.tokens[i]; if (t.kind == Kind.TEXT || t.kind == Kind.CDATA) for (k in t.start until t.end) if (!d.src[k].isWhitespace()) n++ }
            return n
        }

        /** How many links of [d] lead to a place of the book that [there] does not find. */
        fun broken(d: Doc, dir: String, self: String, there: (String, String?) -> Boolean): Int {
            var n = 0
            d.tokens.forEachIndexed { i, t ->
                if (t.kind != Kind.OPEN || t.name != "a") return@forEachIndexed
                val href = d.attr(i, "href")?.trim() ?: return@forEachIndexed
                val (path, fragment) = Paths.split(href)
                if (path.isEmpty()) { if (!fragment.isNullOrEmpty() && !there(self, fragment)) n++; return@forEachIndexed }
                val to = Paths.resolve(dir, path) ?: return@forEachIndexed
                if (!there(book.entry(to) ?: to, fragment?.takeIf { it.isNotEmpty() })) n++
            }
            return n
        }

        /**
         * What the book's base text is set in, read from the rules that carry it: its size — in
         * pixels where a rule fixes it, 16 otherwise, and as a share of what surrounds it — its
         * font families, its margins and its indent.
         */
        fun profile(all: List<Sheet>): StyleSettings {
            val fixed = ArrayList<Pair<Double, Double>>()
            val shares = ArrayList<Pair<Double, Double>>()
            val families = HashSet<String>()
            val spacing = HashMap<String, HashSet<String>>()
            fun space(name: String, value: String) { spacing.getOrPut(name) { HashSet() }.add(DeclarationFilter.plain(value)) }
            all.forEach { sheet ->
                sheet.rules().filter { it.at == null }.forEach { rule ->
                    val weight = Selector.all(rule.prelude).maxOfOrNull { s -> if (stats.subject(s).body) (if (s.subject.element == "body" || s.subject.element == "html") 1.0 else stats.share(s)) else 0.0 } ?: 0.0
                    if (weight < TextStats.SHARE) return@forEach
                    rule.declarations.forEach { d ->
                        when (d.name) {
                            "font-size" -> { DeclarationFilter.pixels(d.value)?.let { if (it in 6.0..40.0) fixed.add(weight to it) }; DeclarationFilter.share(d.value)?.let { if (it in 0.4..2.5) shares.add(weight to it) } }
                            "font-family" -> CssScanner.list(d.value).firstOrNull()?.let { families.add(DeclarationFilter.family(it)) }
                            "margin-top", "margin-bottom", "margin-left", "margin-right", "text-indent" -> space(d.name, d.value)
                            "margin" -> listOf("margin-top", "margin-right", "margin-bottom", "margin-left").forEachIndexed { k, name -> space(name, DeclarationFilter.side(d.value, k)) }
                        }
                    }
                }
            }
            // The rule that speaks for the base text: the narrowest one that still carries half the book, else the heaviest.
            fun pick(found: List<Pair<Double, Double>>): Double? = (found.filter { it.first >= 0.5 }.minByOrNull { it.first } ?: found.maxByOrNull { it.first })?.second
            return StyleSettings(o.contrast, pick(fixed) ?: 16.0, pick(shares) ?: 1.0, families, spacing)
        }

        /**
         * Rules that every file repeats in its own head go into one sheet that all of them name:
         * a file is then as large as its text, and the cut by size has room to work with. Only
         * where every such block of the book says the same; where they differ they stay, since
         * the reader's paged view applies every sheet of the book to every file.
         */
        fun shareStyles() {
            if (blocks.isEmpty()) return
            val texts = blocks.map { it.sheet.render() }
            if (texts.distinct().size != 1 || Doc.utf8(texts[0]) < 512) return
            val plain = blocks.all { b ->
                val d = b.page.doc
                val open = b.token - 1
                d.parent[open] == d.head && d.head >= 0 && d.attr(open, "media") == null && (d.attr(open, "type") ?: "text/css").equals("text/css", true) &&
                    b.token + 1 < d.tokens.size && d.tokens[b.token + 1].kind == Kind.CLOSE
            }
            if (!plain) return
            val path = unique((if (book.opfDir.isEmpty()) "" else book.opfDir + "/") + "shiroikuma-sehon-book.css")
            added.add(Added(fresh("shiroikuma-sehon-book-css"), path, "text/css", texts[0].toByteArray()))
            blocks.forEach { b ->
                val d = b.page.doc
                d.replace(b.token - 1, "<link rel=\"stylesheet\" type=\"text/css\" href=\"${OpfWriter.xml(Paths.relative(b.page.dir, path))}\"/>")
                d.replace(b.token, "")
                d.replace(b.token + 1, "")
            }
            sharedStyles = blocks.size
            o.note("styles: one block of ${Doc.utf8(texts[0])} bytes in ${blocks.size} files became a sheet")
        }

        /** Filters every rule of [sheet]. A rule whose selectors are of two kinds is cut in two. */
        fun filter(sheet: Sheet) {
            sheet.rules().toList().forEach { rule ->
                if (rule.at == "@page") { rule.gone = true; tally.layout++; return@forEach }
                if (rule.at != null) return@forEach
                val selectors = Selector.all(rule.prelude)
                if (selectors.isEmpty()) return@forEach
                val subjects = selectors.map(stats::subject)
                val results = subjects.map { s -> Tally().let { t -> DeclarationFilter.filter(rule.declarations, s, set, t) to t } }
                val base = subjects.indices.filter { subjects[it].body }
                val rest = subjects.indices.filter { !subjects[it].body }
                if (base.isEmpty() || rest.isEmpty() || DeclarationFilter.same(results[base[0]].first, results[rest[0]].first)) {
                    if (!DeclarationFilter.same(results[0].first, rule.declarations)) { rule.declarations = results[0].first; rule.changed = true }
                    tally.add(results[0].second)
                } else {
                    rule.prelude = rest.joinToString(", ") { selectors[it].text }
                    rule.declarations = results[rest[0]].first
                    rule.changed = true
                    tally.add(results[rest[0]].second)
                    rule.twin = Rule("", base.joinToString(", ") { selectors[it].text }, null, results[base[0]].first).apply { changed = true }
                    tally.add(results[base[0]].second)
                }
            }
        }

        /** Whether the "div" at [i] is a paragraph: it holds text and no block, and its classes are those of the base text. */
        fun paragraph(d: Doc, i: Int): Boolean {
            val classes = d.attr(i, "class")?.split(SPACE)?.filter { it.isNotEmpty() }.orEmpty()
            if (PARAGRAPH in classes || !stats.common(classes)) return false
            var has = false
            var j = i + 1
            val to = d.contentEnd(i)
            while (j < to) {
                val c = d.tokens[j]
                when (c.kind) {
                    Kind.TEXT, Kind.CDATA -> { if (!d.blank(j)) has = true; j++ }
                    Kind.OPEN -> {
                        if (c.name in Doc.BLOCK) return false
                        val e = maxOf(j + 1, d.end[j])
                        if (!has) for (k in j + 1 until minOf(e, to)) if (d.tokens[k].kind == Kind.TEXT && !d.blank(k)) { has = true; break }
                        j = e
                    }
                    else -> j++
                }
            }
            return has
        }

        /** Everything that is changed inside one document, but the cutting and the links. */
        fun edit(p: Page) {
            val d = p.doc
            val tokens = d.tokens
            // Up to here the pieces lie inside a drawing or a formula, which have rules of their own.
            var foreign = -1
            for (i in tokens.indices) {
                val t = tokens[i]
                when (t.kind) {
                    Kind.DOCTYPE -> if (d.source(i) != DOCTYPE) d.replace(i, DOCTYPE)
                    Kind.PI -> d.source(i).let { s -> if (s.startsWith("<?xml") && ENCODING.find(s)?.groupValues?.get(1)?.lowercase().let { it != null && it != "utf-8" && it != "utf8" }) d.replace(i, "<?xml version=\"1.0\" encoding=\"utf-8\"?>") }
                    Kind.OPEN -> {
                        if (i >= foreign) open(p, i)
                        if (!t.empty && (t.name == "svg" || t.name == "math" || t.name.startsWith("svg:") || t.name.startsWith("m:") || t.name.startsWith("mml:"))) foreign = maxOf(foreign, d.end[i])
                    }
                    // The end tag of an element that has no content — "<hr> </hr>", or a "</col>" that stands behind the rows of its table —
                    // closes nothing once the element is written closed.
                    Kind.CLOSE -> if (i >= foreign && t.name in Doc.VOID) d.replace(i, "")
                    else -> Unit
                }
            }
            val link = "<link rel=\"stylesheet\" type=\"text/css\" href=\"${OpfWriter.xml(Paths.relative(p.dir, sheetPath))}\"/>"
            when {
                d.head >= 0 && !tokens[d.head].empty -> d.insertBefore(d.head + 1, "\n$link")
                d.head >= 0 -> { d.tag(d.head).empty = false; d.append(d.head, "$link</head>") }
                d.html >= 0 -> d.append(d.html, "\n<head><title></title>$link</head>")
            }
        }

        fun open(p: Page, i: Int) {
            val d = p.doc
            val t = d.tokens[i]
            val name = t.name
            if (name == "basefont") { d.replace(i, ""); oldMarkup++; return }
            // The little picture a web page shows in its tab: no part of a book, and often written out in full in every file.
            if (name == "link" && d.attr(i, "rel")?.contains("icon", true) == true) {
                d.replace(i, "")
                if (!t.empty) d.closer[i].takeIf { it >= 0 }?.let { d.replace(it, "") }
                oldMarkup++
                return
            }
            var tag: Tag? = null
            fun tg(): Tag = tag ?: d.tag(i).also { tag = it }
            if (name == "html") {
                if (t.attrs.none { it.name == "xmlns" }) tg()["xmlns"] = XHTML
                if (t.attrs.none { it.name == "xmlns:epub" }) tg()["xmlns:epub"] = OPS
            }
            var fontSize: String? = null
            if (name == "font") {
                fontSize = FONT_SIZES[d.attr(i, "size")?.trim()]
                tg().name = "span"
                tg().remove("size"); tg().remove("face"); tg().remove("color")
                d.closer[i].takeIf { it >= 0 }?.let { d.replace(it, "</span>") }
                oldMarkup++
            }
            t.attrs.forEach { a ->
                val n = a.name.lowercase()
                if (n == "bgcolor" || n == "color" || n == "face" || (name == "body" && n in BODY_ATTRIBUTES) || (n == "align" && a.raw?.trim().equals("justify", true))) { if (tg().remove(a.name)) oldMarkup++ }
            }
            d.attr(i, "style")?.let { style ->
                val before = CssScanner.declarations(style)
                val counted = Tally()
                val after = DeclarationFilter.filter(before, stats.subject(name, style), set, counted)
                if (!DeclarationFilter.same(before, after)) {
                    if (after.isEmpty()) tg().remove("style") else tg()["style"] = CssScanner.inline(after)
                    inlineStyles++
                    tally.add(counted)
                }
                families.addAll(DeclarationFilter.families(after))
            }
            if (fontSize != null) tg()["style"] = listOfNotNull(tg()["style"]?.takeIf { it.isNotBlank() }, "font-size: $fontSize").joinToString("; ")
            if (name == "div" && !t.empty && d.body in 0 until i && paragraph(d, i)) { tg()["class"] = (d.attr(i, "class").orEmpty().trim() + " " + PARAGRAPH).trim(); paragraphs++ }
            if (name in Doc.VOID) {
                // An element that has no content is written closed, as XML wants it.
                // Its end tag, where the book wrote one, goes in [edit]: it would close nothing any more.
                if (!t.empty) tg().empty = true
            } else if (t.empty && ':' !in name && name != "head") {
                // An empty element written closed is an open one to a reader that takes the book for HTML: it gets its end tag.
                tg().empty = false
                d.append(i, "</" + tg().name + ">")
                emptyTags++
            }
            if (name == "img") d.attr(i, "src")?.let { src -> DATA.matchEntire(src.trim())?.let { m ->
                val bytes = runCatching { java.util.Base64.getMimeDecoder().decode(m.groupValues[2]) }.getOrNull() ?: return@let
                val type = m.groupValues[1].lowercase()
                val ext = when (type) { "image/jpeg", "image/jpg" -> "jpg"; "image/png" -> "png"; "image/gif" -> "gif"; "image/webp" -> "webp"; "image/svg+xml" -> "svg"; else -> return@let }
                dataImages++
                // The same picture written out twice is one file.
                val path = dataPaths.getOrPut(src.trim()) {
                    unique((if (book.opfDir.isEmpty()) "" else book.opfDir + "/") + "sk-image-%03d.$ext".format(dataPaths.size + 1)).also {
                        added.add(Added(fresh("sk-image-${dataPaths.size + 1}"), it, if (type == "image/jpg") "image/jpeg" else type, bytes))
                    }
                }
                tg()["src"] = Paths.relative(p.dir, path)
            } }
        }

        /** Takes out the "@font-face" rules that nothing names any more; gives the paths of the font files that go with them. */
        fun fonts(): Set<String> {
            val named = HashSet(families)
            val all = sheets.map { (path, sheet) -> Paths.dir(path) to sheet } + blocks.map { it.page.dir to it.sheet }
            all.forEach { (_, sheet) -> sheet.rules().filter { it.at == null && !it.gone }.forEach { named.addAll(DeclarationFilter.families(it.declarations)) } }
            val kept = HashSet<String>()
            all.forEach { (dir, sheet) ->
                sheet.rules().filter { it.at == "@font-face" }.forEach { rule ->
                    val family = rule.declarations.firstOrNull { it.name == "font-family" }?.let { DeclarationFilter.family(it.value) }
                    if (family == null || family !in named) { rule.gone = true; fontFaces++ }
                    else rule.declarations.filter { it.name == "src" }.forEach { d ->
                        URL.findAll(d.value).forEach { m -> Paths.resolve(dir, m.groupValues[1].trim().trim('"', '\''))?.let { kept.add((book.entry(it) ?: it).lowercase()) } }
                    }
                }
            }
            return book.items.filter { it.font && it.path.lowercase() !in kept }.map { it.path }.toSet()
        }

        /** What the book says of scrambled fonts, without the fonts that are gone; null where nothing is left to say. */
        fun encryption(gone: Set<String>): String? {
            val text = book.text("META-INF/encryption.xml") ?: return null
            var left = 0
            val out = Regex("<(?:[A-Za-z]+:)?EncryptedData\\b.*?</(?:[A-Za-z]+:)?EncryptedData\\s*>\\s*", RegexOption.DOT_MATCHES_ALL).replace(text) { m ->
                val uri = Regex("\\bURI\\s*=\\s*[\"']([^\"']+)[\"']").find(m.value)?.groupValues?.get(1)
                val path = uri?.let { Paths.resolve("", it) }?.let { book.entry(it) ?: it }
                if (path != null && path in gone) "" else { left++; m.value }
            }
            return if (left == 0) null else out
        }

        // ---- notes ----

        fun block(d: Doc, i: Int): Int { var p = i; while (p >= 0 && d.tokens[p].name !in Doc.BLOCK) p = d.parent[p]; return p }

        fun lettersIn(d: Doc, open: Int, cap: Int): Int {
            var n = 0
            for (j in open + 1 until d.contentEnd(open)) { val t = d.tokens[j]; if (t.kind == Kind.TEXT) { n += t.end - t.start; if (n > cap) return n } }
            return n
        }

        /**
         * A link and the place it leads to that point at each other are a note and its call: the
         * call gets the mark the reader shows a note for, and the note the mark that says how much
         * of the page is the note. Only a short call inside running text counts, and only a note
         * that stands in a block of its own.
         */
        fun markNotes() {
            class Call(val page: Page, val link: Int, val to: Page, val target: Int, val container: Int)
            val order = HashMap<Page, Int>()
            book.spine.forEachIndexed { n, (item, _) -> pages[item.path]?.let { order.putIfAbsent(it, n) } }
            val calls = ArrayList<Call>()
            pages.values.forEach { p ->
                val d = p.doc
                if (d.body < 0) return@forEach
                for (i in d.bodyStart until d.bodyEnd) {
                    val t = d.tokens[i]
                    if (t.kind != Kind.OPEN || t.name != "a" || t.empty) continue
                    val (to, at) = target(p, d.attr(i, "href") ?: continue) ?: continue
                    // The call stands before its note.
                    if (if (to === p) at <= i else (order[to] ?: Int.MAX_VALUE) <= (order[p] ?: Int.MAX_VALUE)) continue
                    val label = EpubBook.text(d, i)
                    if (label.isEmpty() || label.length > 10) continue
                    val own = block(d, i)
                    if (own < 0 || d.tokens[own].name in HEADINGS) continue
                    val raised = (i + 1 until d.contentEnd(i)).any { d.tokens[it].name == "sup" } || generateSequence(d.parent[i]) { d.parent[it].takeIf { p2 -> p2 >= 0 } }.take(3).any { it >= 0 && d.tokens[it].name == "sup" }
                    if (!raised && lettersIn(d, own, 400) < label.length + 20) continue
                    // The note: the nearest block around the place, and no heading on the way.
                    val td = to.doc
                    var c = at
                    var heading = false
                    while (c >= 0 && td.tokens[c].name !in NOTE_BLOCKS) { if (td.tokens[c].name in HEADINGS) heading = true; c = td.parent[c] }
                    if (c < 0 || heading || c == td.body || lettersIn(td, c, 6000) > 6000) continue
                    // It leads back to where it was called.
                    val back = (c until td.end[c]).any { k ->
                        val b = td.tokens[k]
                        if (b.kind != Kind.OPEN || b.name != "a") return@any false
                        val (bp, s) = target(to, td.attr(k, "href") ?: return@any false) ?: return@any false
                        bp === p && (s == i || (s < i && d.end[s] > i && i - s <= 6) || (s > i && s < d.end[i]) || (kotlin.math.abs(s - i) <= 8 && block(d, s) == own))
                    }
                    if (back) calls.add(Call(p, i, to, at, c))
                }
            }
            val places = calls.groupBy { it.to to it.container }.mapValues { (_, list) -> list.map { it.target }.distinct().size }
            calls.forEach { c ->
                // A block that holds several notes would be shown whole for each of them: it is left as it is.
                if (places.getValue(c.to to c.container) > 1) return@forEach
                val link = c.page.doc.tag(c.link)
                val types = link["epub:type"].orEmpty().split(SPACE).filter { it.isNotEmpty() }
                if ("noteref" !in types) link["epub:type"] = (types + "noteref").joinToString(" ")
                val note = c.to.doc.tag(c.container)
                if (!note.has("epub:type")) note["epub:type"] = "footnote"
                notes++
            }
        }

        // ---- contents ----

        /** The heading that stands first where [e] leads: its text, and its level. Null where no heading stands there. */
        fun lead(e: TocEntry): Pair<String, Int>? {
            val p = page(e.path) ?: return null
            val d = p.doc
            if (d.body < 0) return null
            var i = e.fragment?.takeIf { it.isNotEmpty() }?.let { p.ids[it] ?: p.ids[Paths.decode(it)] } ?: d.bodyStart
            // The place may stand inside the heading.
            generateSequence(i) { d.parent[it].takeIf { p2 -> p2 >= 0 } }.take(4).firstOrNull { d.tokens[it].name in HEADINGS }?.let { return EpubBook.text(d, it) to (d.tokens[it].name[1] - '0') }
            var text = 0
            val to = minOf(d.bodyEnd, i + 60)
            while (i < to) {
                val t = d.tokens[i]
                if (t.kind == Kind.OPEN && t.name in HEADINGS) return EpubBook.text(d, i) to (t.name[1] - '0')
                if (t.kind == Kind.TEXT && !d.blank(i)) { text += t.end - t.start; if (text > 200) return null }
                i++
            }
            return null
        }

        /**
         * A table of contents that lists everything on one level gets a second one from the
         * headings. Where the entries of a work all begin with the same heading — the work's name
         * above each of its chapters — they go under an entry of that name. Otherwise an entry
         * whose heading is a lower one goes under the entry before it whose heading is higher.
         * Only where that leaves three or more entries at the top.
         */
        fun nest(toc: MutableList<TocEntry>): MutableList<TocEntry> {
            if (toc.size < 12 || toc.any { it.children.isNotEmpty() }) return toc
            val leads = toc.map(::lead)
            fun fold(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
            // The name a run of entries stands under: a heading that is not the entry's own title.
            val over = toc.indices.map { n -> leads[n]?.first?.takeIf { it.isNotBlank() && fold(it) != fold(toc[n].title) } }
            val grouped = ArrayList<TocEntry>()
            var under = 0
            var groups = 0
            var n = 0
            while (n < toc.size) {
                var m = n + 1
                while (over[n] != null && m < toc.size && over[m] == over[n]) m++
                if (m - n >= 2) {
                    grouped.add(TocEntry(over[n]!!, toc[n].path, toc[n].fragment, (n until m).map { toc[it] }.toMutableList()))
                    under += m - n; groups++
                } else grouped.add(toc[n])
                n = m
            }
            o.note("contents: ${toc.size} entries on one level; under a shared heading $under in $groups groups; by level ${leads.groupingBy { it?.second ?: 0 }.eachCount().toSortedMap()}")
            if (groups >= 3 && grouped.size >= 3 && under * 2 >= toc.size) { tocNested = under; return grouped }

            val levels = leads.map { it?.second ?: 0 }
            val known = levels.filter { it > 0 }
            if (known.size < toc.size * 0.8 || known.distinct().size < 2) return toc
            val out = ArrayList<TocEntry>()
            val stack = ArrayList<Pair<Int, TocEntry>>()
            var last = known.min()
            under = 0
            toc.forEachIndexed { k, e ->
                val l = levels[k].takeIf { it > 0 } ?: last
                last = l
                val copy = TocEntry(e.title, e.path, e.fragment)
                while (stack.isNotEmpty() && stack.last().first >= l) stack.removeAt(stack.size - 1)
                if (stack.isEmpty()) out.add(copy) else { stack.last().second.children.add(copy); under++ }
                stack.add(l to copy)
            }
            if (out.size < 3 || under < 3) return toc
            tocNested = under
            return out
        }

        /** A book without a table of contents gets one from its first and second level of headings. */
        fun fromHeadings(): MutableList<TocEntry> {
            val out = ArrayList<TocEntry>()
            var n = 0
            book.spine.forEach { (item, _) ->
                val p = pages[item.path] ?: return@forEach
                val d = p.doc
                if (d.body < 0) return@forEach
                for (i in d.bodyStart until d.bodyEnd) {
                    val t = d.tokens[i]
                    if (t.kind != Kind.OPEN || (t.name != "h1" && t.name != "h2")) continue
                    val title = EpubBook.text(d, i)
                    if (title.isEmpty()) continue
                    val id = d.attr(i, "id")?.takeIf { it.isNotEmpty() } ?: run { n++; var id = "sk-h$n"; while (id in p.ids) { n++; id = "sk-h$n" }; d.tag(i)["id"] = id; p.ids[id] = i; id }
                    out.add(TocEntry(title, item.path, id))
                }
            }
            return out
        }

        // ---- cover ----

        /** Finds the cover, puts a new one in its place where one was chosen, and makes a cover page that wraps the picture in a drawing a plain one. */
        fun cover() {
            val byId = book.items.associateBy { it.id }
            fun firstImage(p: Page): Item? {
                val d = p.doc
                for (i in d.tokens.indices) {
                    val t = d.tokens[i]
                    if (t.kind != Kind.OPEN) continue
                    val href = when (t.name) { "img" -> d.attr(i, "src"); "image", "svg:image" -> d.attr(i, "xlink:href") ?: d.attr(i, "href"); else -> null } ?: continue
                    Paths.resolve(p.dir, Paths.split(href).first)?.let { path -> book.items.firstOrNull { it.path == (book.entry(path) ?: path) && it.image } }?.let { return it }
                }
                return null
            }
            val coverPagePath = (book.landmarks + book.guide).firstOrNull { it.type.equals("cover", true) }?.path
            val meta0 = book.opf.tokens.indices.firstOrNull { book.opf.tokens[it].kind == Kind.OPEN && book.opf.tokens[it].name.substringAfter(':') == "meta" && book.opf.attr(it, "name") == "cover" }?.let { book.opf.attr(it, "content") }
            val image = book.items.firstOrNull { "cover-image" in it.properties && it.image }
                ?: meta0?.let { c -> byId[c] ?: book.items.firstOrNull { it.href == c } }?.takeIf { it.image }
                ?: page(coverPagePath)?.let(::firstImage)
            val raster = image?.takeIf { it.mediaType != "image/svg+xml" }
            var newPath: String? = null
            if (o.cover != null) {
                coverState = 2
                if (raster != null && (raster.mediaType == "image/jpeg" || raster.mediaType == "image/jpg")) { replaced[raster.path] = o.cover; coverId = raster.id }
                else {
                    val dir = raster?.let { Paths.dir(it.path) } ?: book.opfDir
                    val path = unique((if (dir.isEmpty()) "" else "$dir/") + "sk-cover.jpg")
                    val id = fresh("sk-cover")
                    added.add(Added(id, path, "image/jpeg", o.cover, setOf("cover-image")))
                    coverId = id
                    newPath = path
                    // Where the old picture is shown, the new one is.
                    if (raster != null) pages.values.forEach { p ->
                        val d = p.doc
                        d.tokens.forEachIndexed { i, t ->
                            if (t.kind != Kind.OPEN) return@forEachIndexed
                            val attribute = when (t.name) { "img" -> "src"; "image", "svg:image" -> if (d.attr(i, "xlink:href") != null) "xlink:href" else "href"; else -> return@forEachIndexed }
                            val href = d.attr(i, attribute) ?: return@forEachIndexed
                            if (Paths.resolve(p.dir, href)?.let { book.entry(it) ?: it } == raster.path) d.tag(i)[attribute] = Paths.relative(p.dir, path)
                        }
                    }
                }
            } else if (raster != null) { coverState = 1; coverId = raster.id }
            val shown = newPath ?: raster?.path ?: return
            // A page that is nothing but a drawing around the cover becomes the picture itself.
            val p = page(coverPagePath) ?: book.spine.firstOrNull()?.let { pages[it.first.path] } ?: return
            val d = p.doc
            if (d.body < 0 || letters(d) > 0) return
            val svg = (d.bodyStart until d.bodyEnd).firstOrNull { d.tokens[it].kind == Kind.OPEN && (d.tokens[it].name == "svg" || d.tokens[it].name == "svg:svg") } ?: return
            val pictures = (svg until d.end[svg]).filter { d.tokens[it].kind == Kind.OPEN && d.tokens[it].name.substringAfter(':') == "image" }
            if (pictures.size != 1 || (d.bodyStart until d.bodyEnd).any { d.tokens[it].kind == Kind.OPEN && d.tokens[it].name == "img" }) return
            val href = d.attr(pictures[0], "xlink:href") ?: d.attr(pictures[0], "href") ?: return
            val path = Paths.resolve(p.dir, href)?.let { book.entry(it) ?: it } ?: return
            if (path != shown && path != raster?.path) return
            // The places links lead to stay, on the new page.
            val ids = (d.bodyStart until d.bodyEnd).filter { d.tokens[it].kind == Kind.OPEN }.flatMap { i -> listOfNotNull(d.attr(i, "id"), d.attr(i, "name")?.takeIf { d.tokens[i].name == "a" }) }.filter { it.isNotEmpty() }.distinct()
            for (i in d.bodyStart until d.bodyEnd) d.replace(i, "")
            d.replace(
                d.bodyStart,
                "\n<div" + (ids.firstOrNull()?.let { " id=\"${OpfWriter.xml(it)}\"" } ?: "") + " style=\"text-align: center; text-indent: 0\">" + ids.drop(1).joinToString("") { "<span id=\"${OpfWriter.xml(it)}\"></span>" } +
                    "<img src=\"${OpfWriter.xml(Paths.relative(p.dir, shown))}\" alt=\"\" style=\"max-width: 100%\"/></div>\n",
            )
            coverPage = true
        }

        // ---- links, pieces, package ----

        /** Leads every link to the file its place came out in. */
        fun fixLinks(p: Page) {
            val d = p.doc
            d.tokens.forEachIndexed { i, t ->
                if (t.kind != Kind.OPEN || (t.name != "a" && t.name != "area")) return@forEachIndexed
                val href = d.attr(i, "href")?.trim() ?: return@forEachIndexed
                val (path, fragment) = Paths.split(href)
                val to = if (path.isEmpty()) p else page(Paths.resolve(p.dir, path) ?: return@forEachIndexed) ?: return@forEachIndexed
                if (to.cuts.isEmpty()) return@forEachIndexed
                val piece = fragment?.takeIf { it.isNotEmpty() }?.let { to.pieceOfId[it] ?: to.pieceOfId[Paths.decode(it)] } ?: if (path.isEmpty() && fragment.isNullOrEmpty()) return@forEachIndexed else 0
                val mine = if (d.body in 0 until i) p.piece(i) else 0
                val wanted = when {
                    to === p && piece == mine && path.isEmpty() -> return@forEachIndexed
                    path.isEmpty() -> Paths.encode(to.names[piece].substringAfterLast('/')) + "#" + fragment
                    else -> path.substringBeforeLast('/', "").let { if (it.isEmpty() && '/' !in path) "" else "$it/" } + Paths.encode(to.names[piece].substringAfterLast('/')) + (fragment?.let { "#$it" } ?: "")
                }
                if (wanted != href) d.tag(i)["href"] = wanted
            }
        }

        /** The files [p] comes out as. */
        fun render(p: Page): List<String> {
            val d = p.doc
            if (p.cuts.isEmpty()) return listOf(StringBuilder().also { d.render(0, d.tokens.size, it) }.toString())
            val head = StringBuilder().also { d.render(0, d.bodyStart, it) }
            val tail = StringBuilder().also { d.render(d.bodyEnd, d.tokens.size, it) }
            val bounds = listOf(d.bodyStart) + p.cuts + listOf(d.bodyEnd)
            return (0 until bounds.size - 1).map { k ->
                val out = StringBuilder(head)
                val from = bounds[k]; val to = bounds[k + 1]
                if (k > 0) {
                    out.append('\n')
                    d.ancestors(from, d.body).forEach { a ->
                        out.append(d.reopened(a))
                        // A table that goes on brings its head along.
                        if (d.tokens[a].name == "table") EpubBook.children(d, a).firstOrNull { d.tokens[it].name == "thead" && d.end[it] <= from }?.let { th ->
                            d.render(th, d.end[th], out)
                            for (j in th until d.end[th]) { val t = d.tokens[j]; if (t.kind == Kind.TEXT) for (c in t.start until t.end) if (!d.src[c].isWhitespace()) repeated++ }
                        }
                    }
                }
                d.render(from, to, out)
                if (to < d.bodyEnd) { d.ancestors(to, d.body).asReversed().forEach { a -> out.append("</").append(d.tag(a).name).append('>') }; out.append('\n') }
                out.append(tail)
                out.toString()
            }
        }

        /** What a piece of [p] holds that the package must say of it. */
        fun properties(p: Page, k: Int): Set<String> {
            val d = p.doc
            val out = LinkedHashSet(p.item.properties - setOf("nav", "svg", "mathml", "scripted"))
            val bounds = listOf(0) + p.cuts + listOf(d.tokens.size)
            for (i in bounds[k] until bounds[k + 1]) {
                val t = d.tokens[i]
                if (t.kind != Kind.OPEN) continue
                when { t.name == "svg" || t.name == "svg:svg" -> out.add("svg"); t.name == "math" || t.name.endsWith(":math") -> out.add("mathml"); t.name == "script" -> out.add("scripted") }
            }
            return out
        }

        fun opf(gone: Set<String>, navPath: String, navId: String, ncxPath: String, ncxId: String, sheetId: String, marks: List<Landmark>): String = buildString {
            val opf = book.opf
            fun local(i: Int) = opf.tokens[i].name.substringAfter(':')
            val pkg = opf.tokens.indices.firstOrNull { opf.tokens[it].kind == Kind.OPEN && local(it) == "package" }
            val head = pkg?.let { opf.tag(it) } ?: Tag("package", ArrayList(), false)
            head["version"] = "3.0"
            if (!head.has("xmlns")) head["xmlns"] = "http://www.idpf.org/2007/opf"
            if (!head.has("unique-identifier")) head["unique-identifier"] = "sk-uid"
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n").append(head.render()).append('\n')
            append(OpfWriter.metadata(opf, meta, true, o.maker, o.now, coverId, strip = !book.version.startsWith("3"))).append('\n')
            fun item(id: String, path: String, type: String, properties: Set<String>, more: Map<String, String> = emptyMap()) {
                append("    <item id=\"${OpfWriter.xml(id)}\" href=\"${OpfWriter.xml(Paths.relative(book.opfDir, path))}\" media-type=\"${OpfWriter.xml(type)}\"")
                more.forEach { (k, v) -> if (k != "id" && k != "href" && k != "media-type" && k != "properties") append(" $k=\"${OpfWriter.xml(v)}\"") }
                if (properties.isNotEmpty()) append(" properties=\"${properties.joinToString(" ")}\"")
                append("/>\n")
            }
            append("  <manifest>\n")
            // The paged view of the reader takes the sheets in the order they stand here: ours first.
            item(sheetId, sheetPath, "text/css", emptySet())
            val pieceIds = HashMap<Page, List<String>>()
            book.items.forEach { it0 ->
                when {
                    it0.path in gone || it0 === book.ncxItem -> Unit
                    it0.xhtml -> pages[it0.path]?.takeIf { it.item === it0 }?.let { p ->
                        val ids = p.names.indices.map { k -> if (k == 0) it0.id else fresh(it0.id + "-sk$k") }
                        pieceIds[p] = ids
                        p.names.forEachIndexed { k, path -> item(ids[k], path, "application/xhtml+xml", properties(p, k), it0.attrs) }
                    }
                    else -> item(it0.id, it0.path, it0.mediaType.ifEmpty { "application/octet-stream" }, (it0.properties - "cover-image") + (if (it0.id == coverId) setOf("cover-image") else emptySet()), it0.attrs)
                }
            }
            added.forEach { item(it.id, it.path, it.mediaType, it.properties) }
            item(navId, navPath, "application/xhtml+xml", setOf("nav"))
            item(ncxId, ncxPath, "application/x-dtbncx+xml", emptySet())
            append("  </manifest>\n  <spine toc=\"$ncxId\"")
            book.spineAttrs.forEach { (k, v) -> if (k != "toc") append(" $k=\"${OpfWriter.xml(v)}\"") }
            append(">\n")
            book.spine.forEach { (it0, attrs) ->
                val p = pages[it0.path] ?: return@forEach
                pieceIds[p]?.forEachIndexed { k, id ->
                    append("    <itemref idref=\"${OpfWriter.xml(id)}\"")
                    attrs.forEach { (a, v) -> if (a != "idref" && (a != "id" || k == 0)) append(" $a=\"${OpfWriter.xml(v)}\"") }
                    append("/>\n")
                }
            }
            append("  </spine>\n")
            val guide = book.guide.ifEmpty { marks.filter { it.type.isNotEmpty() } }
            if (guide.isNotEmpty()) {
                append("  <guide>\n")
                guide.forEach { g ->
                    val to = page(g.path)?.let { pg -> pg.names[g.fragment?.let { f -> pg.pieceOfId[f] } ?: 0] } ?: g.path
                    append("    <reference type=\"${OpfWriter.xml(g.type)}\" title=\"${OpfWriter.xml(g.title)}\" href=\"${OpfWriter.xml(Paths.relative(book.opfDir, to) + (g.fragment?.let { "#$it" } ?: ""))}\"/>\n")
                }
                append("  </guide>\n")
            }
            append("</package>\n")
        }
    }
}
