// SPDX-License-Identifier: GPL-3.0-or-later
package shiroikuma.sehon.mobi

/**
 * The bridge to libmobi (`src/main/cpp`): a Kindle book — MOBI, AZW3 — as a plain EPUB. The
 * library is built without its decryption; a locked book comes back as [LOCKED], unopened.
 */
object LibMobi {
    const val OK = 0
    const val NO_FILE = 1
    const val NO_BOOK = 2
    const val LOCKED = 3
    const val NO_TEXT = 4
    const val NOT_WRITTEN = 5

    init { System.loadLibrary("sehonmobi") }

    /** Writes the book at the path [input] as an EPUB to the path [output]; one of the codes above. */
    @JvmStatic external fun convert(input: String, output: String): Int
}
