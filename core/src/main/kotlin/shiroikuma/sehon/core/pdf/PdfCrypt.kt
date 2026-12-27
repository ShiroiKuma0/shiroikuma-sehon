package shiroikuma.sehon.core.pdf

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The encryption of a PDF that opens without a password: one whose maker set restrictions —
 * no printing, no copying, no changes — and no password for reading. Every reader opens such a
 * file by trying the empty password; so does this. The strings and streams of the file are
 * encrypted with a key made from what the file itself holds, and whatever is added to the file
 * must be encrypted with the same key, or readers show it as noise.
 *
 * Nothing is removed: the file keeps its encryption and its restrictions as they are. A file
 * that needs a password to be read does not open here.
 */
internal class PdfCrypt private constructor(
    private val key: ByteArray,
    private val strings: Method,
    private val streams: Method,
    /** Whether the block of XMP is encrypted with the other streams. */
    val metadata: Boolean,
    /** What was found, for the diagnostics. */
    val note: String,
) {
    internal enum class Method { NONE, RC4, AES, AES256 }

    /** [value] with every string in it decrypted, or encrypted, as a part of object [number]. */
    fun values(value: PdfValue, number: Int, generation: Int, encrypt: Boolean): PdfValue = when {
        strings == Method.NONE -> value
        value is PdfString -> PdfString(run(strings, value.bytes, number, generation, encrypt))
        value is PdfArray -> PdfArray(value.items.map { values(it, number, generation, encrypt) })
        value is PdfDict -> PdfDict(LinkedHashMap<String, PdfValue>().also { m -> value.entries.forEach { (k, v) -> m[k] = values(v, number, generation, encrypt) } })
        else -> value
    }

    /** The bytes of the stream of object [number], decrypted or encrypted. */
    fun stream(bytes: ByteArray, number: Int, generation: Int, encrypt: Boolean): ByteArray = run(streams, bytes, number, generation, encrypt)

    private fun run(method: Method, bytes: ByteArray, number: Int, generation: Int, encrypt: Boolean): ByteArray = when (method) {
        Method.NONE -> bytes
        Method.RC4 -> rc4(objectKey(number, generation, salted = false), bytes)
        Method.AES -> aes(objectKey(number, generation, salted = true), bytes, encrypt)
        Method.AES256 -> aes(key, bytes, encrypt)
    }

    /** The key of one object: the file's key, the object's number and generation, and for AES four bytes more. */
    private fun objectKey(number: Int, generation: Int, salted: Boolean): ByteArray {
        val md5 = MessageDigest.getInstance("MD5")
        md5.update(key)
        md5.update(byteArrayOf(number.toByte(), (number shr 8).toByte(), (number shr 16).toByte(), generation.toByte(), (generation shr 8).toByte()))
        if (salted) md5.update(SALT)
        return md5.digest().copyOf(minOf(key.size + 5, 16))
    }

    internal companion object {
        private val PAD = intArrayOf(
            0x28, 0xBF, 0x4E, 0x5E, 0x4E, 0x75, 0x8A, 0x41, 0x64, 0x00, 0x4E, 0x56, 0xFF, 0xFA, 0x01, 0x08,
            0x2E, 0x2E, 0x00, 0xB6, 0xD0, 0x68, 0x3E, 0x80, 0x2F, 0x0C, 0xA9, 0xFE, 0x64, 0x53, 0x69, 0x7A,
        ).map { it.toByte() }.toByteArray()
        private val SALT = "sAlT".toByteArray(Charsets.ISO_8859_1)
        private val random = SecureRandom()

        /**
         * Opens the encryption [dict] describes with the empty password. [id] is the first half of
         * the file's identifier; [resolve] follows a reference. Throws [PdfProblem] for a file that
         * needs a password, and for an encryption the app does not know.
         */
        fun open(dict: PdfDict, id: ByteArray, resolve: (PdfValue?) -> PdfValue?): PdfCrypt {
            fun number(name: String): Long? = (resolve(dict[name]) as? PdfNumber)?.long
            fun bytes(name: String): ByteArray = (resolve(dict[name]) as? PdfString)?.bytes ?: ByteArray(0)
            val v = number("V")?.toInt() ?: 0
            val r = number("R")?.toInt() ?: 2
            val p = (number("P") ?: 0L).toInt()
            val o = bytes("O")
            val u = bytes("U")
            val metadata = (resolve(dict["EncryptMetadata"]) as? PdfBool)?.value ?: true
            val filters = resolve(dict["CF"]) as? PdfDict
            fun method(name: String): Method {
                val filter = (resolve(dict[name]) as? PdfName)?.name ?: return Method.NONE
                if (filter == "Identity") return Method.NONE
                return when (val how = ((resolve(filters?.get(filter)) as? PdfDict)?.let { resolve(it["CFM"]) } as? PdfName)?.name) {
                    "V2" -> Method.RC4
                    "AESV2" -> Method.AES
                    "AESV3" -> Method.AES256
                    "None", null -> Method.NONE
                    else -> throw PdfProblem(PdfTrouble.ENCRYPTED, "encrypted in a way the app does not know: $how")
                }
            }
            val strings: Method
            val streams: Method
            when (v) {
                1, 2, 3 -> { strings = Method.RC4; streams = Method.RC4 }
                4, 5 -> { strings = method("StrF"); streams = method("StmF") }
                else -> throw PdfProblem(PdfTrouble.ENCRYPTED, "encrypted in a way the app does not know: V $v")
            }
            val key = if (v == 5) newKey(r, u, bytes("UE")) else oldKey(v, r, p, o, u, id, metadata, number("Length")?.toInt())
            if (key == null) throw PdfProblem(PdfTrouble.ENCRYPTED, "needs a password")
            return PdfCrypt(key, strings, streams, metadata || v < 4, "encrypt=V$v/R$r strings=$strings streams=$streams metadata=${metadata || v < 4} bits=${key.size * 8} p=$p")
        }

        /** The file's key under the empty password, for RC4 and AES of 128 bits; null where the empty password is not the file's. */
        private fun oldKey(v: Int, r: Int, p: Int, o: ByteArray, u: ByteArray, id: ByteArray, metadata: Boolean, length: Int?): ByteArray? {
            if (o.size < 32 || u.size < 32 || r !in 2..4) return null
            val named = (length ?: 40) / 8
            // A file of the fourth version has a key of 128 bits whatever it says; what it says is tried after.
            val lengths = when (v) { 1 -> listOf(5); 4 -> listOf(16, named); else -> listOf(named) }.filter { it in 5..16 }.distinct()
            lengths.forEach { n ->
                val md5 = MessageDigest.getInstance("MD5")
                md5.update(PAD); md5.update(o, 0, 32)
                md5.update(byteArrayOf(p.toByte(), (p shr 8).toByte(), (p shr 16).toByte(), (p shr 24).toByte()))
                md5.update(id)
                if (r >= 4 && !metadata) md5.update(byteArrayOf(-1, -1, -1, -1))
                var key = md5.digest()
                if (r >= 3) repeat(50) { key = MessageDigest.getInstance("MD5").digest(key.copyOf(n)) }
                key = key.copyOf(n)
                // The key is the right one where it makes the entry the file keeps for the user's password.
                val right = if (r == 2) rc4(key, PAD).contentEquals(u.copyOf(32)) else {
                    var x = MessageDigest.getInstance("MD5").digest(PAD + id)
                    for (i in 0..19) x = rc4(ByteArray(n) { (key[it].toInt() xor i).toByte() }, x)
                    x.contentEquals(u.copyOf(16))
                }
                if (right) return key
            }
            return null
        }

        /** The file's key under the empty password, for AES of 256 bits; null where the empty password is not the file's. */
        private fun newKey(r: Int, u: ByteArray, ue: ByteArray): ByteArray? {
            if (u.size < 48 || ue.size < 32 || r !in 5..6) return null
            if (!hash(u.copyOfRange(32, 40), r).contentEquals(u.copyOf(32))) return null
            val cipher = Cipher.getInstance("AES/CBC/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(hash(u.copyOfRange(40, 48), r), "AES"), IvParameterSpec(ByteArray(16)))
            return cipher.doFinal(ue, 0, 32)
        }

        /** The hash of the empty password with [salt]: SHA-256, and from the sixth revision on the long way round. */
        private fun hash(salt: ByteArray, r: Int): ByteArray {
            var k = MessageDigest.getInstance("SHA-256").digest(salt)
            if (r < 6) return k
            var round = 0
            while (true) {
                val block = ByteArray(k.size * 64).also { for (i in 0 until 64) System.arraycopy(k, 0, it, i * k.size, k.size) }
                val cipher = Cipher.getInstance("AES/CBC/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(k.copyOf(16), "AES"), IvParameterSpec(k.copyOfRange(16, 32)))
                val e = cipher.doFinal(block)
                val pick = (0 until 16).sumOf { e[it].toInt() and 0xFF } % 3
                k = MessageDigest.getInstance(arrayOf("SHA-256", "SHA-384", "SHA-512")[pick]).digest(e)
                round++
                if (round >= 64 && (e[e.size - 1].toInt() and 0xFF) <= round - 32) break
            }
            return k.copyOf(32)
        }

        /** RC4, which is its own inverse. Written out here: not every platform still offers it. */
        private fun rc4(key: ByteArray, data: ByteArray): ByteArray {
            val s = IntArray(256) { it }
            var j = 0
            for (i in 0 until 256) { j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF; val t = s[i]; s[i] = s[j]; s[j] = t }
            val out = ByteArray(data.size)
            var a = 0
            var b = 0
            for (n in data.indices) {
                a = (a + 1) and 0xFF; b = (b + s[a]) and 0xFF
                val t = s[a]; s[a] = s[b]; s[b] = t
                out[n] = (data[n].toInt() xor s[(s[a] + s[b]) and 0xFF]).toByte()
            }
            return out
        }

        /** AES in blocks chained to each other; the first sixteen bytes of what is stored say where the chain starts. */
        private fun aes(key: ByteArray, data: ByteArray, encrypt: Boolean): ByteArray {
            if (encrypt) {
                val iv = ByteArray(16).also(random::nextBytes)
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                return iv + cipher.doFinal(data)
            }
            if (data.size < 32) return ByteArray(0)
            val whole = (data.size - 16) / 16 * 16
            return try {
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(data, 0, 16))
                cipher.doFinal(data, 16, whole)
            } catch (e: java.security.GeneralSecurityException) {
                // A stream whose last block is not filled up as it should be is taken as it comes.
                val cipher = Cipher.getInstance("AES/CBC/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(data, 0, 16))
                cipher.doFinal(data, 16, whole)
            }
        }
    }
}
