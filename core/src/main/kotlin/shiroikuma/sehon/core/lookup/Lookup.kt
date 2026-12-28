// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.core.lookup

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.core.meta.Markup
import shiroikuma.sehon.core.xhtml.Entities

/** A catalogue the lookup asks. None needs a key or an account. */
enum class Source(val key: String) {
    /** openlibrary.org, the Internet Archive's catalogue: books of every language, with covers. */
    OPEN_LIBRARY("open_library"),
    /** The Deutsche Nationalbibliothek: everything published in German. */
    DNB("dnb"),
    /** NDL Search, of the National Diet Library: everything published in Japan. */
    NDL("ndl"),
    /** openBD, of 版元ドットコム and Calil: what Japan's publishers say of their own books. It knows a book by its ISBN alone. */
    OPENBD("openbd"),
}

/** What is asked: a book by its number, or — without one — by its title and its first author. */
class Query(isbn: String, title: String, author: String) {
    val isbn: String = Isbn.thirteen(isbn)
    val title: String = title.trim()
    val author: String = author.trim()
    val empty: Boolean get() = isbn.isEmpty() && title.isEmpty()
}

/** A book as a catalogue describes it; [cover] is the address of a picture of its cover, [page] of the catalogue's own page. */
class Found(val source: Source, val meta: BookMeta, val cover: String = "", val page: String = "")

/** What came back from an address: the status and the body; a status of 0 is no answer at all, with the reason as [said]. */
class Reply(val status: Int, val body: ByteArray, val said: String = "")

/** How one catalogue answered: its books, or why there are none — "http 503", "timeout", "unreadable". */
class Answer(val source: Source, val found: List<Found>, val trouble: String, val millis: Long)

/**
 * The lookup of a book's metadata in the catalogues. It runs only when 白い熊 taps "Look up",
 * and is the only thing in the app that uses the network. Nothing but the book's number, or
 * its title and author, is sent; no key, no account, and no contact details in the User-Agent.
 */
object Lookup {
    const val AGENT = "shiroikuma-sehon"
    private const val MOST = 5

    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    /** Fetches [url]; nothing is sent but the address and [AGENT]. */
    fun get(url: String): Reply = try {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 12_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", AGENT)
            c.setRequestProperty("Accept", "application/json, application/xml, text/xml, */*")
            val status = c.responseCode
            val stream = if (status in 200..299) c.inputStream else c.errorStream
            val body = stream?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(1 shl 14)
                while (true) { val n = input.read(buffer); if (n < 0) break; out.write(buffer, 0, n); if (out.size() > 8 shl 20) break }
                out.toByteArray()
            } ?: ByteArray(0)
            Reply(status, body)
        } finally { c.disconnect() }
    } catch (e: java.net.SocketTimeoutException) { Reply(0, ByteArray(0), "timeout")
    } catch (e: java.net.UnknownHostException) { Reply(0, ByteArray(0), "no network")
    } catch (e: Exception) { Reply(0, ByteArray(0), e.javaClass.simpleName) }

    /** Asks every catalogue of [sources] at once and waits for all of them. [get] is the way out to the network; [note] takes a line for the diagnostics. */
    fun run(query: Query, sources: List<Source>, get: (String) -> Reply = ::get, note: (String) -> Unit = {}): List<Answer> {
        if (query.empty || sources.isEmpty()) return emptyList()
        val pool = Executors.newFixedThreadPool(sources.size)
        try {
            val waiting = sources.map { source -> pool.submit(Callable { ask(source, query, get, note) }) }
            return waiting.mapIndexed { n, f -> runCatching { f.get(60, TimeUnit.SECONDS) }.getOrElse { Answer(sources[n], emptyList(), "timeout", 60_000) } }
        } finally { pool.shutdownNow() }
    }

    private fun ask(source: Source, query: Query, get: (String) -> Reply, note: (String) -> Unit): Answer {
        val started = System.currentTimeMillis()
        var trouble = ""
        var found = emptyList<Found>()
        // By the number first; where the catalogue does not know it, by title and author.
        val addresses = urls(source, query)
        // A catalogue that knows books by their number alone has nothing to be asked without one.
        if (addresses.isEmpty()) trouble = NEEDS_ISBN
        for (url in addresses) {
            val reply = get(url)
            if (reply.status !in 200..299) { trouble = if (reply.status == 0) reply.said else "http ${reply.status}"; note("${source.key} ${trouble} in ${System.currentTimeMillis() - started} ms"); continue }
            val text = String(reply.body, Charsets.UTF_8)
            found = try { parse(source, text) } catch (e: Exception) { trouble = "unreadable"; note("${source.key} unreadable: ${e.javaClass.simpleName} ${e.message}"); emptyList() }
            if (found.isNotEmpty()) { trouble = ""; break }
        }
        val millis = System.currentTimeMillis() - started
        note("${source.key} books=${found.size} trouble=${trouble.ifEmpty { "none" }} in $millis ms")
        return Answer(source, found.take(MOST), if (found.isEmpty()) trouble else "", millis)
    }

    /** The addresses to ask at [source], in order: the first that names a book is taken. */
    fun urls(source: Source, q: Query): List<String> {
        val words = q.title.isNotEmpty()
        return when (source) {
            Source.OPEN_LIBRARY -> listOfNotNull(
                q.isbn.takeIf { it.isNotEmpty() }?.let { "https://openlibrary.org/api/books?bibkeys=ISBN:$it&format=json&jscmd=details" },
                if (words) "https://openlibrary.org/search.json?title=${enc(q.title)}" + (if (q.author.isNotEmpty()) "&author=${enc(q.author)}" else "") +
                    "&limit=$MOST&fields=key,title,subtitle,author_name,first_publish_year,publisher,language,isbn,cover_i" else null,
            )
            Source.DNB -> listOfNotNull(
                q.isbn.takeIf { it.isNotEmpty() }?.let { "num=$it" },
                if (words) "tit=\"${q.title.replace("\"", " ")}\"" + (if (q.author.isNotEmpty()) " and per=\"${q.author.replace("\"", " ")}\"" else "") else null,
            ).map { "https://services.dnb.de/sru/dnb?version=1.1&operation=searchRetrieve&recordSchema=MARC21-xml&maximumRecords=$MOST&query=${enc(it)}" }
            Source.NDL -> listOfNotNull(
                q.isbn.takeIf { it.isNotEmpty() }?.let { "isbn=$it" },
                if (words) "title=${enc(q.title)}" + (if (q.author.isNotEmpty()) "&creator=${enc(q.author)}" else "") else null,
            ).map { "https://ndlsearch.ndl.go.jp/api/opensearch?cnt=$MOST&$it" }
            Source.OPENBD -> listOfNotNull(q.isbn.takeIf { it.isNotEmpty() }?.let { "https://api.openbd.jp/v1/get?isbn=$it" })
        }
    }

    fun parse(source: Source, text: String): List<Found> = when (source) {
        Source.OPEN_LIBRARY -> openLibrary(text)
        Source.DNB -> dnb(text)
        Source.NDL -> ndl(text)
        Source.OPENBD -> openBd(text)
    }

    /** Why a catalogue was not asked: it takes a number, and the query has none. */
    const val NEEDS_ISBN = "needs isbn"

    // ---- names, years, texts ---------------------------------------------------------------------

    private val DATES = Regex(",?\\s*\\(?\\d{3,4}\\s*[-–]\\s*(\\d{3,4})?\\)?\\.?\\s*$")
    private fun cjk(c: Char): Boolean = c in '\u3040'..'\u30ff' || c in '\u3400'..'\u9fff' || c in '\uf900'..'\ufaff'

    /** What a person did, as NDL's lists of authors end: "著", "[著]", "訳", "編" and the like. */
    private val ROLE = Regex(
        // Set apart from the name — by a space, a slash or a bracket —, or, for the words no name ends in, written onto it. "作", "文", "絵" and "画" end many a given name.
        "(?:(?:\\s+|\\s*[／/]\\s*|\\s*[\\[［(（])(編著|共著|共編|監訳|翻訳|監修|原作|解説|写真|著|作|編|訳|文|絵|画)[\\]］)）]?|(編著|共著|共編|監訳|翻訳|監修|原作|解説|写真|著|編|訳))$",
    )

    /** What the person named by [name] did, where the name says so; empty otherwise. */
    private fun role(name: String): String = ROLE.find(name.trim())?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }.orEmpty()
    private val NO_AUTHOR = setOf("訳", "監訳", "翻訳", "監修", "解説", "写真", "絵", "画")

    /** A person as a catalogue writes one — "Family, Given, 1875-1955" — as the form has them: "Given Family"; Japanese names without the comma. */
    fun person(name: String): String {
        var n = name.trim().replace(DATES, "").trim().trimEnd(',', ';', '.').trim()
        // "著", "訳", "編" and the like, as NDL's lists of authors end.
        n = n.replace(ROLE, "").trim()
        val parts = n.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size != 2) return n.replace(Regex("\\s+"), " ")
        return if (parts.all { p -> p.any(::cjk) }) parts[0] + parts[1] else parts[1] + " " + parts[0]
    }

    /** A text of a catalogue: the marks around an article that is not sorted by, and other control signs, taken out. */
    private fun clean(text: String): String = text.filter { it >= ' ' && it !in '\u007f'..'\u009f' }.replace(Regex("\\s+"), " ").trim().trimEnd('/', ':', ';', ',').trim()

    private fun meta(title: String, subtitle: String, authors: List<String>, language: String, date: String, publisher: String, series: String, index: String, isbn: String, description: String): BookMeta {
        val year = Markup.year(date)
        val day = Regex("\\d{4}-\\d{2}-\\d{2}").find(date)?.value
        return BookMeta(
            title = clean(title), subtitle = clean(subtitle), authors = authors.map(::person).filter { it.isNotEmpty() }.distinct(), language = if (language.isBlank()) "" else LanguageCodes.iso3(language),
            year = year, date = day ?: year?.toString().orEmpty(), publisher = clean(publisher), series = clean(series).removeSurrounding("[", "]"), seriesIndex = index.trim(), isbn = Isbn.thirteen(isbn), description = description.trim(),
        )
    }

    /** A title as a library's catalogue writes it, "Title : subtitle", taken apart — where the catalogue names no subtitle of its own. */
    private fun parted(title: String, subtitle: String): Pair<String, String> =
        if (subtitle.isBlank() && " : " in title) title.substringBefore(" : ") to title.substringAfter(" : ") else title to subtitle

    // ---- Open Library ----------------------------------------------------------------------------

    private fun openLibrary(text: String): List<Found> {
        val root = Json.parse(text) as? Map<*, *> ?: return emptyList()
        val docs = root["docs"]
        if (docs is List<*>) return docs.mapNotNull { d ->
            val title = Json.text(Json.at(d, "title")).ifEmpty { return@mapNotNull null }
            val languages = Json.list(Json.at(d, "language")).map(Json::text)
            val isbns = Json.list(Json.at(d, "isbn")).map(Json::text)
            val cover = Json.text(Json.at(d, "cover_i"))
            Found(
                Source.OPEN_LIBRARY,
                meta(title, Json.text(Json.at(d, "subtitle")), Json.list(Json.at(d, "author_name")).map(Json::text), languages.singleOrNull().orEmpty(), Json.text(Json.at(d, "first_publish_year")),
                    Json.text(Json.at(d, "publisher", 0)), "", "", if (isbns.size == 1) isbns[0] else "", ""),
                if (cover.isEmpty()) "" else "https://covers.openlibrary.org/b/id/$cover-L.jpg", "https://openlibrary.org" + Json.text(Json.at(d, "key")),
            )
        }
        // The answer by number: a book under the key that was asked.
        return root.entries.mapNotNull { (key, value) ->
            val d = Json.at(value, "details") ?: return@mapNotNull null
            val title = Json.text(Json.at(d, "title")).ifEmpty { return@mapNotNull null }
            val description = Json.at(d, "description").let { if (it is Map<*, *>) Json.text(it["value"]) else Json.text(it) }
            val cover = Json.text(Json.at(d, "covers", 0))
            val asked = key.toString().substringAfter(':')
            Found(
                Source.OPEN_LIBRARY,
                meta(title, Json.text(Json.at(d, "subtitle")), Json.list(Json.at(d, "authors")).map { Json.text(Json.at(it, "name")) }, Json.text(Json.at(d, "languages", 0, "key")).substringAfterLast('/'),
                    Json.text(Json.at(d, "publish_date")), Json.text(Json.at(d, "publishers", 0)), Json.text(Json.at(d, "series", 0)), "",
                    Json.text(Json.at(d, "isbn_13", 0)).ifEmpty { Json.text(Json.at(d, "isbn_10", 0)) }.ifEmpty { asked }, description),
                if (cover.isEmpty() || cover.startsWith("-")) "" else "https://covers.openlibrary.org/b/id/$cover-L.jpg", Json.text(Json.at(value, "info_url")).replace("http://", "https://"),
            )
        }
    }

    // ---- XML, as far as two catalogues need it ---------------------------------------------------

    private fun blocks(xml: String, name: String): List<Pair<String, String>> =
        Regex("<(?:[A-Za-z0-9_]+:)?$name\\b([^>]*)>(.*?)</(?:[A-Za-z0-9_]+:)?$name\\s*>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.groupValues[1] to it.groupValues[2] }.toList()

    private fun plain(xml: String): String = Entities.decode(xml.replace(Regex("<!\\[CDATA\\[(.*?)]]>", RegexOption.DOT_MATCHES_ALL)) { it.groupValues[1] }.replace(Regex("<[^>]*>"), "")).trim()

    // ---- Deutsche Nationalbibliothek: MARC 21 ----------------------------------------------------

    private fun dnb(text: String): List<Found> = blocks(text.substringAfter("<records", ""), "recordData").mapNotNull { (_, record) ->
        val fields = Regex("<(?:[A-Za-z0-9_]+:)?datafield\\b[^>]*\\btag=\"(\\d{3})\"[^>]*>(.*?)</(?:[A-Za-z0-9_]+:)?datafield\\s*>", RegexOption.DOT_MATCHES_ALL).findAll(record)
            .map { f -> f.groupValues[1] to Regex("<(?:[A-Za-z0-9_]+:)?subfield\\b[^>]*\\bcode=\"(.)\"[^>]*>(.*?)</(?:[A-Za-z0-9_]+:)?subfield\\s*>", RegexOption.DOT_MATCHES_ALL).findAll(f.groupValues[2]).map { it.groupValues[1] to plain(it.groupValues[2]) }.toList() }.toList()
        fun all(tag: String, code: String): List<String> = fields.filter { it.first == tag }.flatMap { f -> f.second.filter { it.first == code }.map { it.second } }
        fun one(tag: String, code: String): String = all(tag, code).firstOrNull().orEmpty()
        val title = one("245", "a").ifEmpty { return@mapNotNull null }
        // The author, and whoever else is named as one; a translator or the writer of an afterword is none.
        val authors = fields.filter { it.first == "100" || it.first == "700" }.filter { f -> f.first == "100" || f.second.any { it.first == "4" && it.second == "aut" } }.mapNotNull { f -> f.second.firstOrNull { it.first == "a" }?.second }
        val control = Regex("<(?:[A-Za-z0-9_]+:)?controlfield\\b[^>]*\\btag=\"001\"[^>]*>(.*?)<").find(record)?.groupValues?.get(1)?.trim().orEmpty()
        Found(
            Source.DNB,
            meta(title, one("245", "b"), authors, one("041", "a"), one("264", "c").ifEmpty { one("260", "c") }, one("264", "b").ifEmpty { one("260", "b") }, one("490", "a"), one("490", "v").filter { it.isDigit() || it == '.' },
                all("020", "a").firstOrNull { Isbn.valid(it) && Isbn.thirteen(it) == it.filter(Char::isDigit) } ?: all("020", "a").firstOrNull { Isbn.valid(it) }.orEmpty(), ""),
            "", if (control.isEmpty()) "" else "https://d-nb.info/$control",
        )
    }

    // ---- NDL Search: RSS with Dublin Core --------------------------------------------------------

    private fun ndl(text: String): List<Found> = blocks(text, "item").mapNotNull { (_, item) ->
        fun all(name: String): List<Pair<String, String>> = blocks(item, name).map { it.first to plain(it.second) }
        fun one(name: String): String = all(name).firstOrNull()?.second.orEmpty()
        val title = one("dc:title".substringAfter(':')).ifEmpty { return@mapNotNull null }
        val named = all("creator").map { it.second }.ifEmpty { one("author").split(',', '，').map { it.trim() } }.filter { it.isNotEmpty() }
        // Who translated, drew or oversaw is no author — unless nobody else is named.
        val creators = named.filter { role(it) !in NO_AUTHOR }.ifEmpty { named }
        val isbn = all("identifier").firstOrNull { it.first.contains("ISBN", ignoreCase = true) }?.second.orEmpty()
        Found(
            Source.NDL,
            meta(parted(title, "").first, parted(title, "").second, creators, one("language"), one("issued").ifEmpty { one("date") }.replace('.', '-'), one("publisher"), one("seriesTitle"), one("volume").filter { it.isDigit() || it == '.' }, isbn,
                // The item's "description" is the feed's own summary of the record — publisher, year, title again —, no description of the book.
                ""),
            "", one("link").ifEmpty { one("guid") },
        )
    }

    // ---- openBD: ONIX, as JSON -------------------------------------------------------------------

    private fun openBd(text: String): List<Found> = Json.list(Json.parse(text)).mapNotNull { book ->
        if (book !is Map<*, *>) return@mapNotNull null
        val detail = Json.at(book, "onix", "DescriptiveDetail")
        // A field of ONIX that may come more than once is a list where it does, and a single entry where it does not.
        fun many(value: Any?): List<Any?> = if (value is List<*>) value else listOfNotNull(value)
        val element = many(Json.at(detail, "TitleDetail", "TitleElement")).firstOrNull()
        val title = Json.text(Json.at(element, "TitleText", "content")).ifEmpty { Json.text(Json.at(book, "summary", "title")) }.ifEmpty { return@mapNotNull null }
        val people = many(Json.at(detail, "Contributor")).map { c -> Json.text(Json.at(c, "PersonName", "content")) to many(Json.at(c, "ContributorRole")).map(Json::text) }.filter { it.first.isNotEmpty() }
        // "A01" is the author; where no role is said, everybody named counts.
        val authors = people.filter { it.second.isEmpty() || "A01" in it.second }.ifEmpty { people }.map { it.first }
            .ifEmpty { listOf(Json.text(Json.at(book, "summary", "author"))).filter { it.isNotEmpty() } }
        val language = many(Json.at(detail, "Language")).firstOrNull { Json.text(Json.at(it, "LanguageRole")) == "01" }?.let { Json.text(Json.at(it, "LanguageCode")) }.orEmpty()
        val series = many(Json.at(detail, "Collection")).firstNotNullOfOrNull { c -> many(Json.at(c, "TitleDetail", "TitleElement")).map { Json.text(Json.at(it, "TitleText", "content")) }.firstOrNull { it.isNotEmpty() } }
            ?: Json.text(Json.at(book, "summary", "series"))
        val publishing = Json.at(book, "onix", "PublishingDetail")
        val publisher = Json.text(Json.at(publishing, "Imprint", "ImprintName")).ifEmpty { Json.text(Json.at(publishing, "Publisher", "PublisherName")) }.ifEmpty { Json.text(Json.at(book, "summary", "publisher")) }
        val digits = (many(Json.at(publishing, "PublishingDate")).map { Json.text(Json.at(it, "Date")) }.firstOrNull { it.isNotEmpty() } ?: Json.text(Json.at(book, "summary", "pubdate"))).filter { it.isDigit() }
        val date = when (digits.length) { 8 -> digits.substring(0, 4) + "-" + digits.substring(4, 6) + "-" + digits.substring(6); 6 -> digits.substring(0, 4) + "-" + digits.substring(4); else -> digits.take(4) }
        // The publisher's own words on the book: the long text before the short one; the list of contents is none.
        val texts = many(Json.at(book, "onix", "CollateralDetail", "TextContent")).associate { Json.text(Json.at(it, "TextType")) to Json.text(Json.at(it, "Text")) }
        val description = texts["03"].orEmpty().ifEmpty { texts["02"].orEmpty() }
        val isbn = Json.text(Json.at(book, "summary", "isbn")).ifEmpty { Json.text(Json.at(book, "onix", "RecordReference")) }
        val (main, sub) = parted(title, Json.text(Json.at(element, "Subtitle", "content")))
        Found(Source.OPENBD, meta(main, sub, authors, language, date, publisher, series, Json.text(Json.at(book, "summary", "volume")).filter { it.isDigit() || it == '.' }, isbn, description),
            Json.text(Json.at(book, "summary", "cover")), "")
    }
}
