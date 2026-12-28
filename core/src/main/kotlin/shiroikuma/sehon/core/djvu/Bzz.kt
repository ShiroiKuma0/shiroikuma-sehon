// SPDX-License-Identifier: GPL-3.0-or-later
// After DjVuLibre 3.5.28, BSByteStream.cpp and BSEncodeByteStream.cpp — Copyright (c) 2002 Leon Bottou
// and Yann Le Cun, Copyright (c) 2001 AT&T, Copyright (c) 1999-2001 LizardTech, Inc.; GPL-2.0-or-later.
// See licenses/NOTICE.txt.
package shiroikuma.sehon.core.djvu

import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * "BZZ", the packing of DjVu's texts — a document's directory, its annotations: blocks of
 * bytes, each sorted after Burrows and Wheeler, then coded with the ZP-Coder.
 */
object Bzz {
    private const val FREQMAX = 4
    private const val CTXIDS = 3
    private const val MAXBLOCK = 4096 * 1024
    /** A block as DjVuLibre makes them for a directory and for annotations. */
    private const val BLOCK = 50 * 1024

    private fun raw(zp: ZpDecoder, bits: Int): Int {
        var n = 1
        val m = 1 shl bits
        while (n < m) n = (n shl 1) or zp.bit()
        return n - m
    }

    private fun binary(zp: ZpDecoder, ctx: IntArray, base: Int, bits: Int): Int {
        var n = 1
        val m = 1 shl bits
        while (n < m) n = (n shl 1) or zp.bit(ctx, base + n)
        return n - m
    }

    /** What the packed bytes from [from] up to [to] of [bytes] hold. */
    fun decode(bytes: ByteArray, from: Int = 0, to: Int = bytes.size): ByteArray {
        val zp = ZpDecoder(bytes, from, to)
        val ctx = IntArray(300)
        val out = ByteArrayOutputStream()
        while (true) {
            val size = raw(zp, 24)
            if (size == 0) break
            if (size > MAXBLOCK) throw IOException("the packed data is damaged")
            val data = ByteArray(size)
            var fshift = 0
            if (zp.bit() != 0) { fshift += 1; if (zp.bit() != 0) fshift += 1 }
            val mtf = IntArray(256) { it }
            val freq = IntArray(FREQMAX)
            var fadd = 4
            var mtfno = 3
            var markerpos = -1
            for (i in 0 until size) {
                val ctxid = minOf(CTXIDS - 1, mtfno)
                var cx = 0
                var found = true
                if (zp.bit(ctx, cx + ctxid) != 0) mtfno = 0
                else {
                    cx += CTXIDS
                    if (zp.bit(ctx, cx + ctxid) != 0) mtfno = 1
                    else {
                        cx += CTXIDS
                        found = false
                        var bits = 1
                        while (bits <= 7) {
                            if (zp.bit(ctx, cx) != 0) { mtfno = (1 shl bits) + binary(zp, ctx, cx, bits); found = true; break }
                            cx += 1 shl bits
                            bits++
                        }
                    }
                }
                if (!found) { mtfno = 256; data[i] = 0; markerpos = i; continue }
                val c = mtf[mtfno]
                data[i] = c.toByte()
                fadd += fadd shr fshift
                if (fadd > 0x10000000) { fadd = fadd shr 24; for (k in 0 until FREQMAX) freq[k] = freq[k] ushr 24 }
                var fc = fadd
                if (mtfno < FREQMAX) fc += freq[mtfno]
                var k = mtfno
                while (k >= FREQMAX) { mtf[k] = mtf[k - 1]; k-- }
                while (k > 0 && Integer.compareUnsigned(fc, freq[k - 1]) >= 0) { mtf[k] = mtf[k - 1]; freq[k] = freq[k - 1]; k-- }
                mtf[k] = c
                freq[k] = fc
            }
            if (markerpos < 1 || markerpos >= size) throw IOException("the packed data is damaged")
            // The sorting is undone.
            val posn = IntArray(size)
            val count = IntArray(256)
            for (i in 0 until size) {
                if (i == markerpos) continue
                val c = data[i].toInt() and 0xff
                posn[i] = (c shl 24) or (count[c] and 0xffffff)
                count[c] += 1
            }
            var last = 1
            for (i in 0 until 256) { val t = count[i]; count[i] = last; last += t }
            val plain = ByteArray(size - 1)
            var i = 0
            last = size - 1
            while (last > 0) {
                val n = posn[i]
                val c = n ushr 24
                plain[--last] = c.toByte()
                i = count[c] + (n and 0xffffff)
            }
            if (i != markerpos) throw IOException("the packed data is damaged")
            out.write(plain)
        }
        return out.toByteArray()
    }

    private fun raw(zp: ZpEncoder, bits: Int, value: Int) {
        var n = 1
        val m = 1 shl bits
        var x = value
        while (n < m) {
            x = (x and (m - 1)) shl 1
            val b = x shr bits
            zp.bit(b)
            n = (n shl 1) or b
        }
    }

    private fun binary(zp: ZpEncoder, ctx: IntArray, base: Int, bits: Int, value: Int) {
        var n = 1
        val m = 1 shl bits
        var x = value
        while (n < m) {
            x = (x and (m - 1)) shl 1
            val b = x shr bits
            zp.bit(b, ctx, base + n)
            n = (n shl 1) or b
        }
    }

    /**
     * Where each ending of the block begins, the endings in order: the one that is the end
     * itself first. [size] counts the end's own place behind the last byte.
     */
    private fun sorted(data: ByteArray, from: Int, size: Int): IntArray {
        var rank = IntArray(size) { if (it == size - 1) 0 else (data[from + it].toInt() and 0xff) + 1 }
        val order = Array(size) { it }
        var step = 1
        while (true) {
            val r = rank
            val by = Comparator<Int> { x, y ->
                if (r[x] != r[y]) r[x].compareTo(r[y])
                else (if (x + step < size) r[x + step] else -1).compareTo(if (y + step < size) r[y + step] else -1)
            }
            order.sortWith(by)
            val next = IntArray(size)
            for (i in 1 until size) next[order[i]] = next[order[i - 1]] + if (by.compare(order[i - 1], order[i]) < 0) 1 else 0
            rank = next
            if (next[order[size - 1]] == size - 1) break
            step = step shl 1
        }
        return IntArray(size) { order[it] }
    }

    private fun block(zp: ZpEncoder, ctx: IntArray, plain: ByteArray, from: Int, length: Int) {
        val size = length + 1
        val posn = sorted(plain, from, size)
        val data = IntArray(size)
        var markerpos = -1
        for (i in 0 until size) { val j = posn[i]; if (j > 0) data[i] = plain[from + j - 1].toInt() and 0xff else markerpos = i }
        raw(zp, 24, size)
        val fshift = if (size < 100000) { zp.bit(0); 0 } else if (size < 1000000) { zp.bit(1); zp.bit(0); 1 } else { zp.bit(1); zp.bit(1); 2 }
        val mtf = IntArray(256) { it }
        val rmtf = IntArray(256) { it }
        val freq = IntArray(FREQMAX)
        var fadd = 4
        var mtfno = 3
        for (i in 0 until size) {
            val c = data[i]
            val ctxid = minOf(CTXIDS - 1, mtfno)
            mtfno = if (i == markerpos) 256 else rmtf[c]
            var cx = 0
            var b = if (mtfno == 0) 1 else 0
            zp.bit(b, ctx, cx + ctxid)
            if (b == 0) {
                cx += CTXIDS
                b = if (mtfno == 1) 1 else 0
                zp.bit(b, ctx, cx + ctxid)
                if (b == 0) {
                    cx += CTXIDS
                    var bits = 1
                    while (bits <= 7) {
                        b = if (mtfno < (2 shl bits)) 1 else 0
                        zp.bit(b, ctx, cx)
                        if (b != 0) { binary(zp, ctx, cx, bits, mtfno - (1 shl bits)); break }
                        cx += 1 shl bits
                        bits++
                    }
                }
            }
            if (mtfno == 256) continue
            fadd += fadd shr fshift
            if (fadd > 0x10000000) { fadd = fadd shr 24; for (k in 0 until FREQMAX) freq[k] = freq[k] ushr 24 }
            var fc = fadd
            if (mtfno < FREQMAX) fc += freq[mtfno]
            var k = mtfno
            while (k >= FREQMAX) { mtf[k] = mtf[k - 1]; rmtf[mtf[k]] = k; k-- }
            while (k > 0 && Integer.compareUnsigned(fc, freq[k - 1]) >= 0) { mtf[k] = mtf[k - 1]; freq[k] = freq[k - 1]; rmtf[mtf[k]] = k; k-- }
            mtf[k] = c
            freq[k] = fc
            rmtf[c] = k
        }
    }

    /** [plain], packed. */
    fun encode(plain: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val zp = ZpEncoder(out)
        val ctx = IntArray(300)
        var at = 0
        while (at < plain.size) {
            val length = minOf(BLOCK - 1, plain.size - at)
            block(zp, ctx, plain, at, length)
            at += length
        }
        raw(zp, 24, 0)
        zp.flush()
        return out.toByteArray()
    }
}
