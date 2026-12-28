/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.docviewer

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

const val AUTO_ENCODING_ID = "auto"

enum class DocumentEncoding(
    val id: String,
    val label: String,
    val charset: Charset,
) {
    UTF_8("utf-8", "UTF-8", Charsets.UTF_8),
    UTF_8_BOM("utf-8-bom", "UTF-8 BOM", Charsets.UTF_8),
    UTF_16_LE("utf-16le", "UTF-16 LE", Charsets.UTF_16LE),
    UTF_16_BE("utf-16be", "UTF-16 BE", Charsets.UTF_16BE),
    WINDOWS_1251("windows-1251", "Windows-1251", Charset.forName("windows-1251")),
    KOI8_R("koi8-r", "KOI8-R", Charset.forName("KOI8-R")),
    IBM866("ibm866", "CP866", Charset.forName("IBM866")),
    ISO_8859_1("iso-8859-1", "ISO-8859-1", Charsets.ISO_8859_1);

    companion object {
        val selectableList: List<DocumentEncoding> = listOf(
            UTF_8,
            WINDOWS_1251,
            KOI8_R,
            IBM866,
            UTF_16_LE,
            UTF_16_BE,
            ISO_8859_1,
        )

        fun fromId(id: String?): DocumentEncoding? {
            if (id.isNullOrBlank()) return null
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
        }
    }
}

object DocumentEncodingDetector {

    private const val FREQUENT_RU_LOWER = "оеаинтср"

    fun isLikelyBinary(sample: ByteArray, length: Int): Boolean {
        val len = length.coerceIn(0, sample.size)
        if (len == 0) return false

        // BOM indicates text encoding even if zero bytes appear later.
        if (hasUtf16LeBom(sample, len) || hasUtf16BeBom(sample, len)) {
            return false
        }
        val startOffset = if (hasUtf8Bom(sample, len)) 3 else 0
        if (startOffset >= len) return false

        // UTF-16 without BOM: alternating zero bytes paired with printable ASCII.
        if (detectUtf16WithoutBom(sample, len) != null) {
            return false
        }

        var controlBytes = 0
        var checked = 0
        for (i in startOffset until len) {
            val b = sample[i].toInt() and 0xFF
            if (b == 0x00) {
                return true
            }
            if ((b in 0x01..0x08) || (b in 0x0E..0x1F)) {
                // Allow form feed (0x0C) and ANSI escape (0x1B).
                if (b != 0x0C && b != 0x1B) {
                    controlBytes++
                }
            }
            checked++
        }
        return checked > 0 && controlBytes.toDouble() / checked > 0.10
    }

    fun detect(sample: ByteArray, length: Int): DocumentEncoding {
        val len = length.coerceIn(0, sample.size)
        if (len == 0) return DocumentEncoding.UTF_8

        if (hasUtf8Bom(sample, len)) return DocumentEncoding.UTF_8_BOM
        if (hasUtf16LeBom(sample, len)) return DocumentEncoding.UTF_16_LE
        if (hasUtf16BeBom(sample, len)) return DocumentEncoding.UTF_16_BE

        detectUtf16WithoutBom(sample, len)?.let { return it }

        if (isValidUtf8Sample(sample, len)) {
            return DocumentEncoding.UTF_8
        }

        // Single-byte Cyrillic scoring.
        val cp1251Score = scoreCyrillic(sample, len, DocumentEncoding.WINDOWS_1251.charset)
        val koi8rScore = scoreCyrillic(sample, len, DocumentEncoding.KOI8_R.charset)
        val ibm866Score = scoreCyrillic(sample, len, DocumentEncoding.IBM866.charset)

        var bestEnc = DocumentEncoding.ISO_8859_1
        var bestScore = 0
        if (cp1251Score > bestScore) {
            bestScore = cp1251Score
            bestEnc = DocumentEncoding.WINDOWS_1251
        }
        if (koi8rScore > bestScore) {
            bestScore = koi8rScore
            bestEnc = DocumentEncoding.KOI8_R
        }
        if (ibm866Score > bestScore) {
            bestScore = ibm866Score
            bestEnc = DocumentEncoding.IBM866
        }
        return bestEnc
    }

    fun decodeBytes(bytes: ByteArray, encoding: DocumentEncoding): String {
        if (bytes.isEmpty()) return ""
        var offset = 0
        when (encoding) {
            DocumentEncoding.UTF_8, DocumentEncoding.UTF_8_BOM -> {
                if (hasUtf8Bom(bytes, bytes.size)) offset = 3
            }
            DocumentEncoding.UTF_16_LE -> {
                if (hasUtf16LeBom(bytes, bytes.size)) offset = 2
            }
            DocumentEncoding.UTF_16_BE -> {
                if (hasUtf16BeBom(bytes, bytes.size)) offset = 2
            }
            else -> Unit
        }
        val decoder = encoding.charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes, offset, (bytes.size - offset).coerceAtLeast(0))).toString()
        } catch (_: Throwable) {
            String(bytes, offset, (bytes.size - offset).coerceAtLeast(0), encoding.charset)
        }
    }

    private fun hasUtf8Bom(b: ByteArray, len: Int): Boolean =
        len >= 3 && (b[0].toInt() and 0xFF) == 0xEF && (b[1].toInt() and 0xFF) == 0xBB && (b[2].toInt() and 0xFF) == 0xBF

    private fun hasUtf16LeBom(b: ByteArray, len: Int): Boolean =
        len >= 2 && (b[0].toInt() and 0xFF) == 0xFF && (b[1].toInt() and 0xFF) == 0xFE

    private fun hasUtf16BeBom(b: ByteArray, len: Int): Boolean =
        len >= 2 && (b[0].toInt() and 0xFF) == 0xFE && (b[1].toInt() and 0xFF) == 0xFF

    private fun detectUtf16WithoutBom(sample: ByteArray, len: Int): DocumentEncoding? {
        if (len < 4) return null
        val pairs = len / 2
        var evenZeros = 0
        var oddZeros = 0
        var lePrintablePairs = 0
        var bePrintablePairs = 0

        for (i in 0 until pairs) {
            val b0 = sample[i * 2].toInt() and 0xFF
            val b1 = sample[i * 2 + 1].toInt() and 0xFF
            if (b0 == 0x00) {
                evenZeros++
                if (isPrintableOrWhitespaceAscii(b1)) bePrintablePairs++
            }
            if (b1 == 0x00) {
                oddZeros++
                if (isPrintableOrWhitespaceAscii(b0)) lePrintablePairs++
            }
        }
        val minZeroPairs = (pairs * 0.30).toInt().coerceAtLeast(2)
        if (oddZeros >= minZeroPairs && evenZeros < pairs * 0.05 && lePrintablePairs >= oddZeros * 0.75) {
            return DocumentEncoding.UTF_16_LE
        }
        if (evenZeros >= minZeroPairs && oddZeros < pairs * 0.05 && bePrintablePairs >= evenZeros * 0.75) {
            return DocumentEncoding.UTF_16_BE
        }
        return null
    }

    private fun isPrintableOrWhitespaceAscii(b: Int): Boolean =
        b in 0x20..0x7E || b == 0x09 || b == 0x0A || b == 0x0D

    private fun isValidUtf8Sample(sample: ByteArray, len: Int): Boolean {
        val trimEnd = findSafeUtf8PrefixLength(sample, len)
        if (trimEnd <= 0) return true
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(sample, 0, trimEnd))
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun findSafeUtf8PrefixLength(sample: ByteArray, len: Int): Int {
        var end = len
        var continuation = 0
        var i = len - 1
        while (i >= 0 && continuation < 3) {
            val b = sample[i].toInt() and 0xFF
            if ((b and 0xC0) == 0x80) {
                continuation++
                i--
            } else {
                val expected = when {
                    (b and 0xE0) == 0xC0 -> 2
                    (b and 0xF0) == 0xE0 -> 3
                    (b and 0xF8) == 0xF0 -> 4
                    else -> 1
                }
                if (expected > 1 && continuation + 1 < expected) {
                    end = i
                }
                break
            }
        }
        return end
    }

    private fun scoreCyrillic(sample: ByteArray, len: Int, charset: Charset): Int {
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        val text = try {
            decoder.decode(ByteBuffer.wrap(sample, 0, len)).toString()
        } catch (_: Throwable) {
            return Int.MIN_VALUE
        }

        var score = 0
        var prevIsRuLower = false
        var prevIsWordStart = true

        for (i in 0 until text.length) {
            val ch = text[i]
            val isRuLower = ch in 'а'..'я' || ch == 'ё'
            val isRuUpper = ch in 'А'..'Я' || ch == 'Ё'

            when {
                isRuLower -> {
                    if (prevIsRuLower || !prevIsWordStart) {
                        score += 3
                    } else {
                        score += 2
                    }
                    if (FREQUENT_RU_LOWER.indexOf(ch) >= 0) {
                        score += 1
                    }
                    prevIsRuLower = true
                    prevIsWordStart = false
                }
                isRuUpper -> {
                    if (prevIsRuLower) {
                        score -= 4
                    } else if (prevIsWordStart) {
                        score += 2
                    } else {
                        score += 1
                    }
                    prevIsRuLower = false
                    prevIsWordStart = false
                }
                ch in '\u2500'..'\u259F' -> {
                    // Box drawing / shade pseudo-graphics typical of mis-decoded CP866/KOI8-R.
                    score -= 2
                    prevIsRuLower = false
                    prevIsWordStart = true
                }
                ch == '\uFFFD' || ch in '\u0080'..'\u009F' || ch == '¤' || ch == '§' || ch == '©' || ch == '®' || ch == '¬' -> {
                    score -= 2
                    prevIsRuLower = false
                    prevIsWordStart = true
                }
                else -> {
                    prevIsRuLower = false
                    prevIsWordStart = ch.isWhitespace() || !ch.isLetterOrDigit()
                }
            }
        }
        return score
    }
}
