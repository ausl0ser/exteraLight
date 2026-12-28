/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.inline

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.utils.network.ExteraHttpClient
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import kotlin.math.abs

/**
 * M3E-шторка быстрой конвертации валют, единиц измерения и часовых поясов.
 */
class ExteraInlineConverterSheet(
    private val fragment: BaseFragment,
    private val converterUrl: String,
) : ExteraComposeBottomSheet(fragment) {

    private data class ResultRow(
        val label: String,
        val value: String,
        val sublabel: String? = null,
    )

    private sealed interface ParsedTarget {
        data class Currency(val amount: Double, val code: String, val raw: String) : ParsedTarget
        data class Unit(val amount: Double, val unit: ExteraMathEvaluator.UnitDef, val raw: String) : ParsedTarget
        data class Time(val hour: Int, val minute: Int, val zoneLabel: String, val zoneId: String, val raw: String) : ParsedTarget
        data object Invalid : ParsedTarget
    }

    private data class FxRates(
        val ratesFromUsd: Map<String, Double>,
        val updatedAtMs: Long,
        val isOfflineFallback: Boolean,
    )

    private val parsed: ParsedTarget = parseConverterUrl(converterUrl)

    private var fxRates by mutableStateOf<FxRates?>(null)
    private var fxLoading by mutableStateOf(false)
    private var copiedValue by mutableStateOf<String?>(null)

    private fun refreshFxIfNeeded(force: Boolean = false) {
        val cached = loadCachedRates()
        if (cached != null) {
            fxRates = cached
        } else if (fxRates == null) {
            fxRates = FxRates(FALLBACK_RATES_USD, 0L, isOfflineFallback = true)
        }

        val now = System.currentTimeMillis()
        if (!force && cached != null && (now - cached.updatedAtMs) < FX_REFRESH_INTERVAL_MS) {
            return
        }
        if (fxLoading) return
        fxLoading = true
        val weakSelf = WeakReference(this)
        Utilities.globalQueue.postRunnable {
            val fetched = fetchRatesFromNetwork()
            AndroidUtilities.runOnUIThread {
                val self = weakSelf.get() ?: return@runOnUIThread
                self.fxLoading = false
                if (fetched != null) {
                    self.fxRates = fetched
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun SheetContent() {
        val scheme = MaterialTheme.colorScheme
        val bottomInset = LocalExteraSafeInsets.current.bottom

        LaunchedEffect(parsed) {
            if (parsed is ParsedTarget.Currency) {
                refreshFxIfNeeded(force = false)
            }
        }

        val (title, subtitle, icon, rows) = when (val target = parsed) {
            is ParsedTarget.Currency -> {
                val rates = fxRates ?: FxRates(FALLBACK_RATES_USD, 0L, isOfflineFallback = true)
                val note = when {
                    fxLoading -> "Обновление курса…"
                    rates.isOfflineFallback || rates.updatedAtMs <= 0L -> "Офлайн-курс (ориентировочный)"
                    else -> "Курс от ${formatUpdatedAt(rates.updatedAtMs)}"
                }
                Quad(
                    "${ExteraMathEvaluator.formatResult(target.amount) ?: target.amount} ${target.code}",
                    note,
                    ExteraIcons.Sync,
                    buildCurrencyRows(target.amount, target.code, rates.ratesFromUsd),
                )
            }
            is ParsedTarget.Unit -> {
                Quad(
                    "${ExteraMathEvaluator.formatResult(target.amount) ?: target.amount} ${target.unit.label}",
                    "Категория: ${target.unit.category.title} · офлайн",
                    ExteraIcons.QueryStats,
                    buildUnitRows(target.amount, target.unit),
                )
            }
            is ParsedTarget.Time -> {
                val timeStr = String.format(Locale.US, "%02d:%02d", target.hour, target.minute)
                Quad(
                    "$timeStr ${target.zoneLabel}",
                    "Перевод по часовым поясам · офлайн",
                    ExteraIcons.Schedule,
                    buildTimeRows(target.hour, target.minute, target.zoneId),
                )
            }
            ParsedTarget.Invalid -> {
                Quad(
                    "Не удалось распознать значение",
                    "Некорректный формат ссылки конвертера",
                    ExteraIcons.Info,
                    emptyList(),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.outlineVariant.copy(alpha = 0.7f)),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedPolygonShape(MaterialShapes.Cookie9Sided))
                        .background(scheme.primaryContainer),
                ) {
                    if (parsed is ParsedTarget.Currency && fxLoading) {
                        LoadingIndicator(
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (parsed is ParsedTarget.Currency) {
                    IconButton(
                        enabled = !fxLoading,
                        onClick = { refreshFxIfNeeded(force = true) },
                    ) {
                        Icon(
                            imageVector = ExteraIcons.Refresh,
                            contentDescription = "Обновить курсы",
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (rows.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.exteraSurface.cardContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Нет доступных конвертаций для этого значения.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    rows.forEachIndexed { index, row ->
                        val shape = ListItemDefaults.segmentedShapes(index = index, count = rows.size).shape
                        val isCopied = copiedValue == row.value
                        Surface(
                            shape = shape,
                            color = MaterialTheme.exteraSurface.cardContainer,
                            onClick = { copyResult(row.value) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = row.value,
                                        style = MaterialTheme.typography.titleMediumEmphasized.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!row.sublabel.isNullOrBlank()) {
                                        Text(
                                            text = row.sublabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(onClick = { copyResult(row.value) }) {
                                    Icon(
                                        imageVector = if (isCopied) ExteraIcons.Check else ExteraIcons.ContentCopy,
                                        contentDescription = "Копировать",
                                        tint = if (isCopied) scheme.primary else scheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun copyResult(value: String) {
        try {
            AndroidUtilities.addToClipboard(value)
            copiedValue = value
            if (!fragment.isFinished && fragment.fragmentView != null && fragment.parentActivity != null) {
                BulletinFactory.of(fragment).createCopyBulletin("Скопировано: $value").show()
            }
        } catch (_: Throwable) {
        }
    }

    private fun buildCurrencyRows(amount: Double, fromCode: String, ratesFromUsd: Map<String, Double>): List<ResultRow> {
        val fromRate = resolveRate(fromCode, ratesFromUsd) ?: return emptyList()
        val usdAmount = amount / fromRate
        val out = ArrayList<ResultRow>()
        for (code in TARGET_CURRENCIES) {
            if (code == fromCode) continue
            val targetRate = resolveRate(code, ratesFromUsd) ?: continue
            val converted = usdAmount * targetRate
            val formatted = formatMoney(converted, code)
            val label = CURRENCY_LABELS[code] ?: code
            out.add(ResultRow(label = label, value = formatted))
        }
        return out
    }

    private fun resolveRate(code: String, ratesFromUsd: Map<String, Double>): Double? {
        if (code == "USD" || code == "USDT") return 1.0
        return ratesFromUsd[code]?.takeIf { it.isFinite() && it > 0.0 }
    }

    private fun formatMoney(value: Double, code: String): String {
        val decimals = when (code) {
            "JPY" -> 0
            else -> if (abs(value) >= 1000.0) 0 else 2
        }
        val formatted = String.format(Locale.US, "%,.${decimals}f", value).replace(',', ' ')
        val symbol = CURRENCY_SYMBOLS_DISPLAY[code]
        return if (symbol != null) "$formatted $symbol" else "$formatted $code"
    }

    private fun buildUnitRows(amount: Double, from: ExteraMathEvaluator.UnitDef): List<ResultRow> {
        val out = ArrayList<ResultRow>()
        for (target in ExteraMathEvaluator.UNITS) {
            if (target.category != from.category || target.id == from.id) continue
            val converted = ExteraMathEvaluator.convertUnit(amount, from, target) ?: continue
            val text = ExteraMathEvaluator.formatResult(converted) ?: continue
            out.add(ResultRow(label = target.label, value = "$text ${target.label}"))
        }
        return out
    }

    private fun buildTimeRows(hour: Int, minute: Int, fromZoneId: String): List<ResultRow> {
        val fromTz = TimeZone.getTimeZone(fromZoneId)
        val srcCal = Calendar.getInstance(fromTz).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val srcDay = srcCal.get(Calendar.DAY_OF_YEAR)
        val srcYear = srcCal.get(Calendar.YEAR)
        val instantMs = srcCal.timeInMillis

        val localTz = TimeZone.getDefault()
        val seenIds = LinkedHashSet<String>()
        val targets = ArrayList<Pair<String, TimeZone>>()

        // Сначала локальный часовой пояс устройства
        targets.add("Ваш часовой пояс (${localTz.id})" to localTz)
        seenIds.add(localTz.id)

        for ((label, id) in POPULAR_TIMEZONES) {
            val tz = TimeZone.getTimeZone(id)
            if (seenIds.add(tz.id)) {
                targets.add(label to tz)
            }
        }

        val out = ArrayList<ResultRow>(targets.size)
        for ((label, tz) in targets) {
            val dstCal = Calendar.getInstance(tz).apply { timeInMillis = instantMs }
            val hh = dstCal.get(Calendar.HOUR_OF_DAY)
            val mm = dstCal.get(Calendar.MINUTE)
            val dayDiff = computeDayDiff(srcYear, srcDay, dstCal.get(Calendar.YEAR), dstCal.get(Calendar.DAY_OF_YEAR))
            val dayBadge = when {
                dayDiff > 0 -> " (+1 д)"
                dayDiff < 0 -> " (-1 д)"
                else -> ""
            }
            val offsetHours = tz.getOffset(instantMs) / 3_600_000.0
            val offsetLabel = if (offsetHours == offsetHours.toInt().toDouble()) {
                val h = offsetHours.toInt()
                if (h >= 0) "UTC+$h" else "UTC$h"
            } else {
                if (offsetHours >= 0) "UTC+$offsetHours" else "UTC$offsetHours"
            }
            out.add(
                ResultRow(
                    label = label,
                    value = String.format(Locale.US, "%02d:%02d%s", hh, mm, dayBadge),
                    sublabel = offsetLabel,
                ),
            )
        }
        return out
    }

    private fun computeDayDiff(srcYear: Int, srcDay: Int, dstYear: Int, dstDay: Int): Int = when {
        dstYear > srcYear -> 1
        dstYear < srcYear -> -1
        else -> dstDay - srcDay
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    companion object {
        private const val FX_PREFS_NAME = "exteralight_fx_cache"
        private const val FX_RATES_KEY = "rates_json"
        private const val FX_UPDATED_KEY = "updated_at_ms"
        private const val FX_HOST = "open.er-api.com"
        private const val FX_URL = "https://open.er-api.com/v6/latest/USD"
        private const val FX_REFRESH_INTERVAL_MS = 12L * 60L * 60L * 1000L
        private const val FX_MAX_BYTES = 128 * 1024
        private const val MAX_RAW_LEN = 96

        private val TARGET_CURRENCIES = listOf("USD", "EUR", "RUB", "GBP", "UAH", "KZT", "BYN", "USDT", "CNY", "TRY", "JPY")

        private val CURRENCY_LABELS = mapOf(
            "USD" to "Доллар США (USD)",
            "EUR" to "Евро (EUR)",
            "RUB" to "Российский рубль (RUB)",
            "GBP" to "Фунт стерлингов (GBP)",
            "UAH" to "Украинская гривна (UAH)",
            "KZT" to "Казахстанский тенге (KZT)",
            "BYN" to "Белорусский рубль (BYN)",
            "USDT" to "Tether (USDT)",
            "CNY" to "Китайский юань (CNY)",
            "TRY" to "Турецкая лира (TRY)",
            "JPY" to "Японская иена (JPY)",
        )

        private val CURRENCY_SYMBOLS_DISPLAY = mapOf(
            "USD" to "$",
            "EUR" to "€",
            "RUB" to "₽",
            "GBP" to "£",
            "UAH" to "₴",
            "KZT" to "₸",
            "JPY" to "¥",
            "CNY" to "¥",
            "TRY" to "₺",
        )

        private val SYMBOL_TO_CODE = mapOf(
            "$" to "USD",
            "€" to "EUR",
            "₽" to "RUB",
            "£" to "GBP",
            "₴" to "UAH",
            "₸" to "KZT",
        )

        private val FALLBACK_RATES_USD: Map<String, Double> = mapOf(
            "USD" to 1.0,
            "USDT" to 1.0,
            "EUR" to 0.92,
            "RUB" to 92.0,
            "GBP" to 0.79,
            "UAH" to 41.0,
            "KZT" to 490.0,
            "BYN" to 3.27,
            "CNY" to 7.25,
            "TRY" to 34.0,
            "JPY" to 152.0,
        )

        private val POPULAR_TIMEZONES = listOf(
            "Москва (MSK)" to "Europe/Moscow",
            "UTC" to "UTC",
            "Нью-Йорк (EST)" to "America/New_York",
            "Лос-Анджелес (PST)" to "America/Los_Angeles",
            "Центральная Европа (CET)" to "Europe/Berlin",
            "Алматы (ALMT)" to "Asia/Almaty",
            "Екатеринбург (ЕКБ)" to "Asia/Yekaterinburg",
        )

        private val ZONE_MAP = mapOf(
            "MSK" to "Europe/Moscow",
            "МСК" to "Europe/Moscow",
            "UTC" to "UTC",
            "GMT" to "GMT",
            "EST" to "America/New_York",
            "EDT" to "America/New_York",
            "PST" to "America/Los_Angeles",
            "PDT" to "America/Los_Angeles",
            "CET" to "Europe/Berlin",
            "CEST" to "Europe/Berlin",
            "EET" to "Europe/Helsinki",
            "ЕКБ" to "Asia/Yekaterinburg",
            "ALMT" to "Asia/Almaty",
        )

        private val TIME_PARSE_REGEX = Pattern.compile(
            """^([01]?\d|2[0-3]):([0-5]\d)\s+([A-ZА-ЯЁ]+(?:[+-](?:1[0-4]|\d))?)$""",
            Pattern.CASE_INSENSITIVE,
        )

        private val NUMBER_TOKEN_REGEX = Pattern.compile(
            """(\d{1,3}(?:[ \u00A0]\d{3})*(?:[.,]\d{1,4})?|\d+(?:[.,]\d{1,4})?)""",
        )

        private val fxHttpClient: OkHttpClient by lazy {
            ExteraHttpClient.client.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }

        private fun formatUpdatedAt(ms: Long): String {
            return try {
                SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(ms))
            } catch (_: Throwable) {
                "обновлён"
            }
        }

        private fun loadCachedRates(): FxRates? {
            return try {
                val prefs = ApplicationLoader.applicationContext.getSharedPreferences(FX_PREFS_NAME, Context.MODE_PRIVATE)
                val raw = prefs.getString(FX_RATES_KEY, null) ?: return null
                val updatedAt = prefs.getLong(FX_UPDATED_KEY, 0L)
                val parsed = parseRatesJson(raw) ?: return null
                FxRates(parsed, updatedAt, isOfflineFallback = false)
            } catch (_: Throwable) {
                null
            }
        }

        private fun saveCachedRates(ratesJson: String, updatedAtMs: Long) {
            try {
                ApplicationLoader.applicationContext
                    .getSharedPreferences(FX_PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(FX_RATES_KEY, ratesJson)
                    .putLong(FX_UPDATED_KEY, updatedAtMs)
                    .apply()
            } catch (_: Throwable) {
            }
        }

        private fun fetchRatesFromNetwork(): FxRates? {
            return try {
                val uri = Uri.parse(FX_URL)
                if (!"https".equals(uri.scheme, ignoreCase = true) || !FX_HOST.equals(uri.host, ignoreCase = true)) {
                    return null
                }
                val request = Request.Builder()
                    .url(FX_URL)
                    .header("Accept", "application/json")
                    .build()
                fxHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return null
                    if (!FX_HOST.equals(response.request.url.host, ignoreCase = true)) return null
                    val body = response.body ?: return null
                    val raw = body.byteStream().use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(4096)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > FX_MAX_BYTES) return null
                            out.write(buf, 0, n)
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                    val rates = parseRatesJson(raw) ?: return null
                    val now = System.currentTimeMillis()
                    val compact = JSONObject().apply {
                        val ratesObj = JSONObject()
                        rates.forEach { (k, v) -> ratesObj.put(k, v) }
                        put("rates", ratesObj)
                    }.toString()
                    saveCachedRates(compact, now)
                    FxRates(rates, now, isOfflineFallback = false)
                }
            } catch (_: Throwable) {
                null
            }
        }

        private fun parseRatesJson(raw: String): Map<String, Double>? {
            return try {
                val obj = JSONObject(raw)
                val ratesObj = obj.optJSONObject("rates") ?: return null
                val map = HashMap<String, Double>()
                for (code in TARGET_CURRENCIES) {
                    if (code == "USDT") continue
                    if (ratesObj.has(code)) {
                        val v = ratesObj.optDouble(code, Double.NaN)
                        if (v.isFinite() && v > 0.0) {
                            map[code] = v
                        }
                    }
                }
                if (map.isEmpty()) null else map
            } catch (_: Throwable) {
                null
            }
        }

        private fun parseConverterUrl(url: String): ParsedTarget {
            if (!ExteraInlineHighlights.isConverterUrl(url)) return ParsedTarget.Invalid
            val rest = url.removePrefix(ExteraInlineHighlights.URL_SCHEME_PREFIX)
            val slash = rest.indexOf('/')
            if (slash <= 0 || slash >= rest.length - 1) return ParsedTarget.Invalid
            val category = rest.substring(0, slash)
            val raw = Uri.decode(rest.substring(slash + 1))?.trim().orEmpty()
            if (raw.isEmpty() || raw.length > MAX_RAW_LEN) return ParsedTarget.Invalid

            return when (category) {
                ExteraInlineHighlights.CATEGORY_CURRENCY -> parseCurrency(raw)
                ExteraInlineHighlights.CATEGORY_UNIT -> parseUnit(raw)
                ExteraInlineHighlights.CATEGORY_TIME -> parseTime(raw)
                else -> ParsedTarget.Invalid
            }
        }

        private fun parseCurrency(raw: String): ParsedTarget {
            val matcher = NUMBER_TOKEN_REGEX.matcher(raw)
            if (!matcher.find()) return ParsedTarget.Invalid
            val numStr = matcher.group(1)
                ?.replace(" ", "")
                ?.replace("\u00A0", "")
                ?.replace(',', '.')
                ?: return ParsedTarget.Invalid
            val amount = numStr.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return ParsedTarget.Invalid

            val remainder = (raw.substring(0, matcher.start()) + " " + raw.substring(matcher.end())).trim()
            val code = SYMBOL_TO_CODE[remainder]
                ?: remainder.uppercase(Locale.ROOT).takeIf { it in TARGET_CURRENCIES }
                ?: return ParsedTarget.Invalid
            return ParsedTarget.Currency(amount, code, raw)
        }

        private fun parseUnit(raw: String): ParsedTarget {
            val matcher = NUMBER_TOKEN_REGEX.matcher(raw)
            if (!matcher.find()) return ParsedTarget.Invalid
            val numStr = matcher.group(1)
                ?.replace(" ", "")
                ?.replace("\u00A0", "")
                ?.replace(',', '.')
                ?: return ParsedTarget.Invalid
            val amount = numStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return ParsedTarget.Invalid
            val unitRaw = raw.substring(matcher.end()).trim()
            val unit = ExteraMathEvaluator.findUnit(unitRaw) ?: return ParsedTarget.Invalid
            return ParsedTarget.Unit(amount, unit, raw)
        }

        private fun parseTime(raw: String): ParsedTarget {
            val matcher = TIME_PARSE_REGEX.matcher(raw)
            if (!matcher.matches()) return ParsedTarget.Invalid
            val hour = matcher.group(1)?.toIntOrNull() ?: return ParsedTarget.Invalid
            val minute = matcher.group(2)?.toIntOrNull() ?: return ParsedTarget.Invalid
            if (hour !in 0..23 || minute !in 0..59) return ParsedTarget.Invalid
            val zoneRaw = matcher.group(3)?.uppercase(Locale.ROOT) ?: return ParsedTarget.Invalid

            val zoneId = when {
                zoneRaw.startsWith("GMT+") || zoneRaw.startsWith("GMT-") -> zoneRaw
                zoneRaw.startsWith("UTC+") || zoneRaw.startsWith("UTC-") -> "GMT" + zoneRaw.removePrefix("UTC")
                else -> ZONE_MAP[zoneRaw] ?: return ParsedTarget.Invalid
            }
            return ParsedTarget.Time(hour, minute, zoneRaw, zoneId, raw)
        }
    }
}
