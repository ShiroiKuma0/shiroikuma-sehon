package shiroikuma.sehon.core.meta

import java.util.Locale

/**
 * The languages of the file name: each ISO 639-2 code has a number of its own in the name's
 * "[06][607][…]" part. The table is a setting; [DEFAULTS] is what a new install holds.
 */
object LanguageCodes {
    /** The table of a new install, in the order the settings show it. */
    val DEFAULTS: Map<String, String> = linkedMapOf(
        "ces" to "677", "eng" to "007", "jpn" to "227", "rus" to "467", "pol" to "942", "deu" to "107",
        "slk" to "048", "fra" to "842", "ukr" to "742", "swe" to "012", "dan" to "123",
    )

    /** The number of a language that is not in the table. */
    const val OTHERWISE = "000"

    /** The bibliographic codes of ISO 639-2 that differ from the terminology codes used here. */
    private val BIBLIOGRAPHIC = mapOf(
        "cze" to "ces", "ger" to "deu", "fre" to "fra", "slo" to "slk", "dut" to "nld", "gre" to "ell", "chi" to "zho",
        "rum" to "ron", "per" to "fas", "ice" to "isl", "mac" to "mkd", "alb" to "sqi", "arm" to "hye", "baq" to "eus",
        "bur" to "mya", "geo" to "kat", "may" to "msa", "mao" to "mri", "tib" to "bod", "wel" to "cym",
    )

    /**
     * The three-letter code of [tag], which may be a code of two letters ("cs"), of three ("cze",
     * "ces"), or a tag with a region ("en-GB", "pt_BR"); empty for what is no language code.
     */
    fun iso3(tag: String): String {
        val head = tag.trim().lowercase(Locale.ROOT).split('-', '_').firstOrNull().orEmpty()
        if (head.isEmpty() || head.any { it !in 'a'..'z' }) return ""
        return when (head.length) {
            3 -> BIBLIOGRAPHIC[head] ?: head
            2 -> runCatching { Locale.forLanguageTag(head).isO3Language }.getOrDefault("").let { BIBLIOGRAPHIC[it] ?: it }
            else -> ""
        }
    }

    private val TWO: Map<String, String> by lazy {
        HashMap<String, String>().apply { Locale.getISOLanguages().forEach { two -> runCatching { Locale.forLanguageTag(two).isO3Language }.getOrNull()?.takeIf { it.length == 3 }?.let { putIfAbsent(BIBLIOGRAPHIC[it] ?: it, two) } } }
    }

    /** The code of two letters for [language] ("cs" for "ces"), as metadata writes a language; the code of three where there is none. */
    fun iso2(language: String): String = iso3(language).let { TWO[it] ?: it }

    /** The number [language] has in the file name: from [table], or [otherwise]. */
    fun number(language: String, table: Map<String, String> = DEFAULTS, otherwise: String = OTHERWISE): String = table[iso3(language)] ?: otherwise

    /** The table as it is stored: "ces=677,eng=007". */
    fun encode(table: Map<String, String>): String = table.entries.joinToString(",") { it.key + "=" + it.value }

    /** The table [stored] holds; pairs that are not "code=number" are left out. */
    fun decode(stored: String): Map<String, String> = linkedMapOf<String, String>().apply {
        stored.split(',').forEach { pair ->
            val code = iso3(pair.substringBefore('=', ""))
            val number = pair.substringAfter('=', "").trim()
            if (code.isNotEmpty() && number.isNotEmpty() && number.all { it.isLetterOrDigit() }) put(code, number)
        }
    }
}
