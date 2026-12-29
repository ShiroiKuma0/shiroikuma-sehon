package shiroikuma.sehon.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile
import shiroikuma.sehon.core.epub.EpubBook
import shiroikuma.sehon.core.epub.EpubProblem
import shiroikuma.sehon.core.epub.EpubTrouble
import shiroikuma.sehon.core.input.BookKind
import shiroikuma.sehon.core.input.Fb2ToEpub
import shiroikuma.sehon.core.input.KindleReplica
import shiroikuma.sehon.core.input.LitToEpub
import shiroikuma.sehon.mobi.LibMobi
import shiroikuma.sehon.core.epub.NormaliseOptions
import shiroikuma.sehon.core.epub.Normaliser
import shiroikuma.sehon.core.meta.BookMeta
import shiroikuma.sehon.core.report.ChangeReport
import shiroikuma.sehon.diag.Diag
import shiroikuma.sehon.diag.DiagKind

/**
 * A book that was converted and waits to be looked at and saved: the EPUB itself in the app's
 * cache, what was changed, and the book unpacked beside it for the preview — [pages] are its
 * text files in reading order, as paths under [dir], and [start] is the first one with enough
 * text to judge by.
 */
class Converted(val file: File, val report: ChangeReport, val dir: File, val pages: List<String>, val start: Int)

/**
 * The conversion of a book as the app runs it: with the settings of "Converted books", in the
 * app's cache. A book that is no EPUB is made into a plain one first — a FictionBook and a
 * Microsoft Reader book by the core, a Kindle book by libmobi — and then goes the same way.
 */
object Convert {
    /** A cover is made no larger than this, on its longer side. */
    private const val COVER_SIDE = 1600

    /** The paper a picture is set on that has none of its own. Not a colour of the app: it becomes part of the picture. */
    private const val PAPER = 0xFFFFFFFF.toInt()

    private val TAGS = Regex("<[^>]*>")

    /** The kinds of book the app converts to an EPUB. */
    val KINDS = setOf(BookKind.EPUB, BookKind.FB2, BookKind.FB2_ZIP, BookKind.MOBI, BookKind.AZW3, BookKind.AZW4, BookKind.LIT, BookKind.DOCX, BookKind.ODT, BookKind.RTF, BookKind.DOC, BookKind.HTMLZ, BookKind.HTML, BookKind.TXT)

    /**
     * What is worked on for the book in [copy], the app's own copy of a file of [kind]. A Kindle
     * print replica is a PDF in a Kindle wrapper: the PDF is taken out, beside the copy, and the
     * book is a PDF from then on. Every other book is the copy itself. A locked Kindle book is
     * never told as a replica; it stays what it was and is refused when it is converted.
     */
    fun unwrapped(context: Context, copy: File, kind: BookKind): Pair<File, BookKind> {
        if (kind != BookKind.AZW4 && kind != BookKind.AZW3 && kind != BookKind.MOBI) return copy to kind
        if (!KindleReplica.isOne(copy)) return copy to kind
        val pdf = File(copy.parentFile, copy.nameWithoutExtension + "-replica.pdf")
        val taken = KindleReplica.pdf(copy, pdf)
        Diag.note(context, DiagKind.PDF, "print replica: kind=${kind.label} bytes=${copy.length()} → pdf ${if (taken) pdf.length() else -1}")
        if (!taken) return copy to kind
        copy.delete()
        return pdf to BookKind.PDF
    }

    /** The book in [source], of [kind], as a plain EPUB in [plain]: what the normaliser then works on. */
    private fun plain(context: Context, source: File, kind: BookKind, plain: File) {
        plain.delete()
        val started = System.currentTimeMillis()
        when (kind) {
            BookKind.FB2, BookKind.FB2_ZIP -> Fb2ToEpub.convert(source, kind == BookKind.FB2_ZIP, plain)
            BookKind.LIT -> LitToEpub.convert(source, plain)
            BookKind.DOCX, BookKind.ODT, BookKind.RTF, BookKind.DOC -> shiroikuma.sehon.core.input.OfficeToEpub.convert(kind, source, plain)
            BookKind.HTML, BookKind.HTMLZ -> shiroikuma.sehon.core.input.HtmlToEpub.convert(source, kind == BookKind.HTMLZ, plain)
            BookKind.TXT -> shiroikuma.sehon.core.input.TextToEpub.convert(source, plain)
            BookKind.MOBI, BookKind.AZW3, BookKind.AZW4 -> when (val code = LibMobi.convert(source.path, plain.path)) {
                LibMobi.OK -> Unit
                LibMobi.LOCKED -> throw EpubProblem(EpubTrouble.DRM_KINDLE, "the book is locked")
                else -> throw java.io.IOException(when (code) { LibMobi.NO_FILE -> "the file cannot be opened"; LibMobi.NO_BOOK -> "the file is no Kindle book that can be read"; LibMobi.NO_TEXT -> "the text of the book cannot be read"; else -> "the book could not be written (libmobi $code)" })
            }
            else -> throw java.io.IOException("a ${kind.label} is not converted yet")
        }
        Diag.note(context, DiagKind.CONVERSION, "made plain: kind=${kind.label} bytes=${source.length()} → ${plain.length()} in ${System.currentTimeMillis() - started} ms")
    }

    /**
     * Converts the book in [source], of [kind], with [meta]; [cover] is a new cover as a JPEG,
     * null to keep the book's own. The source is only read. A locked book ends in an
     * [shiroikuma.sehon.core.epub.EpubProblem].
     */
    fun run(context: Context, source: File, kind: BookKind, meta: BookMeta, cover: ByteArray?): Converted {
        val (out, report) = make(context, source, kind, meta, cover)
        return unpacked(context, out, report)
    }

    /** The conversion alone, without the preview: the book as an EPUB in the app's cache, and what was changed. A run of many books uses it. */
    fun make(context: Context, source: File, kind: BookKind, meta: BookMeta, cover: ByteArray?): Pair<File, ChangeReport> {
        val work = File(context.cacheDir, "outgoing").apply { mkdirs() }
        val out = File(work, "converted.epub")
        out.delete()
        val plain = File(work, "plain.epub")
        val from = if (kind == BookKind.EPUB) source else plain.also { plain(context, source, kind, it) }
        val report = try { normalise(context, from, out, meta, cover) } finally { plain.delete() }
        return out to report
    }

    private fun normalise(context: Context, source: File, out: File, meta: BookMeta, cover: ByteArray?): ChangeReport =
        Normaliser.run(
            source, out, meta,
            NormaliseOptions(
                lineHeight = Settings.value(SetNumber.LINE_HEIGHT) / 100.0, gap = Settings.value(SetNumber.PARAGRAPH_GAP) / 100.0, indent = Settings.value(SetNumber.INDENT) / 100.0,
                limit = Settings.value(SetNumber.SPLIT_LIMIT) * 1024, contrast = Settings.value(SetNumber.CONTRAST) / 100.0,
                cover = cover, flatten = ::flatten, note = { Diag.note(context, DiagKind.CONVERSION, it) },
            ),
        )

    private fun unpacked(context: Context, out: File, report: ChangeReport): Converted {
        // The book is unpacked for the preview: a page is shown from a file, with the pictures and sheets it names beside it.
        val dir = File(context.cacheDir, "preview")
        dir.deleteRecursively()
        dir.mkdirs()
        val root = dir.canonicalPath + File.separator
        ZipFile(out).use { zip ->
            zip.entries().asSequence().filter { !it.isDirectory }.forEach { e ->
                val target = File(dir, e.name)
                if (!target.canonicalPath.startsWith(root)) return@forEach
                target.parentFile?.mkdirs()
                zip.getInputStream(e).use { input -> target.outputStream().use { input.copyTo(it, 1 shl 16) } }
            }
        }
        val pages = EpubBook(out).use { book -> book.spine.map { it.first.path } }.filter { File(dir, it).isFile }
        val start = pages.indexOfFirst { p -> runCatching { File(dir, p).readText().substringAfter("<body").replace(TAGS, "").count { !it.isWhitespace() } }.getOrDefault(0) >= 1500 }.coerceAtLeast(0)
        return Converted(out, report, dir, pages, start)
    }

    /**
     * The page [index] of [book] as the preview shows it: a copy beside the page itself, taken
     * for HTML as the reader takes it, with the ground, the text colour and the link colour of
     * the app's theme laid over it — the reader lays its own over the book in the same way. The
     * book itself is not touched by this.
     */
    fun page(book: Converted, index: Int, ground: Int, text: Int, link: Int): File? = runCatching {
        val source = File(book.dir, book.pages[index])
        fun hex(argb: Int) = "#%06x".format(argb and 0xFFFFFF)
        val style = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"/><style>html, body { background: ${hex(ground)} !important; color: ${hex(text)} !important; } " +
            "body { padding: 0 12px !important; } a { color: ${hex(link)} !important; } img, svg { max-width: 100% !important; height: auto !important; }</style>"
        val page = source.readText()
        val at = page.indexOf("</head>", ignoreCase = true)
        val shown = if (at >= 0) page.substring(0, at) + style + page.substring(at) else style + page
        File(source.parentFile, "sk-preview-$index.html").apply { writeText(shown) }
    }.getOrNull()

    /**
     * The cover the book in [file], of [kind], names, as it lies in the book; null where it names
     * none. A book that is no EPUB is made into a plain one for it, which is thrown away.
     */
    fun ownCover(context: Context, file: File, kind: BookKind): ByteArray? = runCatching {
        if (kind == BookKind.EPUB) return@runCatching coverOf(file)
        val plain = File(File(context.cacheDir, "outgoing").apply { mkdirs() }, "cover-plain.epub")
        try { plain(context, file, kind, plain); coverOf(plain) } finally { plain.delete() }
    }.getOrNull()

    /**
     * The first page of the PDF in [file] as a picture — a PDF's cover —, on white, its longer
     * side no longer than a cover's; null for a file the phone cannot draw.
     */
    fun firstPage(file: File): Bitmap? = runCatching {
        android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            android.graphics.pdf.PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount < 1) return@runCatching null
                renderer.openPage(0).use { page ->
                    val scale = COVER_SIDE.toFloat() / maxOf(page.width, page.height, 1)
                    val picture = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    picture.eraseColor(PAPER)
                    page.render(picture, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    picture
                }
            }
        }
    }.getOrNull()

    /** Whether the PDF in [file] carries restrictions of its maker: such a file keeps its pages, and gets no cover. */
    fun restricted(file: File): Boolean = runCatching { shiroikuma.sehon.core.pdf.PdfFile(file).use { shiroikuma.sehon.core.pdf.PdfDocument(it).restricted } }.getOrDefault(false)

    private fun coverOf(epub: File): ByteArray? = EpubBook(epub).use { book -> book.coverItem?.let { book.bytes(it.path) } }

    /**
     * The picture at [uri] as a cover: turned upright, no larger than it needs to be, on white
     * where it is clear, as a JPEG. Null for what is no picture.
     */
    fun picture(context: Context, uri: Uri): ByteArray? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= COVER_SIDE) sample *= 2
        val read = resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val turn = runCatching {
            resolver.openInputStream(uri)!!.use { input ->
                when (ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
                }
            }
        }.getOrDefault(0f)
        val scale = minOf(1f, COVER_SIDE.toFloat() / maxOf(read.width, read.height))
        val shaped = if (turn == 0f && scale == 1f) read else Bitmap.createBitmap(read, 0, 0, read.width, read.height, Matrix().apply { postScale(scale, scale); postRotate(turn) }, true)
        val flat = Bitmap.createBitmap(shaped.width, shaped.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply { drawColor(PAPER); drawBitmap(shaped, 0f, 0f, null) }
        ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    }.getOrNull()

    /**
     * A PNG that is a dark drawing on a clear ground — which would vanish on a black page — set
     * on white; null for any other picture, which stays as it is.
     */
    fun flatten(bytes: ByteArray): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth.toLong() * bounds.outHeight > 12_000_000L) return null
        val picture = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        if (!picture.hasAlpha()) return null
        var clear = 0; var solid = 0; var dark = 0
        val stepX = maxOf(1, picture.width / 64); val stepY = maxOf(1, picture.height / 64)
        var y = 0
        while (y < picture.height) {
            var x = 0
            while (x < picture.width) {
                val p = picture.getPixel(x, y)
                if ((p ushr 24) < 40) clear++ else {
                    solid++
                    if (0.2126 * ((p shr 16) and 0xFF) + 0.7152 * ((p shr 8) and 0xFF) + 0.0722 * (p and 0xFF) < 90) dark++
                }
                x += stepX
            }
            y += stepY
        }
        if (solid == 0 || clear * 10 < clear + solid || dark * 10 < solid * 6) return null
        val flat = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply { drawColor(PAPER); drawBitmap(picture, 0f, 0f, null) }
        ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }.getOrNull()
}
