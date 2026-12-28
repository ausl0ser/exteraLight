/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.inline

import android.net.Uri
import android.text.Spannable
import android.text.Spanned
import android.text.style.ClickableSpan
import android.text.style.URLSpan
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import org.telegram.ui.Components.URLSpanMono
import org.telegram.ui.Components.URLSpanNoUnderline
import java.util.regex.Pattern

/**
 * Быстрая inline-подсветка валют, единиц измерения и времени с часовым поясом.
 * Не затирает существующие ссылки, код, упоминания и кликабельные спаны.
 */
object ExteraInlineHighlights {

    const val URL_SCHEME_PREFIX = "etlconv://"
    const val CATEGORY_CURRENCY = "currency"
    const val CATEGORY_UNIT = "unit"
    const val CATEGORY_TIME = "time"

    private const val MAX_TEXT_LEN = 4096
    private const val MAX_SPANS = 24

    private val CURRENCY_SYMBOLS = "[$€₽£₴₸]"
    private val CURRENCY_CODES = "(?:USDT|USD|EUR|RUB|GBP|UAH|KZT|BYN|JPY|CNY|TRY)"
    private val NUMBER_PATTERN = """\d{1,3}(?:[ \u00A0]\d{3})*(?:[.,]\d{1,4})?|\d+(?:[.,]\d{1,4})?"""

    private val CURRENCY_REGEX: Pattern = Pattern.compile(
        "(?<![\\p{L}\\p{N}])(" +
            CURRENCY_SYMBOLS + "[ \\u00A0]?(?:" + NUMBER_PATTERN + ")" +
            "|(?:" + NUMBER_PATTERN + ")[ \\u00A0]?" + CURRENCY_SYMBOLS +
            "|" + CURRENCY_CODES + "[ \\u00A0]+(?:" + NUMBER_PATTERN + ")" +
            "|(?:" + NUMBER_PATTERN + ")[ \\u00A0]+" + CURRENCY_CODES +
            ")(?![\\p{L}\\p{N}])",
        Pattern.CASE_INSENSITIVE,
    )

    private val UNIT_REGEX: Pattern = Pattern.compile(
        """(?<![\p{L}\p{N}])((?:\d{1,3}(?:[ \u00A0]\d{3})*(?:[.,]\d{1,4})?|\d+(?:[.,]\d{1,4})?)[ \u00A0]?(?:km/h|км/ч|mph|°C|°F|GB|ГБ|MB|МБ|TB|ТБ|km|км|cm|см|mm|мм|mi|миль|ft|inches|inch|дюймов|дюйма|дюйм|kg|кг|lb|oz|ml|мл|gal|m|м|g|г|l|л))(?![\p{L}\p{N}/])""",
        Pattern.CASE_INSENSITIVE,
    )

    private val YEAR_GRAM_REGEX: Pattern = Pattern.compile(
        """^(?:19|20)\d{2}[ \u00A0]?г\.?$""",
        Pattern.CASE_INSENSITIVE,
    )

    private val TIME_REGEX: Pattern = Pattern.compile(
        """(?<![\p{L}\p{N}])((?:[01]?\d|2[0-3]):[0-5]\d[ \u00A0]+(?:МСК|MSK|(?:UTC|GMT)(?:[+-](?:1[0-4]|\d))?|EST|EDT|PST|PDT|CET|CEST|EET|ЕКБ|ALMT))(?![\p{L}\p{N}])""",
        Pattern.CASE_INSENSITIVE,
    )

    @JvmStatic
    fun isConverterUrl(url: String?): Boolean =
        url != null && url.startsWith(URL_SCHEME_PREFIX)

    @JvmStatic
    fun apply(text: CharSequence?) {
        if (!ExteraLightStyleConfig.inlineHighlightsEnabled) return
        if (text !is Spannable) return
        val len = text.length
        if (len < 2 || len > MAX_TEXT_LEN) return

        var added = 0
        added = applyPattern(text, CURRENCY_REGEX, CATEGORY_CURRENCY, added)
        if (added >= MAX_SPANS) return
        added = applyPattern(text, TIME_REGEX, CATEGORY_TIME, added)
        if (added >= MAX_SPANS) return
        applyPattern(text, UNIT_REGEX, CATEGORY_UNIT, added)
    }

    private fun applyPattern(
        spannable: Spannable,
        pattern: Pattern,
        category: String,
        currentCount: Int,
    ): Int {
        var count = currentCount
        val matcher = pattern.matcher(spannable)
        while (count < MAX_SPANS && matcher.find()) {
            val start = matcher.start(1)
            val end = matcher.end(1)
            if (start < 0 || end <= start || end > spannable.length) continue
            if (hasConflict(spannable, start, end)) continue
            val raw = spannable.subSequence(start, end).toString().trim()
            if (raw.isEmpty()) continue
            if (category == CATEGORY_UNIT && YEAR_GRAM_REGEX.matcher(raw).matches()) continue
            val encoded = Uri.encode(raw) ?: continue
            val span = URLSpanNoUnderline("$URL_SCHEME_PREFIX$category/$encoded")
            spannable.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            count++
        }
        return count
    }

    private fun hasConflict(spannable: Spannable, start: Int, end: Int): Boolean {
        val urls = spannable.getSpans(start, end, URLSpan::class.java)
        if (!urls.isNullOrEmpty()) return true
        val clickables = spannable.getSpans(start, end, ClickableSpan::class.java)
        if (!clickables.isNullOrEmpty()) return true
        val monos = spannable.getSpans(start, end, URLSpanMono::class.java)
        if (!monos.isNullOrEmpty()) return true
        return false
    }
}
