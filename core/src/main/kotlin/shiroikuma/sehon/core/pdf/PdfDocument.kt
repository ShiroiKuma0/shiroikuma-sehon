package shiroikuma.sehon.core.pdf

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.Inflater

/** The bytes of a file, read at any place: a PDF, and an archive too. */
interface PdfSource {
    val length: Long

    /** [count] bytes from [position] on; fewer where the file ends before. */
    fun read(position: Long, count: Int): ByteArray
}

/** A PDF in a file. */
class PdfFile(file: File) : PdfSource, Closeable {
    private val raf = RandomAccessFile(file, "r")
    override val length: Long = raf.length()

    @Synchronized
    override fun read(position: Long, count: Int): ByteArray {
        if (position >= length || count <= 0) return ByteArray(0)
        val out = ByteArray(minOf(count.toLong(), length - position).toInt())
        raf.seek(position)
        raf.readFully(out)
        return out
    }

    override fun close() = raf.close()
}

/** A file read through a channel, which the caller opens and closes: how a file of a directory the system hands out is read. */
class PdfChannel(private val channel: java.nio.channels.FileChannel) : PdfSource {
    override val length: Long = channel.size()

    override fun read(position: Long, count: Int): ByteArray {
        if (position < 0 || position >= length || count <= 0) return ByteArray(0)
        val buffer = java.nio.ByteBuffer.allocate(minOf(count.toLong(), length - position).toInt())
        var at = position
        while (buffer.hasRemaining()) {
            val got = channel.read(buffer, at)
            if (got <= 0) break
            at += got
        }
        return if (buffer.hasRemaining()) buffer.array().copyOf(buffer.position()) else buffer.array()
    }
}

/** A PDF with [tail] appended to it: what the file will be once the update is written. */
class PdfJoined(private val first: PdfSource, private val tail: ByteArray) : PdfSource {
    override val length: Long = first.length + tail.size

    override fun read(position: Long, count: Int): ByteArray {
        if (position >= length || count <= 0) return ByteArray(0)
        val out = ByteArrayOutputStream()
        if (position < first.length) out.write(first.read(position, count))
        val from = maxOf(position, first.length) - first.length
        val left = count - out.size()
        if (left > 0 && from < tail.size) out.write(tail, from.toInt(), minOf(left.toLong(), tail.size - from).toInt())
        return out.toByteArray()
    }
}

/** An object of the file: its value, its generation, and where its stream lies, if it has one. */
class PdfObject(val number: Int, val generation: Int, val value: PdfValue, internal val streamStart: Long = -1) {
    val dict: PdfDict? get() = value as? PdfDict
    val isStream: Boolean get() = streamStart >= 0
}

/**
 * A PDF read as far as its table of objects: where every object lies — in a classic table, in a
 * table that is a stream, in both at once, in a file laid out for the web — the trailer, and any
 * object on demand, also one packed into an object stream. Nothing of the pages is read.
 */
class PdfDocument(private val source: PdfSource) {
    /** Where an object lies: at an offset of the file (1), inside an object stream (2), or nowhere (0). */
    internal class Entry(val type: Int, val a: Long, val b: Int)

    private val entries = HashMap<Int, Entry>()
    private val packed = HashMap<Int, Pair<ByteArray, Map<Int, Int>>>()

    /** The newest trailer, with what older ones add. */
    val trailer = PdfDict()

    /** Whether the newest table is a stream; the update is written in the same style. */
    var streamStyle = false
        private set

    /** What "startxref" at the file's end says. */
    var startXref = 0L
        private set

    /** What is added to every offset the file names: more than nothing only where bytes stand before the header and the offsets do not count them. */
    var shift = 0L
        private set

    /** One more than the highest object number. */
    var size = 0
        private set

    /** What was found, for the diagnostics. */
    val notes = ArrayList<String>()

    /** The file's encryption, where it opened without a password: its strings and streams are read through it. */
    internal var crypt: PdfCrypt? = null
        private set

    /** Why the file's encryption did not open; null for a file that has none, or whose encryption opened. */
    private var locked: PdfTrouble? = null

    /** The object that describes the encryption: its own strings are never encrypted. */
    private var encryptNumber = -1

    /** Whether the file carries restrictions of its maker and opens without a password. */
    val restricted: Boolean get() = crypt != null

    init {
        val head = source.read(0, 1024)
        val header = indexOf(head, "%PDF-")
        if (header < 0) throw PdfProblem(PdfTrouble.DAMAGED, "no header")
        val tailStart = maxOf(0L, source.length - 4096)
        val tail = source.read(tailStart, 4096)
        val at = lastIndexOf(tail, "startxref")
        if (at < 0) throw PdfProblem(PdfTrouble.DAMAGED, "no startxref")
        startXref = (PdfParser(tail, at + 9).value() as? PdfNumber)?.long ?: throw PdfProblem(PdfTrouble.DAMAGED, "startxref names no offset")
        // Where the offsets do not count what stands before the header, the table is found that much later.
        if (!tableAt(startXref) && header > 0 && tableAt(startXref + header)) shift = header.toLong()
        loadTables()
        size = maxOf((trailer["Size"] as? PdfNumber)?.long?.toInt() ?: 0, (entries.keys.maxOrNull() ?: -1) + 1)
        notes.add("xref=${if (streamStyle) "stream" else "table"} objects=${entries.size} size=$size shift=$shift")
        trailer["Encrypt"]?.let(::unlock)
    }

    /** Whether a table of either kind starts at [offset]. */
    private fun tableAt(offset: Long): Boolean {
        if (offset < 0 || offset >= source.length) return false
        val bytes = source.read(offset, 64)
        var i = 0
        while (i < bytes.size && PdfParser.isSpace(bytes[i].toInt() and 0xFF)) i++
        return startsWith(bytes, i, "xref") || (i < bytes.size && bytes[i] in '0'.code.toByte()..'9'.code.toByte() && Regex("^\\d+\\s+\\d+\\s+obj").containsMatchIn(String(bytes, i, bytes.size - i, Charsets.ISO_8859_1)))
    }

    /** Opens the encryption the trailer names with the empty password, or notes why it does not open. */
    private fun unlock(named: PdfValue) {
        encryptNumber = (named as? PdfRef)?.number ?: -1
        val dict = runCatching { resolve(named) }.getOrNull() as? PdfDict
        val filter = (dict?.get("Filter") as? PdfName)?.name
        if (dict == null || filter == null) { locked = PdfTrouble.ENCRYPTED; return }
        if (filter != "Standard") { locked = PdfTrouble.DRM; return }
        val id = ((trailer["ID"] as? PdfArray)?.items?.firstOrNull() as? PdfString)?.bytes ?: ByteArray(0)
        try {
            val opened = PdfCrypt.open(dict, id) { v -> resolve(v) }
            // Whatever was unpacked before the key was known is unpacked again.
            packed.clear()
            crypt = opened
            notes.add(opened.note)
        } catch (e: PdfProblem) {
            locked = e.trouble
            notes.add("encrypted: ${e.message}")
        } catch (e: java.security.GeneralSecurityException) {
            locked = PdfTrouble.ENCRYPTED
            notes.add("encrypted: ${e.javaClass.simpleName}")
        }
    }

    private fun loadTables() {
        val seen = HashSet<Long>()
        var next: Long? = startXref
        var first = true
        while (next != null) {
            val offset = next + shift
            if (!seen.add(offset)) break
            if (seen.size > 4096) throw PdfProblem(PdfTrouble.DAMAGED, "too many tables")
            if (!tableAt(offset)) throw PdfProblem(PdfTrouble.DAMAGED, "no table at $offset")
            val dict = if (classicAt(offset)) classic(offset).also { if (first) streamStyle = false } else stream(offset).also { if (first) streamStyle = true }
            // A classic table may name a second one that is a stream: it is read after the table, before the older ones.
            (dict["XRefStm"] as? PdfNumber)?.long?.let { extra -> if (seen.add(extra + shift) && tableAt(extra + shift) && !classicAt(extra + shift)) stream(extra + shift) }
            dict.entries.forEach { (k, v) -> if (k !in trailer.entries) trailer[k] = v }
            next = (dict["Prev"] as? PdfNumber)?.long
            first = false
        }
        if (trailer["Root"] !is PdfRef) throw PdfProblem(PdfTrouble.DAMAGED, "the trailer names no catalog")
    }

    private fun classicAt(offset: Long): Boolean {
        val bytes = source.read(offset, 64)
        var i = 0
        while (i < bytes.size && PdfParser.isSpace(bytes[i].toInt() and 0xFF)) i++
        return startsWith(bytes, i, "xref")
    }

    /** Reads at [offset] with a window that grows until [block] has what it needs. */
    private fun <T> window(offset: Long, block: (PdfParser, ByteArray) -> T): T {
        var count = 1 shl 14
        while (true) {
            val bytes = source.read(offset, count)
            val whole = offset + bytes.size >= source.length
            try { return block(PdfParser(bytes, 0, whole), bytes) } catch (e: PdfShort) {
                if (whole || count >= (1 shl 26)) throw PdfProblem(PdfTrouble.DAMAGED, "a value without end at $offset")
                count *= 8
            }
        }
    }

    /** A classic table and its trailer. */
    private fun classic(offset: Long): PdfDict = window(offset) { p, _ ->
        val found = HashMap<Int, Entry>()
        if ((p.value() as? PdfWord)?.word != "xref") throw PdfProblem(PdfTrouble.DAMAGED, "no xref at $offset")
        var firstSection = true
        while (true) {
            val head = p.value()
            if (head is PdfWord) { if (head.word == "trailer") break else throw PdfProblem(PdfTrouble.DAMAGED, "a table that does not end in a trailer") }
            var start = (head as? PdfNumber)?.long?.toInt() ?: throw PdfProblem(PdfTrouble.DAMAGED, "a table section without a start")
            val count = (p.value() as? PdfNumber)?.long?.toInt() ?: throw PdfProblem(PdfTrouble.DAMAGED, "a table section without a length")
            if (count < 0 || count > 20_000_000) throw PdfProblem(PdfTrouble.DAMAGED, "a table section of $count entries")
            for (i in 0 until count) {
                val at = (p.value() as? PdfNumber)?.long ?: throw PdfProblem(PdfTrouble.DAMAGED, "a table entry without an offset")
                val generation = (p.value() as? PdfNumber)?.long?.toInt() ?: throw PdfProblem(PdfTrouble.DAMAGED, "a table entry without a generation")
                val use = (p.value() as? PdfWord)?.word ?: throw PdfProblem(PdfTrouble.DAMAGED, "a table entry without its mark")
                // A table that starts at 1 although its first entry is the head of the free list counts from 0.
                if (i == 0 && firstSection && start == 1 && use == "f" && generation == 65535) start = 0
                found[start + i] = if (use == "n" && at > 0) Entry(1, at, generation) else Entry(0, 0, generation)
            }
            firstSection = false
        }
        val dict = p.value() as? PdfDict ?: throw PdfProblem(PdfTrouble.DAMAGED, "no trailer after the table at $offset")
        found.forEach { (n, e) -> if (n !in entries) entries[n] = e }
        dict
    }

    /** A table that is a stream. */
    private fun stream(offset: Long): PdfDict {
        val obj = objectAt(offset, null)
        val dict = obj.dict?.takeIf { obj.isStream } ?: throw PdfProblem(PdfTrouble.DAMAGED, "no table stream at $offset")
        val data = data(obj)
        val w = (dict["W"] as? PdfArray)?.items?.map { (it as? PdfNumber)?.long?.toInt() ?: 0 }?.takeIf { it.size >= 3 && it.all { n -> n in 0..8 } }
            ?: throw PdfProblem(PdfTrouble.DAMAGED, "a table stream without widths")
        val total = (dict["Size"] as? PdfNumber)?.long?.toInt() ?: 0
        val index = (dict["Index"] as? PdfArray)?.items?.map { (it as? PdfNumber)?.long?.toInt() ?: 0 } ?: listOf(0, total)
        val row = w[0] + w[1] + w[2]
        if (row == 0) throw PdfProblem(PdfTrouble.DAMAGED, "a table stream of empty rows")
        var at = 0
        fun field(width: Int): Long { var v = 0L; repeat(width) { v = (v shl 8) or (data[at++].toLong() and 0xFF) }; return v }
        for (s in 0 until index.size / 2) {
            for (i in 0 until index[2 * s + 1]) {
                if (at + row > data.size) break
                val type = if (w[0] == 0) 1 else field(w[0]).toInt()
                val a = field(w[1])
                val b = field(w[2]).toInt()
                val number = index[2 * s] + i
                if (number !in entries) entries[number] = when (type) { 1 -> Entry(1, a, b); 2 -> Entry(2, a, b); else -> Entry(0, 0, b) }
            }
        }
        return dict
    }

    /** The object that starts at [offset]; [expected] is the number it must carry. */
    private fun objectAt(offset: Long, expected: Int?): PdfObject = window(offset) { p, bytes ->
        val number = (p.value() as? PdfNumber)?.long?.toInt() ?: throw PdfProblem(PdfTrouble.DAMAGED, "no object at $offset")
        val generation = (p.value() as? PdfNumber)?.long?.toInt() ?: throw PdfProblem(PdfTrouble.DAMAGED, "no object at $offset")
        if ((p.value() as? PdfWord)?.word != "obj") throw PdfProblem(PdfTrouble.DAMAGED, "no object at $offset")
        if (expected != null && expected != number) throw PdfProblem(PdfTrouble.DAMAGED, "object $number where $expected should be")
        val value = p.value()
        if (value is PdfWord) return@window PdfObject(number, generation, PdfNull)
        p.skipSpace()
        var streamStart = -1L
        if (value is PdfDict && p.position + 8 > bytes.size && offset + bytes.size < source.length) throw PdfShort()
        if (value is PdfDict && startsWith(bytes, p.position, "stream")) {
            var i = p.position + 6
            if (i + 2 > bytes.size && offset + bytes.size < source.length) throw PdfShort()
            // "stream" is followed by a line feed, or by a carriage return and a line feed.
            if (i < bytes.size && bytes[i] == '\r'.code.toByte()) i++
            if (i < bytes.size && bytes[i] == '\n'.code.toByte()) i++
            streamStart = offset + i
        }
        PdfObject(number, generation, value, streamStart)
    }

    /** Object [number]; null where the file has none. */
    fun load(number: Int): PdfObject? {
        val entry = entries[number] ?: return null
        return when (entry.type) {
            1 -> objectAt(entry.a + shift, number).let { o ->
                // The strings of an object that lies in the file by itself are encrypted with the object's own key.
                val c = crypt
                if (c == null || number == encryptNumber || isTable(o.dict)) o else PdfObject(o.number, o.generation, c.values(o.value, o.number, o.generation, encrypt = false), o.streamStart)
            }
            2 -> {
                val (data, offsets) = packed.getOrPut(entry.a.toInt()) { unpack(entry.a.toInt()) }
                val at = offsets[number] ?: throw PdfProblem(PdfTrouble.DAMAGED, "object $number is not in its object stream")
                PdfObject(number, 0, PdfParser(data, at).value())
            }
            else -> null
        }
    }

    /** The generation a new version of object [number] is written under; [otherwise] for an object the table does not hold. */
    fun generation(number: Int, otherwise: Int = 0): Int = entries[number]?.let { if (it.type == 1) it.b else if (it.type == 2) 0 else null } ?: otherwise

    /** An object stream: its bytes, and where each of its objects starts in them. */
    private fun unpack(number: Int): Pair<ByteArray, Map<Int, Int>> {
        val entry = entries[number]?.takeIf { it.type == 1 } ?: throw PdfProblem(PdfTrouble.DAMAGED, "object stream $number is missing")
        val obj = objectAt(entry.a + shift, number)
        val dict = obj.dict?.takeIf { obj.isStream } ?: throw PdfProblem(PdfTrouble.DAMAGED, "object stream $number is no stream")
        val data = data(obj)
        val count = (dict["N"] as? PdfNumber)?.long?.toInt() ?: 0
        val first = (dict["First"] as? PdfNumber)?.long?.toInt() ?: 0
        val p = PdfParser(data, 0)
        val offsets = HashMap<Int, Int>()
        repeat(count) {
            val n = (p.value() as? PdfNumber)?.long?.toInt() ?: throw PdfProblem(PdfTrouble.DAMAGED, "object stream $number has a broken head")
            val at = (p.value() as? PdfNumber)?.long?.toInt() ?: throw PdfProblem(PdfTrouble.DAMAGED, "object stream $number has a broken head")
            offsets[n] = first + at
        }
        return data to offsets
    }

    /** [value], or the object it refers to. */
    fun resolve(value: PdfValue?): PdfValue? {
        var v = value
        repeat(16) { if (v is PdfRef) v = load((v as PdfRef).number)?.value else return v }
        return null
    }

    /** The bytes of a stream as the file holds them. */
    internal fun raw(obj: PdfObject): ByteArray {
        val length = (resolve(obj.dict?.get("Length")) as? PdfNumber)?.long
        if (length != null && length in 0..(1L shl 30) && obj.streamStart + length <= source.length) {
            val bytes = source.read(obj.streamStart, length.toInt())
            // The length is believed where "endstream" follows it.
            val after = String(source.read(obj.streamStart + length, 16), Charsets.ISO_8859_1)
            if (after.trimStart().startsWith("endstream")) return bytes
        }
        // Otherwise the stream runs up to the next "endstream".
        val out = ByteArrayOutputStream()
        var at = obj.streamStart
        while (at < source.length && out.size() < (1 shl 28)) {
            val chunk = source.read(at, 1 shl 16)
            if (chunk.isEmpty()) break
            out.write(chunk)
            val end = indexOf(out.toByteArray(), "endstream", maxOf(0, out.size() - chunk.size - 9))
            if (end >= 0) {
                var cut = end
                val all = out.toByteArray()
                if (cut > 0 && all[cut - 1] == '\n'.code.toByte()) cut--
                if (cut > 0 && all[cut - 1] == '\r'.code.toByte()) cut--
                return all.copyOf(cut)
            }
            at += chunk.size
        }
        throw PdfProblem(PdfTrouble.DAMAGED, "a stream without end")
    }

    /** The bytes of a stream, with its filters undone. Only the deflate filter is known. */
    fun data(obj: PdfObject): ByteArray {
        val dict = obj.dict ?: throw PdfProblem(PdfTrouble.DAMAGED, "no stream")
        var bytes = raw(obj)
        val filters = when (val f = resolve(dict["Filter"])) { is PdfName -> listOf(f.name); is PdfArray -> f.items.map { (resolve(it) as? PdfName)?.name.orEmpty() }; else -> emptyList() }
        val parms = when (val d = resolve(dict["DecodeParms"])) { is PdfDict -> listOf(d); is PdfArray -> d.items.map { resolve(it) as? PdfDict }; else -> emptyList() }
        crypt?.let { c ->
            // A table is never encrypted; the block of XMP only where the file says so; a stream that names its own way, "Identity", not at all.
            val own = filters.indexOf("Crypt").takeIf { it >= 0 }?.let { (resolve(parms.getOrNull(it)?.get("Name")) as? PdfName)?.name ?: "Identity" }
            val plain = isTable(dict) || obj.number == encryptNumber || own == "Identity" || (!c.metadata && (resolve(dict["Type"]) as? PdfName)?.name == "Metadata")
            if (!plain) bytes = c.stream(bytes, obj.number, obj.generation, encrypt = false)
        }
        filters.forEachIndexed { i, filter ->
            if (filter == "Crypt") return@forEachIndexed
            if (filter != "FlateDecode" && filter != "Fl") throw PdfProblem(PdfTrouble.DAMAGED, "a stream packed with $filter")
            bytes = predict(inflate(bytes), parms.getOrNull(i))
        }
        return bytes
    }

    private fun inflate(bytes: ByteArray): ByteArray {
        val inflater = Inflater()
        val out = ByteArrayOutputStream(bytes.size * 3)
        try {
            inflater.setInput(bytes)
            val buffer = ByteArray(1 shl 15)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                out.write(buffer, 0, n)
                if (out.size() > (1 shl 29)) throw PdfProblem(PdfTrouble.DAMAGED, "a stream that unpacks without end")
            }
        } catch (e: java.util.zip.DataFormatException) {
            // What was unpacked before the damage is used: the tail of a stream is often cut short.
            if (out.size() == 0) throw PdfProblem(PdfTrouble.DAMAGED, "a stream that does not unpack")
        } finally { inflater.end() }
        return out.toByteArray()
    }

    /** Undoes the row predictor of PNG that tables and object streams are packed with. */
    private fun predict(bytes: ByteArray, parms: PdfDict?): ByteArray {
        val predictor = (resolve(parms?.get("Predictor")) as? PdfNumber)?.long?.toInt() ?: 1
        if (predictor == 1) return bytes
        if (predictor < 10) throw PdfProblem(PdfTrouble.DAMAGED, "a stream with predictor $predictor")
        val colors = (resolve(parms?.get("Colors")) as? PdfNumber)?.long?.toInt() ?: 1
        val bits = (resolve(parms?.get("BitsPerComponent")) as? PdfNumber)?.long?.toInt() ?: 8
        val columns = (resolve(parms?.get("Columns")) as? PdfNumber)?.long?.toInt() ?: 1
        val pixel = maxOf(1, colors * bits / 8)
        val row = (colors * bits * columns + 7) / 8
        if (row <= 0) throw PdfProblem(PdfTrouble.DAMAGED, "a stream with empty rows")
        val out = ByteArrayOutputStream(bytes.size)
        var before = ByteArray(row)
        var at = 0
        while (at + 1 + row <= bytes.size) {
            val type = bytes[at].toInt() and 0xFF
            val line = bytes.copyOfRange(at + 1, at + 1 + row)
            for (i in 0 until row) {
                val left = if (i >= pixel) line[i - pixel].toInt() and 0xFF else 0
                val up = before[i].toInt() and 0xFF
                val corner = if (i >= pixel) before[i - pixel].toInt() and 0xFF else 0
                val add = when (type) {
                    1 -> left
                    2 -> up
                    3 -> (left + up) / 2
                    4 -> { val p = left + up - corner; val a = Math.abs(p - left); val b = Math.abs(p - up); val c = Math.abs(p - corner); if (a <= b && a <= c) left else if (b <= c) up else corner }
                    else -> 0
                }
                line[i] = ((line[i].toInt() and 0xFF) + add).toByte()
            }
            out.write(line)
            before = line
            at += 1 + row
        }
        return out.toByteArray()
    }

    /**
     * Why the file cannot be read or written to for its encryption: it needs a password, or it is
     * locked by a rights handler. Null for a file that is not encrypted, and for one that carries
     * restrictions only and opens without a password — see [restricted].
     */
    fun encryption(): PdfTrouble? = locked

    /** Whether [dict] is the dictionary of a table that is a stream. */
    private fun isTable(dict: PdfDict?): Boolean = (dict?.get("Type") as? PdfName)?.name == "XRef"

    /** The catalog: its number and its dictionary. */
    fun catalog(): Pair<PdfRef, PdfDict> {
        val ref = trailer["Root"] as PdfRef
        val dict = load(ref.number)?.dict ?: throw PdfProblem(PdfTrouble.DAMAGED, "the catalog is missing")
        return ref to dict
    }

    /** The Info dictionary, where the file has one that is an object of its own. */
    fun info(): Pair<PdfRef, PdfDict>? {
        val ref = trailer["Info"] as? PdfRef ?: return null
        return ref to (runCatching { load(ref.number)?.dict }.getOrNull() ?: PdfDict())
    }

    /** The XMP block the catalog names, as its bytes; null for none, or one that cannot be read. */
    fun xmp(): ByteArray? {
        val ref = catalog().second["Metadata"] as? PdfRef ?: return null
        return runCatching { load(ref.number)?.takeIf { it.isStream }?.let(::data) }.getOrNull()
    }

    internal companion object {
        fun startsWith(bytes: ByteArray, at: Int, word: String): Boolean = at >= 0 && at + word.length <= bytes.size && word.indices.all { bytes[at + it] == word[it].code.toByte() }

        fun indexOf(bytes: ByteArray, word: String, from: Int = 0): Int {
            var i = maxOf(0, from)
            while (i + word.length <= bytes.size) { if (startsWith(bytes, i, word)) return i; i++ }
            return -1
        }

        fun lastIndexOf(bytes: ByteArray, word: String): Int {
            var i = bytes.size - word.length
            while (i >= 0) { if (startsWith(bytes, i, word)) return i; i-- }
            return -1
        }
    }
}
