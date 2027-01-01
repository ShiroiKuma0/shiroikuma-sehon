package shiroikuma.sehon.store

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import shiroikuma.sehon.core.meta.FileName
import shiroikuma.sehon.core.meta.LanguageCodes
import shiroikuma.sehon.sk.SkFiles
import shiroikuma.sehon.sk.SkUi

/** A setting that is on or off. */
enum class SetFlag(val key: String, val default: Boolean) {
    /** A title is proposed in sentence case: only its first word and names capitalised. */
    SENTENCE_CASE("name_sentence_case", true),
    /** A leading article moves to the end of the title, in lowercase. */
    ARTICLE_LAST("name_article_last", true),
    LOOKUP_OPEN_LIBRARY("lookup_open_library", true),
    LOOKUP_DNB("lookup_dnb", true),
    LOOKUP_NDL("lookup_ndl", true),
    LOOKUP_OPENBD("lookup_openbd", true),
}

/** A setting that is a whole number; [default], [min], [max] and [step] in the unit the key names. */
enum class SetNumber(val key: String, val default: Int, val min: Int, val max: Int, val step: Int) {
    /** The line height of a converted book, in hundredths. */
    LINE_HEIGHT("book_line_height", 100, 100, 200, 5),
    /** The gap above and below a paragraph, in hundredths of an em. */
    PARAGRAPH_GAP("book_paragraph_gap", 50, 0, 200, 5),
    /** The indent of a paragraph's first line, in hundredths of an em. */
    INDENT("book_indent", 150, 0, 400, 10),
    /** The largest file of a converted book, in kilobytes. */
    SPLIT_LIMIT("book_split_limit", 55, 20, 500, 5),
    /** The least contrast of a deliberate colour on black, in hundredths. */
    CONTRAST("book_contrast", 450, 300, 700, 10),
}

/** A setting that is a text. */
enum class SetText(val key: String, val default: String) {
    /**
     * The export directory: any directory books are saved into, as a path or as the tree address
     * Android's picker gave ([SkFiles]). Its key is the one the single output directory had before there were two.
     */
    EXPORT_DIR("output_dir", ""),
    /** The library directory: the one the reader reads its books from. */
    LIBRARY_DIR("library_dir", ""),
    /** Where the original of a repaired book is moved to; outside the library. */
    BACKUP_DIR("backup_dir", ""),
    /** What stands before the language's number in a file name. */
    NAME_PREFIX("name_prefix", FileName.DEFAULT_PREFIX),
    /** The language table of the file name, "ces=677,eng=007". */
    NAME_LANGUAGES("name_languages", LanguageCodes.encode(LanguageCodes.DEFAULTS)),
    /** The number of a language that is not in the table. */
    NAME_OTHERWISE("name_otherwise", LanguageCodes.OTHERWISE),
}

/**
 * The app's own settings, in the preferences file "shiroikuma_sehon", mirrored into Compose state
 * so that a change is drawn at once. Every one of them travels in Export / Import.
 */
object Settings {
    private var prefs: SharedPreferences? = null
    private val flags = mutableStateMapOf<SetFlag, Boolean>()
    private val numbers = mutableStateMapOf<SetNumber, Int>()
    private val texts = mutableStateMapOf<SetText, String>()

    /** Safe to call from anywhere, any number of times; the settings answer with their defaults before it. */
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(SkUi.APP_PREFS, Context.MODE_PRIVATE)
        prefs = p
        SetFlag.entries.forEach { if (p.contains(it.key)) flags[it] = runCatching { p.getBoolean(it.key, it.default) }.getOrDefault(it.default) }
        SetNumber.entries.forEach { if (p.contains(it.key)) numbers[it] = runCatching { p.getInt(it.key, it.default) }.getOrDefault(it.default).coerceIn(it.min, it.max) }
        SetText.entries.forEach { if (p.contains(it.key)) texts[it] = runCatching { p.getString(it.key, it.default) }.getOrNull() ?: it.default }
    }

    fun on(flag: SetFlag): Boolean = flags[flag] ?: flag.default
    fun set(flag: SetFlag, value: Boolean) { flags[flag] = value; prefs?.edit()?.putBoolean(flag.key, value)?.apply() }

    fun value(number: SetNumber): Int = numbers[number] ?: number.default
    fun set(number: SetNumber, value: Int) { val v = value.coerceIn(number.min, number.max); numbers[number] = v; prefs?.edit()?.putInt(number.key, v)?.apply() }
    fun reset(number: SetNumber) { numbers.remove(number); prefs?.edit()?.remove(number.key)?.apply() }

    fun value(text: SetText): String = texts[text] ?: text.default
    fun set(text: SetText, value: String) { texts[text] = value; prefs?.edit()?.putString(text.key, value)?.apply() }
    fun reset(text: SetText) { texts.remove(text); prefs?.edit()?.remove(text.key)?.apply() }

    /** The language table of the file name. */
    val languages: Map<String, String> get() = LanguageCodes.decode(value(SetText.NAME_LANGUAGES))
    fun storeLanguages(table: Map<String, String>) = set(SetText.NAME_LANGUAGES, LanguageCodes.encode(table))

    /**
     * The directory [text] names, when this install still holds the right to write there; null
     * otherwise — also for a directory that came in with an import from another install.
     */
    fun directory(context: Context, text: SetText): Uri? {
        val stored = value(text).takeIf { it.isNotEmpty() } ?: return null
        val tree = runCatching { Uri.parse(stored) }.getOrNull() ?: return null
        // A real path: the app may write there while it has the access to all files.
        if (SkFiles.isPath(tree)) return tree.takeIf { SkFiles.allowed && java.io.File(tree.path.orEmpty()).isDirectory }
        return tree.takeIf { context.contentResolver.persistedUriPermissions.any { p -> p.uri == tree && p.isWritePermission } }
    }
}
