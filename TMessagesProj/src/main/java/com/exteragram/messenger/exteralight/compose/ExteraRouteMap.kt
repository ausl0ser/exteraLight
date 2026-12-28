/*
 * This is the source code of exteraLight for Android.
 *
 * Licensed under the GNU GPL v. 3 or later.
 */

package com.exteragram.messenger.exteralight.compose

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import java.util.Locale
import java.util.TimeZone
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

@Immutable
data class GeoPoint(
    val lat: Float,
    val lon: Float,
    val code: String,
)

private object WorldDotMap {
    const val COLS = 72
    const val ROWS = 32
    const val ASPECT = COLS.toFloat() / ROWS.toFloat()
    const val LON_MIN = -170f
    const val LON_MAX = 175f
    const val LAT_MAX = 74f
    const val LAT_MIN = -52f

    // 72x32 dot-matrix world land mask (Equirectangular, lon -170..175, lat 74..-52)
    private val MASK = arrayOf(
        ".......................########...................#############.........",
        ".##############........#######.........####....#######################..",
        ".#################......#####.###....##################################.",
        ".##################......##..........#################################..",
        ".#.....############..##...........#..################################...",
        "........###########.####.........###.############################..##...",
        ".........###############...........#############################........",
        ".........##############............#############################........",
        "..........###########.............##..#########################.........",
        "..........##########..............#......###################....#.......",
        "...........########...............####.....##################..#........",
        "...........########..............#########.##################...........",
        "............###...#..............#############.##############...........",
        ".............##...#.............###########.###...#########.............",
        "..............####..............###############....###.###..............",
        "................##..............##############.....##...##..............",
        ".................#..#...........##############......#...##..............",
        "...................####..........############.......#...##...#..........",
        "...................#####.............########..........#...#............",
        "...................#######............######..............##............",
        "...................########...........######...................##.......",
        "...................#########..........######.....................#......",
        "....................########..........######...................##.......",
        "....................#######...........######.#...............#####......",
        ".....................######...........#####..#..............######......",
        ".....................######...........#####................########.....",
        ".....................#####.............###.................########.....",
        ".....................####..............###.................########.....",
        "....................####........................................###.....",
        "....................###.................................................",
        "....................##..................................................",
        "....................##..................................................",
    )

    // Packed [nx0, ny0, nx1, ny1, ...] in normalized [0..1] map coordinates.
    val dots: FloatArray = run {
        var count = 0
        for (r in MASK.indices) {
            val row = MASK[r]
            for (c in row.indices) {
                if (row[c] == '#') count++
            }
        }
        val arr = FloatArray(count * 2)
        var idx = 0
        for (r in MASK.indices) {
            val row = MASK[r]
            val ny = (r + 0.5f) / ROWS.toFloat()
            for (c in row.indices) {
                if (row[c] == '#') {
                    arr[idx++] = (c + 0.5f) / COLS.toFloat()
                    arr[idx++] = ny
                }
            }
        }
        arr
    }

    fun projectX(lon: Float): Float =
        ((lon - LON_MIN) / (LON_MAX - LON_MIN)).coerceIn(0.02f, 0.98f)

    fun projectY(lat: Float): Float =
        ((LAT_MAX - lat) / (LAT_MAX - LAT_MIN)).coerceIn(0.04f, 0.96f)
}

private val COUNTRY_COORDS: Map<String, GeoPoint> = mapOf(
    "NL" to GeoPoint(52.37f, 4.90f, "NL"),
    "DE" to GeoPoint(50.11f, 8.68f, "DE"),
    "FI" to GeoPoint(60.17f, 24.94f, "FI"),
    "SE" to GeoPoint(59.33f, 18.07f, "SE"),
    "NO" to GeoPoint(59.91f, 10.75f, "NO"),
    "DK" to GeoPoint(55.68f, 12.57f, "DK"),
    "IS" to GeoPoint(64.15f, -21.94f, "IS"),
    "GB" to GeoPoint(51.51f, -0.13f, "GB"),
    "UK" to GeoPoint(51.51f, -0.13f, "GB"),
    "IE" to GeoPoint(53.35f, -6.26f, "IE"),
    "FR" to GeoPoint(48.86f, 2.35f, "FR"),
    "ES" to GeoPoint(40.42f, -3.70f, "ES"),
    "PT" to GeoPoint(38.72f, -9.14f, "PT"),
    "IT" to GeoPoint(45.46f, 9.19f, "IT"),
    "CH" to GeoPoint(47.37f, 8.54f, "CH"),
    "AT" to GeoPoint(48.21f, 16.37f, "AT"),
    "BE" to GeoPoint(50.85f, 4.35f, "BE"),
    "LU" to GeoPoint(49.61f, 6.13f, "LU"),
    "PL" to GeoPoint(52.23f, 21.01f, "PL"),
    "CZ" to GeoPoint(50.08f, 14.44f, "CZ"),
    "SK" to GeoPoint(48.15f, 17.11f, "SK"),
    "HU" to GeoPoint(47.50f, 19.04f, "HU"),
    "RO" to GeoPoint(44.43f, 26.10f, "RO"),
    "BG" to GeoPoint(42.70f, 23.32f, "BG"),
    "MD" to GeoPoint(47.01f, 28.86f, "MD"),
    "UA" to GeoPoint(50.45f, 30.52f, "UA"),
    "BY" to GeoPoint(53.90f, 27.56f, "BY"),
    "EE" to GeoPoint(59.44f, 24.75f, "EE"),
    "LV" to GeoPoint(56.95f, 24.11f, "LV"),
    "LT" to GeoPoint(54.69f, 25.28f, "LT"),
    "RU" to GeoPoint(55.75f, 37.62f, "RU"),
    "TR" to GeoPoint(41.01f, 28.98f, "TR"),
    "GR" to GeoPoint(37.98f, 23.73f, "GR"),
    "CY" to GeoPoint(35.19f, 33.38f, "CY"),
    "RS" to GeoPoint(44.79f, 20.45f, "RS"),
    "GE" to GeoPoint(41.72f, 44.79f, "GE"),
    "AM" to GeoPoint(40.18f, 44.51f, "AM"),
    "AZ" to GeoPoint(40.41f, 49.87f, "AZ"),
    "KZ" to GeoPoint(43.24f, 76.90f, "KZ"),
    "UZ" to GeoPoint(41.30f, 69.24f, "UZ"),
    "AE" to GeoPoint(25.20f, 55.27f, "AE"),
    "IL" to GeoPoint(32.09f, 34.78f, "IL"),
    "IN" to GeoPoint(19.08f, 72.88f, "IN"),
    "SG" to GeoPoint(1.35f, 103.82f, "SG"),
    "HK" to GeoPoint(22.32f, 114.17f, "HK"),
    "TW" to GeoPoint(25.03f, 121.57f, "TW"),
    "JP" to GeoPoint(35.68f, 139.69f, "JP"),
    "KR" to GeoPoint(37.57f, 126.98f, "KR"),
    "CN" to GeoPoint(31.23f, 121.47f, "CN"),
    "VN" to GeoPoint(10.82f, 106.63f, "VN"),
    "TH" to GeoPoint(13.76f, 100.50f, "TH"),
    "ID" to GeoPoint(-6.21f, 106.85f, "ID"),
    "AU" to GeoPoint(-33.87f, 151.21f, "AU"),
    "US" to GeoPoint(39.04f, -77.49f, "US"),
    "CA" to GeoPoint(43.65f, -79.38f, "CA"),
    "MX" to GeoPoint(19.43f, -99.13f, "MX"),
    "BR" to GeoPoint(-23.55f, -46.63f, "BR"),
    "AR" to GeoPoint(-34.60f, -58.38f, "AR"),
    "CL" to GeoPoint(-33.45f, -70.67f, "CL"),
    "ZA" to GeoPoint(-26.20f, 28.05f, "ZA"),
)

private val TIMEZONE_COORDS: Map<String, GeoPoint> = mapOf(
    "Europe/Moscow" to GeoPoint(55.75f, 37.62f, "RU"),
    "Europe/Kaliningrad" to GeoPoint(54.71f, 20.51f, "RU"),
    "Europe/Samara" to GeoPoint(53.20f, 50.15f, "RU"),
    "Europe/Volgograd" to GeoPoint(48.71f, 44.51f, "RU"),
    "Europe/Saratov" to GeoPoint(51.53f, 46.03f, "RU"),
    "Asia/Yekaterinburg" to GeoPoint(56.84f, 60.60f, "RU"),
    "Asia/Omsk" to GeoPoint(54.99f, 73.37f, "RU"),
    "Asia/Novosibirsk" to GeoPoint(55.01f, 82.93f, "RU"),
    "Asia/Krasnoyarsk" to GeoPoint(56.01f, 92.87f, "RU"),
    "Asia/Irkutsk" to GeoPoint(52.29f, 104.28f, "RU"),
    "Asia/Yakutsk" to GeoPoint(62.03f, 129.73f, "RU"),
    "Asia/Vladivostok" to GeoPoint(43.12f, 131.89f, "RU"),
    "Europe/Kiev" to GeoPoint(50.45f, 30.52f, "UA"),
    "Europe/Kyiv" to GeoPoint(50.45f, 30.52f, "UA"),
    "Europe/Minsk" to GeoPoint(53.90f, 27.56f, "BY"),
    "Asia/Almaty" to GeoPoint(43.24f, 76.90f, "KZ"),
    "Asia/Qyzylorda" to GeoPoint(44.85f, 65.50f, "KZ"),
    "Asia/Tashkent" to GeoPoint(41.30f, 69.24f, "UZ"),
    "Asia/Tbilisi" to GeoPoint(41.72f, 44.79f, "GE"),
    "Asia/Yerevan" to GeoPoint(40.18f, 44.51f, "AM"),
    "Asia/Baku" to GeoPoint(40.41f, 49.87f, "AZ"),
    "Europe/Istanbul" to GeoPoint(41.01f, 28.98f, "TR"),
    "Europe/Warsaw" to GeoPoint(52.23f, 21.01f, "PL"),
    "Europe/Berlin" to GeoPoint(52.52f, 13.40f, "DE"),
    "Europe/Amsterdam" to GeoPoint(52.37f, 4.90f, "NL"),
    "Europe/Paris" to GeoPoint(48.86f, 2.35f, "FR"),
    "Europe/London" to GeoPoint(51.51f, -0.13f, "GB"),
    "Europe/Madrid" to GeoPoint(40.42f, -3.70f, "ES"),
    "Europe/Rome" to GeoPoint(41.90f, 12.50f, "IT"),
    "Europe/Helsinki" to GeoPoint(60.17f, 24.94f, "FI"),
    "Europe/Stockholm" to GeoPoint(59.33f, 18.07f, "SE"),
    "Europe/Prague" to GeoPoint(50.08f, 14.44f, "CZ"),
    "Europe/Vienna" to GeoPoint(48.21f, 16.37f, "AT"),
    "Europe/Zurich" to GeoPoint(47.37f, 8.54f, "CH"),
    "Europe/Belgrade" to GeoPoint(44.79f, 20.45f, "RS"),
    "Asia/Dubai" to GeoPoint(25.20f, 55.27f, "AE"),
    "Asia/Singapore" to GeoPoint(1.35f, 103.82f, "SG"),
    "Asia/Tokyo" to GeoPoint(35.68f, 139.69f, "JP"),
    "Asia/Seoul" to GeoPoint(37.57f, 126.98f, "KR"),
    "Asia/Shanghai" to GeoPoint(31.23f, 121.47f, "CN"),
    "Asia/Hong_Kong" to GeoPoint(22.32f, 114.17f, "HK"),
    "Asia/Kolkata" to GeoPoint(19.08f, 72.88f, "IN"),
    "Australia/Sydney" to GeoPoint(-33.87f, 151.21f, "AU"),
    "America/New_York" to GeoPoint(40.71f, -74.01f, "US"),
    "America/Chicago" to GeoPoint(41.88f, -87.63f, "US"),
    "America/Denver" to GeoPoint(39.74f, -104.99f, "US"),
    "America/Los_Angeles" to GeoPoint(34.05f, -118.24f, "US"),
    "America/Toronto" to GeoPoint(43.65f, -79.38f, "CA"),
    "America/Sao_Paulo" to GeoPoint(-23.55f, -46.63f, "BR"),
)

private val NAME_KEYWORDS: List<Pair<String, String>> = listOf(
    "netherlands" to "NL", "amsterdam" to "NL", "нидерланд" to "NL",
    "germany" to "DE", "frankfurt" to "DE", "герман" to "DE",
    "finland" to "FI", "helsinki" to "FI", "финлянд" to "FI",
    "sweden" to "SE", "stockholm" to "SE", "швец" to "SE",
    "france" to "FR", "paris" to "FR", "франц" to "FR",
    "united kingdom" to "GB", "london" to "GB", "британ" to "GB", "англи" to "GB",
    "united states" to "US", "usa" to "US", "new york" to "US", "miami" to "US", "сша" to "US",
    "singapore" to "SG", "сингапур" to "SG",
    "japan" to "JP", "tokyo" to "JP", "япон" to "JP",
    "turkey" to "TR", "istanbul" to "TR", "турц" to "TR",
    "poland" to "PL", "warsaw" to "PL", "польш" to "PL",
    "switzerland" to "CH", "zurich" to "CH", "швейцар" to "CH",
    "austria" to "AT", "vienna" to "AT", "австр" to "AT",
    "czech" to "CZ", "prague" to "CZ", "чехи" to "CZ",
    "italy" to "IT", "milan" to "IT", "итал" to "IT",
    "spain" to "ES", "madrid" to "ES", "испан" to "ES",
    "kazakhstan" to "KZ", "almaty" to "KZ", "казахст" to "KZ",
    "latvia" to "LV", "riga" to "LV", "латв" to "LV",
    "lithuania" to "LT", "vilnius" to "LT", "литв" to "LT",
    "estonia" to "EE", "tallinn" to "EE", "эстон" to "EE",
    "canada" to "CA", "toronto" to "CA", "канад" to "CA",
    "hong kong" to "HK", "гонконг" to "HK",
    "dubai" to "AE", "оаэ" to "AE",
    "brazil" to "BR", "бразил" to "BR",
    "russia" to "RU", "moscow" to "RU", "росси" to "RU",
)

fun getCurrentTelegramDcId(): Int = runCatching {
    val dc = ConnectionsManager.getInstance(UserConfig.selectedAccount).currentDatacenterId
    if (dc in 1..5) dc else 2
}.getOrDefault(2)

fun resolveUserLocation(): GeoPoint {
    val tz = TimeZone.getDefault()
    TIMEZONE_COORDS[tz.id]?.let { return it }
    val localeCountry = Locale.getDefault().country.uppercase(Locale.ROOT)
    COUNTRY_COORDS[localeCountry]?.let { return it }
    val offsetHours = (tz.rawOffset / 3_600_000f).coerceIn(-11f, 12f)
    return GeoPoint(lat = 46f, lon = (offsetHours * 15f).coerceIn(-160f, 165f), code = "YOU")
}

fun resolveProxyLocation(countryCode: String?, nodeName: String?): GeoPoint {
    val direct = countryCode?.trim()?.uppercase(Locale.ROOT)
    if (!direct.isNullOrEmpty()) {
        COUNTRY_COORDS[direct]?.let { return it }
    }
    if (!nodeName.isNullOrBlank()) {
        extractCountryCodeFromFlagEmoji(nodeName)?.let { code ->
            COUNTRY_COORDS[code]?.let { return it }
        }
        val lower = nodeName.lowercase(Locale.ROOT)
        for ((kw, code) in NAME_KEYWORDS) {
            if (lower.contains(kw)) {
                COUNTRY_COORDS[code]?.let { return it }
            }
        }
        val tokens = nodeName.uppercase(Locale.ROOT).split(' ', '-', '_', '(', ')', '[', ']', '|', '·', '/', '.')
        for (tok in tokens) {
            if (tok.length == 2) {
                COUNTRY_COORDS[tok]?.let { return it }
            } else if (tok.length == 3 && tok[2].isDigit()) {
                COUNTRY_COORDS[tok.substring(0, 2)]?.let { return it }
            }
        }
    }
    return GeoPoint(50.11f, 8.68f, "PROXY")
}

fun resolveTelegramDc(dcId: Int): GeoPoint = when (dcId) {
    1 -> GeoPoint(25.76f, -80.19f, "DC1")
    2 -> GeoPoint(52.37f, 4.90f, "DC2")
    3 -> GeoPoint(25.76f, -80.19f, "DC3")
    4 -> GeoPoint(52.37f, 4.90f, "DC4")
    5 -> GeoPoint(1.35f, 103.82f, "DC5")
    else -> GeoPoint(52.37f, 4.90f, "DC2")
}

fun formatRouteSummary(proxyCountryCode: String?, proxyName: String?, dcId: Int): String {
    val user = resolveUserLocation()
    val proxy = resolveProxyLocation(proxyCountryCode, proxyName)
    val dc = resolveTelegramDc(dcId)
    val userLabel = if (user.code == "YOU") "Вы" else user.code
    return "$userLabel → ${proxy.code} → ${dc.code}"
}

private fun quadBezierPoint(
    p0x: Float,
    p0y: Float,
    cx: Float,
    cy: Float,
    p1x: Float,
    p1y: Float,
    t: Float,
): Offset {
    val u = 1f - t
    val x = u * u * p0x + 2f * u * t * cx + t * t * p1x
    val y = u * u * p0y + 2f * u * t * cy + t * t * p1y
    return Offset(x, y)
}

private fun arcControlPoint(p0: Offset, p1: Offset, liftSign: Float, maxHeight: Float): Offset {
    val dx = p1.x - p0.x
    val dy = p1.y - p0.y
    val dist = hypot(dx, dy).coerceAtLeast(1f)
    val mx = (p0.x + p1.x) * 0.5f
    val my = (p0.y + p1.y) * 0.5f
    val lift = (dist * 0.24f).coerceIn(14f, maxHeight * 0.34f)
    // Always bow slightly upward visually unless overridden by liftSign
    val nx = -dy / dist
    val ny = dx / dist
    val upSign = if (ny <= 0f) 1f else -1f
    val s = upSign * liftSign
    val cx = mx + nx * lift * s * 0.35f
    val cy = (my - lift * 0.85f * liftSign).coerceIn(10f, maxHeight - 10f)
    return Offset(cx, cy)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraProxyRouteMapBackdrop(
    activeOn: Boolean,
    runningNow: Boolean,
    isConnecting: Boolean,
    proxyCountryCode: String?,
    proxyName: String?,
    dcId: Int,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val status = MaterialTheme.exteraStatus

    val userGeo = remember { resolveUserLocation() }
    val proxyGeo = remember(proxyCountryCode, proxyName) {
        resolveProxyLocation(proxyCountryCode, proxyName)
    }
    val dcGeo = remember(dcId) { resolveTelegramDc(dcId) }

    val userNx = remember(userGeo) { WorldDotMap.projectX(userGeo.lon) }
    val userNy = remember(userGeo) { WorldDotMap.projectY(userGeo.lat) }
    val proxyNx = remember(proxyGeo) { WorldDotMap.projectX(proxyGeo.lon) }
    val proxyNy = remember(proxyGeo) { WorldDotMap.projectY(proxyGeo.lat) }
    val dcNx = remember(dcGeo) { WorldDotMap.projectX(dcGeo.lon) }
    val dcNy = remember(dcGeo) { WorldDotMap.projectY(dcGeo.lat) }

    // Target camera focus: crisp continent framing when idle; close zoom onto (user, proxy, dc) when active.
    val (targetZoom, targetCx, targetCy) = remember(activeOn, userNx, userNy, proxyNx, proxyNy, dcNx, dcNy) {
        if (!activeOn) {
            Triple(1.12f, 0.50f, 0.43f)
        } else {
            val minX = min(userNx, min(proxyNx, dcNx))
            val maxX = max(userNx, max(proxyNx, dcNx))
            val minY = min(userNy, min(proxyNy, dcNy))
            val maxY = max(userNy, max(proxyNy, dcNy))
            val spanX = (maxX - minX).coerceAtLeast(0.14f)
            val spanY = (maxY - minY).coerceAtLeast(0.14f)
            val zoom = min(0.58f / spanX, 0.56f / spanY).coerceIn(1.30f, 3.00f)
            val halfSpanX = (0.5f / zoom).coerceAtMost(0.49f)
            val halfSpanY = (0.48f / zoom).coerceAtMost(0.47f)
            val cx = ((minX + maxX) * 0.5f).coerceIn(halfSpanX, 1f - halfSpanX)
            val cy = ((minY + maxY) * 0.5f).coerceIn(halfSpanY, 1f - halfSpanY)
            Triple(zoom, cx, cy)
        }
    }

    val zoom by animateFloatAsState(
        targetValue = targetZoom,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "mapZoom",
    )
    val camX by animateFloatAsState(
        targetValue = targetCx,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "mapCamX",
    )
    val camY by animateFloatAsState(
        targetValue = targetCy,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "mapCamY",
    )
    val routeAlpha by animateFloatAsState(
        targetValue = if (activeOn) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "mapRouteAlpha",
    )

    val animateTraffic = activeOn && SharedConfig.animationsEnabled()
    val phase = if (animateTraffic) {
        val infinite = rememberInfiniteTransition(label = "routeTraffic")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isConnecting) 1400 else 2600,
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "routePhase",
        )
        p
    } else {
        0.35f
    }

    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
    )
    val userLabel = remember(userGeo) { if (userGeo.code == "YOU") "ВЫ" else userGeo.code }
    val proxyLabel = remember(proxyGeo) { proxyGeo.code }
    val dcLabel = remember(dcGeo) { "TG ${dcGeo.code}" }

    val userLayout = remember(userLabel, labelStyle) { textMeasurer.measure(userLabel, labelStyle) }
    val proxyLayout = remember(proxyLabel, labelStyle) { textMeasurer.measure(proxyLabel, labelStyle) }
    val dcLayout = remember(dcLabel, labelStyle) { textMeasurer.measure(dcLabel, labelStyle) }

    val leg1Path = remember { Path() }
    val leg2Path = remember { Path() }

    val baseDotColor = scheme.onSurfaceVariant
    val primaryColor = scheme.primary
    val secondaryColor = scheme.secondary
    val surfaceColor = scheme.surface
    val onSurfaceColor = scheme.onSurface
    val dcColor = if (runningNow) status.good else scheme.tertiary

    Canvas(modifier = modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val mapH = max(h * 0.96f, w / WorldDotMap.ASPECT)
        val mapW = mapH * WorldDotMap.ASPECT

        fun mapToScreen(nx: Float, ny: Float): Offset {
            val sx = (nx - camX) * zoom * mapW + w * 0.5f
            val sy = (ny - camY) * zoom * mapH + h * 0.5f
            return Offset(sx, sy)
        }

        val rawUser = mapToScreen(userNx, userNy)
        val pProxy = mapToScreen(proxyNx, proxyNy)
        val rawDc = mapToScreen(dcNx, dcNy)

        // Ensure User and Proxy are visually distinct if in the same region.
        val userProxyDist = hypot(pProxy.x - rawUser.x, pProxy.y - rawUser.y)
        val minUserProxyPx = 34f * density
        val pUser = if (userProxyDist < minUserProxyPx) {
            val nx = (pProxy.x - 36f * density).coerceIn(24f * density, w - 24f * density)
            val ny = (pProxy.y + 12f * density).coerceIn(28f * density, h - 22f * density)
            Offset(nx, ny)
        } else {
            rawUser
        }

        // If proxy and Telegram DC are in the same city/country (e.g. NL -> DC2 Amsterdam),
        // nudge the DC marker so both hops remain visually distinct and clearly readable.
        val proxyDcDist = hypot(rawDc.x - pProxy.x, rawDc.y - pProxy.y)
        val minSepPx = 42f * density
        val pDc = if (proxyDcDist < minSepPx) {
            val ux = pProxy.x - pUser.x
            val uy = pProxy.y - pUser.y
            val uLen = hypot(ux, uy)
            val dirX = if (uLen > 1f) ux / uLen else 1f
            val dirY = if (uLen > 1f) uy / uLen else -0.35f
            val nudge = 44f * density
            val nx = (pProxy.x + dirX * nudge).coerceIn(24f * density, w - 24f * density)
            val ny = (pProxy.y + dirY * nudge * 0.55f - 10f * density).coerceIn(28f * density, h - 22f * density)
            Offset(nx, ny)
        } else {
            rawDc
        }

        // 1. Dot-matrix world continents (zero allocations in loop, smooth edge fade)
        val dots = WorldDotMap.dots
        val baseRadius = (2.15f * density * sqrt(zoom)).coerceIn(1.9f * density, 3.4f * density)
        val glowRangeSq = (56f * density) * (56f * density)
        val idleDotAlpha = if (activeOn) 0.30f else 0.25f
        val fadeX = 16f * density
        val fadeBottom = 22f * density
        val fadeTop = 10f * density

        var i = 0
        while (i < dots.size) {
            val sx = (dots[i] - camX) * zoom * mapW + w * 0.5f
            val sy = (dots[i + 1] - camY) * zoom * mapH + h * 0.5f
            i += 2
            if (sx < 0f || sx > w || sy < 0f || sy > h) continue

            val fx = (min(sx, w - sx) / fadeX).coerceIn(0f, 1f)
            val ft = (sy / fadeTop).coerceIn(0f, 1f)
            val fb = ((h - sy) / fadeBottom).coerceIn(0f, 1f)
            val edgeFade = fx * ft * fb
            if (edgeFade <= 0.02f) continue

            if (routeAlpha > 0.01f) {
                val dProxySq = (sx - pProxy.x) * (sx - pProxy.x) + (sy - pProxy.y) * (sy - pProxy.y)
                val dDcSq = (sx - pDc.x) * (sx - pDc.x) + (sy - pDc.y) * (sy - pDc.y)
                val dUserSq = (sx - pUser.x) * (sx - pUser.x) + (sy - pUser.y) * (sy - pUser.y)
                when {
                    dProxySq < glowRangeSq -> {
                        val boost = (1f - dProxySq / glowRangeSq) * routeAlpha
                        drawCircle(
                            color = primaryColor.copy(alpha = (idleDotAlpha + boost * 0.52f).coerceAtMost(0.95f) * edgeFade),
                            radius = baseRadius * (1f + boost * 0.42f),
                            center = Offset(sx, sy),
                        )
                    }
                    dDcSq < glowRangeSq -> {
                        val boost = (1f - dDcSq / glowRangeSq) * routeAlpha
                        drawCircle(
                            color = dcColor.copy(alpha = (idleDotAlpha + boost * 0.48f).coerceAtMost(0.95f) * edgeFade),
                            radius = baseRadius * (1f + boost * 0.38f),
                            center = Offset(sx, sy),
                        )
                    }
                    dUserSq < glowRangeSq * 0.75f -> {
                        val boost = (1f - dUserSq / (glowRangeSq * 0.75f)) * routeAlpha
                        drawCircle(
                            color = secondaryColor.copy(alpha = (idleDotAlpha + boost * 0.38f).coerceAtMost(0.90f) * edgeFade),
                            radius = baseRadius * (1f + boost * 0.26f),
                            center = Offset(sx, sy),
                        )
                    }
                    else -> {
                        drawCircle(
                            color = baseDotColor.copy(alpha = idleDotAlpha * edgeFade),
                            radius = baseRadius,
                            center = Offset(sx, sy),
                        )
                    }
                }
            } else {
                drawCircle(
                    color = baseDotColor.copy(alpha = idleDotAlpha * edgeFade),
                    radius = baseRadius,
                    center = Offset(sx, sy),
                )
            }
        }

        // 2. Two-hop traffic route: User -> Proxy -> Telegram DC
        if (routeAlpha > 0.01f) {
            val ctrl1 = arcControlPoint(pUser, pProxy, liftSign = 1f, maxHeight = h)
            val ctrl2 = arcControlPoint(pProxy, pDc, liftSign = 1f, maxHeight = h)

            leg1Path.reset()
            leg1Path.moveTo(pUser.x, pUser.y)
            leg1Path.quadraticTo(ctrl1.x, ctrl1.y, pProxy.x, pProxy.y)

            leg2Path.reset()
            leg2Path.moveTo(pProxy.x, pProxy.y)
            leg2Path.quadraticTo(ctrl2.x, ctrl2.y, pDc.x, pDc.y)

            val lineStroke = Stroke(width = 2.4f * density, cap = StrokeCap.Round)
            val glowStroke = Stroke(width = 6.5f * density, cap = StrokeCap.Round)

            // Leg 1 base line (User -> Proxy)
            drawPath(leg1Path, color = primaryColor.copy(alpha = 0.22f * routeAlpha), style = glowStroke)
            drawPath(leg1Path, color = primaryColor.copy(alpha = 0.72f * routeAlpha), style = lineStroke)

            // Leg 2 base line (Proxy -> Telegram DC)
            val leg2Alpha = if (runningNow) 1f else 0.42f
            drawPath(leg2Path, color = dcColor.copy(alpha = 0.20f * routeAlpha * leg2Alpha), style = glowStroke)
            drawPath(leg2Path, color = dcColor.copy(alpha = 0.70f * routeAlpha * leg2Alpha), style = lineStroke)

            // Animated traffic packets
            if (isConnecting) {
                drawComet(
                    p0 = pUser,
                    ctrl = ctrl1,
                    p1 = pProxy,
                    tHead = phase,
                    color = primaryColor,
                    alpha = routeAlpha,
                    density = density,
                )
            } else if (runningNow) {
                // Relay TX comet: first half User -> Proxy, second half Proxy -> Telegram DC
                if (phase < 0.54f) {
                    val t1 = (phase / 0.52f).coerceIn(0f, 1f)
                    drawComet(
                        p0 = pUser,
                        ctrl = ctrl1,
                        p1 = pProxy,
                        tHead = t1,
                        color = primaryColor,
                        alpha = routeAlpha,
                        density = density,
                    )
                }
                if (phase >= 0.46f) {
                    val t2 = ((phase - 0.46f) / 0.54f).coerceIn(0f, 1f)
                    drawComet(
                        p0 = pProxy,
                        ctrl = ctrl2,
                        p1 = pDc,
                        tHead = t2,
                        color = dcColor,
                        alpha = routeAlpha,
                        density = density,
                    )
                }

                // Subtle return RX comet: DC -> Proxy -> User (phase shifted by 0.5)
                val rxPhase = (phase + 0.5f) % 1f
                if (rxPhase < 0.54f) {
                    val tr1 = (rxPhase / 0.52f).coerceIn(0f, 1f)
                    drawComet(
                        p0 = pDc,
                        ctrl = ctrl2,
                        p1 = pProxy,
                        tHead = tr1,
                        color = dcColor,
                        alpha = routeAlpha * 0.60f,
                        density = density,
                    )
                } else {
                    val tr2 = ((rxPhase - 0.48f) / 0.52f).coerceIn(0f, 1f)
                    drawComet(
                        p0 = pProxy,
                        ctrl = ctrl1,
                        p1 = pUser,
                        tHead = tr2,
                        color = primaryColor,
                        alpha = routeAlpha * 0.60f,
                        density = density,
                    )
                }
            }

            // 3. Route Nodes (User, Proxy, Telegram DC)
            // User node
            drawCircle(
                color = secondaryColor.copy(alpha = 0.26f * routeAlpha),
                radius = 10f * density,
                center = pUser,
            )
            drawCircle(
                color = secondaryColor.copy(alpha = 0.95f * routeAlpha),
                radius = 4.5f * density,
                center = pUser,
            )
            drawCircle(
                color = surfaceColor.copy(alpha = 0.95f * routeAlpha),
                radius = 2.0f * density,
                center = pUser,
            )

            // Proxy relay node (with relay pulse ring when TX arrives at proxy)
            val relayPulse = if (runningNow && phase in 0.42f..0.72f) {
                (phase - 0.42f) / 0.30f
            } else if (isConnecting) {
                phase
            } else {
                -1f
            }
            if (relayPulse >= 0f) {
                drawCircle(
                    color = primaryColor.copy(alpha = (1f - relayPulse) * 0.55f * routeAlpha),
                    radius = (6f + relayPulse * 16f) * density,
                    center = pProxy,
                    style = Stroke(width = 1.6f * density),
                )
            }
            drawCircle(
                color = primaryColor.copy(alpha = 0.28f * routeAlpha),
                radius = 12f * density,
                center = pProxy,
            )
            drawCircle(
                color = primaryColor.copy(alpha = 0.98f * routeAlpha),
                radius = 5.4f * density,
                center = pProxy,
            )
            drawCircle(
                color = surfaceColor.copy(alpha = 0.96f * routeAlpha),
                radius = 2.3f * density,
                center = pProxy,
            )

            // Telegram DC node (with arrival pulse ring when TX reaches DC)
            val dcPulse = if (runningNow && phase >= 0.85f) {
                (phase - 0.85f) / 0.30f
            } else if (runningNow && phase <= 0.15f) {
                (phase + 0.15f) / 0.30f
            } else {
                -1f
            }
            if (dcPulse >= 0f) {
                drawCircle(
                    color = dcColor.copy(alpha = (1f - dcPulse) * 0.50f * routeAlpha * leg2Alpha),
                    radius = (5.5f + dcPulse * 14f) * density,
                    center = pDc,
                    style = Stroke(width = 1.5f * density),
                )
            }
            drawCircle(
                color = dcColor.copy(alpha = 0.28f * routeAlpha * leg2Alpha),
                radius = 11f * density,
                center = pDc,
            )
            drawCircle(
                color = dcColor.copy(alpha = 0.98f * routeAlpha * leg2Alpha),
                radius = 4.9f * density,
                center = pDc,
            )
            drawCircle(
                color = surfaceColor.copy(alpha = 0.96f * routeAlpha * leg2Alpha),
                radius = 2.1f * density,
                center = pDc,
            )

            // 4. Node label pills directly on the map
            if (routeAlpha > 0.15f) {
                val userRect = drawNodeLabelPill(
                    anchor = pUser,
                    layout = userLayout,
                    accentColor = secondaryColor,
                    surfaceColor = surfaceColor,
                    textColor = onSurfaceColor,
                    alpha = routeAlpha,
                    density = density,
                    canvasW = w,
                    canvasH = h,
                    avoidRect = null,
                )
                val proxyRect = drawNodeLabelPill(
                    anchor = pProxy,
                    layout = proxyLayout,
                    accentColor = primaryColor,
                    surfaceColor = surfaceColor,
                    textColor = onSurfaceColor,
                    alpha = routeAlpha,
                    density = density,
                    canvasW = w,
                    canvasH = h,
                    avoidRect = userRect,
                )
                drawNodeLabelPill(
                    anchor = pDc,
                    layout = dcLayout,
                    accentColor = dcColor,
                    surfaceColor = surfaceColor,
                    textColor = onSurfaceColor,
                    alpha = routeAlpha * leg2Alpha,
                    density = density,
                    canvasW = w,
                    canvasH = h,
                    avoidRect = proxyRect,
                )
            }
        }
    }
}

private fun DrawScope.drawNodeLabelPill(
    anchor: Offset,
    layout: TextLayoutResult,
    accentColor: Color,
    surfaceColor: Color,
    textColor: Color,
    alpha: Float,
    density: Float,
    canvasW: Float,
    canvasH: Float,
    avoidRect: Rect?,
): Rect {
    val padH = 5.5f * density
    val padV = 2.2f * density
    val pillW = layout.size.width + padH * 2f
    val pillH = layout.size.height + padV * 2f
    val marginX = 6f * density
    val minY = 28f * density
    val maxY = (canvasH - pillH - 6f * density).coerceAtLeast(minY)
    val gap = 11f * density

    val x = (anchor.x - pillW * 0.5f).coerceIn(marginX, (canvasW - pillW - marginX).coerceAtLeast(marginX))
    val belowY = anchor.y + gap
    val aboveY = anchor.y - gap - pillH

    var y = if (belowY <= maxY) belowY else aboveY.coerceIn(minY, maxY)
    var rect = Rect(x, y, x + pillW, y + pillH)

    if (avoidRect != null && rect.overlaps(avoidRect)) {
        val altY = if (y == belowY) aboveY.coerceIn(minY, maxY) else belowY.coerceIn(minY, maxY)
        val altRect = Rect(x, altY, x + pillW, altY + pillH)
        if (!altRect.overlaps(avoidRect)) {
            y = altY
            rect = altRect
        }
    }

    val radius = CornerRadius(pillH * 0.5f, pillH * 0.5f)
    drawRoundRect(
        color = surfaceColor.copy(alpha = 0.84f * alpha),
        topLeft = Offset(x, y),
        size = Size(pillW, pillH),
        cornerRadius = radius,
    )
    drawRoundRect(
        color = accentColor.copy(alpha = 0.55f * alpha),
        topLeft = Offset(x, y),
        size = Size(pillW, pillH),
        cornerRadius = radius,
        style = Stroke(width = 1f * density),
    )
    drawText(
        textLayoutResult = layout,
        color = textColor.copy(alpha = alpha),
        topLeft = Offset(x + padH, y + padV),
    )
    return rect
}

private fun DrawScope.drawComet(
    p0: Offset,
    ctrl: Offset,
    p1: Offset,
    tHead: Float,
    color: Color,
    alpha: Float,
    density: Float,
) {
    val steps = 8
    val tailSpan = 0.20f
    for (s in steps downTo 1) {
        val frac = s.toFloat() / steps.toFloat()
        val t = (tHead - frac * tailSpan).coerceIn(0f, 1f)
        val pt = quadBezierPoint(p0.x, p0.y, ctrl.x, ctrl.y, p1.x, p1.y, t)
        val a = (1f - frac) * 0.60f * alpha
        drawCircle(
            color = color.copy(alpha = a),
            radius = (1.7f + (1f - frac) * 1.9f) * density,
            center = pt,
        )
    }
    val head = quadBezierPoint(p0.x, p0.y, ctrl.x, ctrl.y, p1.x, p1.y, tHead)
    drawCircle(
        color = color.copy(alpha = 0.38f * alpha),
        radius = 8.2f * density,
        center = head,
    )
    drawCircle(
        color = color.copy(alpha = 0.98f * alpha),
        radius = 3.4f * density,
        center = head,
    )
}
