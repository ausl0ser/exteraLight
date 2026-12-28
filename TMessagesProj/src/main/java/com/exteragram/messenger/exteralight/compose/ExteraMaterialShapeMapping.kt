/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath as graphicsToPath
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import com.exteragram.messenger.exteralight.Md3MorphMath
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

fun RoundedPolygon.getBoundsRect(): Rect =
    calculateBounds().let { Rect(it[0], it[1], it[2], it[3]) }

@Immutable
data class RoundedPolygonShape(
    private val polygon: RoundedPolygon,
    private val rotationDegrees: Float = 0f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = polygon.graphicsToPath().asComposePath()
        val bounds = polygon.getBoundsRect()
        val maxDimension = max(bounds.width, bounds.height).coerceAtLeast(0.001f)
        val dim = minOf(size.width, size.height)
        val matrix = Matrix()
        matrix.translate(size.width / 2f, size.height / 2f)
        if (rotationDegrees != 0f) {
            matrix.rotateZ(rotationDegrees)
        }
        matrix.scale(dim / maxDimension, dim / maxDimension)
        matrix.translate(-bounds.center.x, -bounds.center.y)
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

@Immutable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
data class MorphPolygonShape(
    private val morph: Morph,
    private val progress: Float,
    private val rotationDegrees: Float = 0f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(
            progress = progress.coerceIn(0f, 1f),
            path = Path(),
        )
        val dim = minOf(size.width, size.height)
        val matrix = Matrix()
        matrix.translate(size.width / 2f, size.height / 2f)
        if (rotationDegrees != 0f) {
            matrix.rotateZ(rotationDegrees)
        }
        matrix.scale(dim, dim)
        matrix.translate(-0.5f, -0.5f)
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object ExteraMaterialShapes {

    fun fromMathShape(shapeId: Int): RoundedPolygon = when (Md3MorphMath.clampShape(shapeId)) {
        Md3MorphMath.SHAPE_CIRCLE -> MaterialShapes.Circle
        Md3MorphMath.SHAPE_SQUIRCLE -> MaterialShapes.Square
        Md3MorphMath.SHAPE_COOKIE_10 -> MaterialShapes.Cookie9Sided
        Md3MorphMath.SHAPE_BURST_8 -> MaterialShapes.SoftBurst
        Md3MorphMath.SHAPE_CLOVER_4 -> MaterialShapes.Clover4Leaf
        Md3MorphMath.SHAPE_FLOWER_6 -> MaterialShapes.Flower
        Md3MorphMath.SHAPE_COOKIE_4 -> MaterialShapes.Cookie4Sided
        Md3MorphMath.SHAPE_COOKIE_6 -> MaterialShapes.Cookie6Sided
        Md3MorphMath.SHAPE_COOKIE_7 -> MaterialShapes.Cookie7Sided
        Md3MorphMath.SHAPE_COOKIE_12 -> MaterialShapes.Cookie12Sided
        Md3MorphMath.SHAPE_CLOVER_8 -> MaterialShapes.Clover8Leaf
        Md3MorphMath.SHAPE_SUNNY -> MaterialShapes.Sunny
        Md3MorphMath.SHAPE_VERY_SUNNY -> MaterialShapes.VerySunny
        Md3MorphMath.SHAPE_PUFFY_DIAMOND -> MaterialShapes.PuffyDiamond
        Md3MorphMath.SHAPE_PIXEL_CIRCLE -> MaterialShapes.PixelCircle
        Md3MorphMath.SHAPE_DIAMOND -> MaterialShapes.Diamond
        Md3MorphMath.SHAPE_GEM -> MaterialShapes.Gem
        Md3MorphMath.SHAPE_PENTAGON -> MaterialShapes.Pentagon
        Md3MorphMath.SHAPE_SLANTED_SQUARE -> MaterialShapes.Slanted
        Md3MorphMath.SHAPE_ARCH -> MaterialShapes.Arch
        Md3MorphMath.SHAPE_GHOSTISH -> MaterialShapes.Ghostish
        Md3MorphMath.SHAPE_HEART -> MaterialShapes.Heart
        else -> MaterialShapes.Circle
    }

    fun fromAvatarMode(mode: Int): RoundedPolygon = fromMathShape(Md3MorphMath.avatarModeToShape(mode))

    fun fromFabMode(mode: Int): RoundedPolygon = fromMathShape(ExteraLightStyleConfig.fabModeToMathShape(mode))
}

/**
 * Извлекает двухбуквенный ISO-код страны из первого эмодзи-флага (Regional Indicator pair) в строке.
 */
fun extractCountryCodeFromFlagEmoji(text: String): String? {
    var i = 0
    val len = text.length
    while (i < len) {
        val cp1 = text.codePointAt(i)
        val step1 = Character.charCount(cp1)
        if (cp1 in 0x1F1E6..0x1F1FF && i + step1 < len) {
            val cp2 = text.codePointAt(i + step1)
            if (cp2 in 0x1F1E6..0x1F1FF) {
                val c1 = ('A'.code + (cp1 - 0x1F1E6)).toChar()
                val c2 = ('A'.code + (cp2 - 0x1F1E6)).toChar()
                return "$c1$c2"
            }
        }
        i += step1
    }
    return null
}

/**
 * Удаляет все эмодзи-флаги (Regional Indicator / Tag sequence) из названия узла,
 * чтобы рядом с векторным [VectorFlagIcon] не отображались дублирующиеся флаги.
 */
fun stripFlagEmojis(name: String): String {
    val sb = StringBuilder(name.length)
    var i = 0
    val len = name.length
    var lastWasSpace = false
    while (i < len) {
        val cp = name.codePointAt(i)
        val step = Character.charCount(cp)
        val isRegional = cp in 0x1F1E6..0x1F1FF
        val isSubdivisionFlag = cp == 0x1F3F4 || cp in 0xE0020..0xE007F
        val isVariationAfterFlag = cp == 0xFE0F
        if (isRegional || isSubdivisionFlag) {
            i += step
            while (i < len && name[i] == '\uFE0F') i++
            if (sb.isNotEmpty() && !lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
            continue
        }
        if (isVariationAfterFlag) {
            i += step
            continue
        }
        val isSpace = Character.isWhitespace(cp)
        if (isSpace) {
            if (sb.isNotEmpty() && !lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
        } else {
            sb.appendCodePoint(cp)
            lastWasSpace = false
        }
        i += step
    }
    val cleaned = sb.toString().trim()
    return if (cleaned.isNotEmpty()) cleaned else name.trim()
}

/**
 * Обратная совместимость: делегирует в [stripFlagEmojis].
 */
fun stripLeadingFlagEmoji(name: String): String = stripFlagEmojis(name)

private val KNOWN_VECTOR_FLAGS = setOf(
    "NL", "DE", "RU", "UA", "PL", "AT", "HU", "BG", "EE", "LT", "LU", "AM",
    "ID", "MC", "LV", "ES", "FR", "IT", "BE", "IE", "RO", "MD", "CA",
    "FI", "SE", "DK", "NO", "IS", "CH", "GB", "UK", "US", "JP", "KR",
    "TR", "CZ", "AE", "BR", "KZ", "SG", "HK",
)

/**
 * Чистый Compose [Canvas] векторный флаг страны (без эмодзи и битмапов).
 */
@Composable
fun VectorFlagIcon(
    countryCode: String,
    modifier: Modifier = Modifier,
) {
    val norm = remember(countryCode) { countryCode.trim().uppercase(Locale.ROOT) }
    val isKnown = norm in KNOWN_VECTOR_FLAGS
    val fallbackCode = remember(norm) { if (norm.length > 2) norm.substring(0, 2) else norm }
    val outlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val fallbackBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val fallbackText = MaterialTheme.colorScheme.primary
    val textMeasurer = if (isKnown) null else rememberTextMeasurer()
    val scratchPath = remember { Path() }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .border(0.8.dp, outlineColor, RoundedCornerShape(4.dp)),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || norm.isEmpty()) return@Canvas
        drawCountryFlag(
            code = norm,
            fallbackCode = fallbackCode,
            w = w,
            h = h,
            fallbackBg = fallbackBg,
            fallbackText = fallbackText,
            textMeasurer = textMeasurer,
            scratchPath = scratchPath,
        )
    }
}

private fun DrawScope.hStripes2(w: Float, h: Float, c0: Color, c1: Color) {
    val step = h * 0.5f
    drawRect(c0, Offset.Zero, Size(w, step + 0.5f))
    drawRect(c1, Offset(0f, step), Size(w, h - step + 0.5f))
}

private fun DrawScope.hStripes3(w: Float, h: Float, c0: Color, c1: Color, c2: Color) {
    val step = h / 3f
    drawRect(c0, Offset.Zero, Size(w, step + 0.5f))
    drawRect(c1, Offset(0f, step), Size(w, step + 0.5f))
    drawRect(c2, Offset(0f, step * 2f), Size(w, h - step * 2f + 0.5f))
}

private fun DrawScope.vStripes3(w: Float, h: Float, c0: Color, c1: Color, c2: Color) {
    val step = w / 3f
    drawRect(c0, Offset.Zero, Size(step + 0.5f, h))
    drawRect(c1, Offset(step, 0f), Size(step + 0.5f, h))
    drawRect(c2, Offset(step * 2f, 0f), Size(w - step * 2f + 0.5f, h))
}

private fun DrawScope.nordicCross(w: Float, h: Float, bg: Color, cross: Color, inner: Color? = null) {
    drawRect(bg, Offset.Zero, Size(w, h))
    val cx = w * 0.36f
    val cy = h * 0.5f
    val bar = h * 0.22f
    drawRect(cross, Offset(cx - bar / 2f, 0f), Size(bar, h))
    drawRect(cross, Offset(0f, cy - bar / 2f), Size(w, bar))
    if (inner != null) {
        val ibar = bar * 0.5f
        drawRect(inner, Offset(cx - ibar / 2f, 0f), Size(ibar, h))
        drawRect(inner, Offset(0f, cy - ibar / 2f), Size(w, ibar))
    }
}

private fun DrawScope.drawCountryFlag(
    code: String,
    fallbackCode: String,
    w: Float,
    h: Float,
    fallbackBg: Color,
    fallbackText: Color,
    textMeasurer: androidx.compose.ui.text.TextMeasurer?,
    scratchPath: Path,
) {
    when (code) {
        "NL" -> hStripes3(w, h, Color(0xFFAE1C28), Color.White, Color(0xFF21468B))
        "DE" -> hStripes3(w, h, Color(0xFF151515), Color(0xFFDD0000), Color(0xFFFFCE00))
        "RU" -> hStripes3(w, h, Color.White, Color(0xFF0039A6), Color(0xFFD52B1E))
        "UA" -> hStripes2(w, h, Color(0xFF0057B7), Color(0xFFFFDD00))
        "PL" -> hStripes2(w, h, Color.White, Color(0xFFDC143C))
        "AT" -> hStripes3(w, h, Color(0xFFED2939), Color.White, Color(0xFFED2939))
        "HU" -> hStripes3(w, h, Color(0xFFCE2939), Color.White, Color(0xFF477050))
        "BG" -> hStripes3(w, h, Color.White, Color(0xFF00966E), Color(0xFFD62612))
        "EE" -> hStripes3(w, h, Color(0xFF0072CE), Color(0xFF111111), Color.White)
        "LT" -> hStripes3(w, h, Color(0xFFFDB913), Color(0xFF006A44), Color(0xFFC1272D))
        "LU" -> hStripes3(w, h, Color(0xFFEF3340), Color.White, Color(0xFF00A3E0))
        "AM" -> hStripes3(w, h, Color(0xFFD90012), Color(0xFF0033A0), Color(0xFFF2A800))
        "ID", "MC" -> hStripes2(w, h, Color(0xFFCE1126), Color.White)
        "LV" -> {
            drawRect(Color(0xFF9E3039), Offset.Zero, Size(w, h))
            drawRect(Color.White, Offset(0f, h * 0.4f), Size(w, h * 0.2f))
        }
        "ES" -> {
            drawRect(Color(0xFFAA151B), Offset.Zero, Size(w, h))
            drawRect(Color(0xFFF1BF00), Offset(0f, h * 0.25f), Size(w, h * 0.5f))
        }
        "FR" -> vStripes3(w, h, Color(0xFF002395), Color.White, Color(0xFFED2939))
        "IT" -> vStripes3(w, h, Color(0xFF009246), Color.White, Color(0xFFCE2B37))
        "BE" -> vStripes3(w, h, Color(0xFF151515), Color(0xFFFAE042), Color(0xFFED2939))
        "IE" -> vStripes3(w, h, Color(0xFF169B62), Color.White, Color(0xFFFF883E))
        "RO", "MD" -> vStripes3(w, h, Color(0xFF002B7F), Color(0xFFFCD116), Color(0xFFCE1126))
        "CA" -> {
            drawRect(Color(0xFFFF0000), Offset.Zero, Size(w, h))
            drawRect(Color.White, Offset(w * 0.25f, 0f), Size(w * 0.5f, h))
            drawCircle(Color(0xFFFF0000), radius = min(w, h) * 0.18f, center = Offset(w / 2f, h / 2f))
        }
        "FI" -> nordicCross(w, h, Color.White, Color(0xFF003580))
        "SE" -> nordicCross(w, h, Color(0xFF006AA7), Color(0xFFFECC00))
        "DK" -> nordicCross(w, h, Color(0xFFC60C30), Color.White)
        "NO" -> nordicCross(w, h, Color(0xFFBA0C2F), Color.White, Color(0xFF00205B))
        "IS" -> nordicCross(w, h, Color(0xFF02529C), Color.White, Color(0xFFDC1E35))
        "CH" -> {
            drawRect(Color(0xFFD52B1E), Offset.Zero, Size(w, h))
            val arm = min(w, h) * 0.56f
            val thick = arm * 0.34f
            drawRect(Color.White, Offset(w / 2f - thick / 2f, h / 2f - arm / 2f), Size(thick, arm))
            drawRect(Color.White, Offset(w / 2f - arm / 2f, h / 2f - thick / 2f), Size(arm, thick))
        }
        "GB", "UK" -> {
            drawRect(Color(0xFF012169), Offset.Zero, Size(w, h))
            drawLine(Color.White, Offset.Zero, Offset(w, h), strokeWidth = h * 0.18f)
            drawLine(Color.White, Offset(0f, h), Offset(w, 0f), strokeWidth = h * 0.18f)
            drawLine(Color(0xFFC8102E), Offset.Zero, Offset(w, h), strokeWidth = h * 0.08f)
            drawLine(Color(0xFFC8102E), Offset(0f, h), Offset(w, 0f), strokeWidth = h * 0.08f)
            drawRect(Color.White, Offset(w * 0.40f, 0f), Size(w * 0.20f, h))
            drawRect(Color.White, Offset(0f, h * 0.36f), Size(w, h * 0.28f))
            drawRect(Color(0xFFC8102E), Offset(w * 0.44f, 0f), Size(w * 0.12f, h))
            drawRect(Color(0xFFC8102E), Offset(0f, h * 0.42f), Size(w, h * 0.16f))
        }
        "US" -> {
            val stripes = 7
            val sh = h / stripes
            for (i in 0 until stripes) {
                drawRect(
                    if (i % 2 == 0) Color(0xFFB22234) else Color.White,
                    Offset(0f, i * sh),
                    Size(w, sh + 0.5f),
                )
            }
            drawRect(Color(0xFF3C3B6E), Offset.Zero, Size(w * 0.45f, h * 0.57f))
        }
        "JP" -> {
            drawRect(Color.White, Offset.Zero, Size(w, h))
            drawCircle(Color(0xFFBC002D), radius = min(w, h) * 0.30f, center = Offset(w / 2f, h / 2f))
        }
        "KR" -> {
            drawRect(Color.White, Offset.Zero, Size(w, h))
            val r = min(w, h) * 0.27f
            drawArc(Color(0xFFCD2E3A), 180f, 180f, useCenter = true, topLeft = Offset(w / 2f - r, h / 2f - r), size = Size(r * 2f, r * 2f))
            drawArc(Color(0xFF0047A0), 0f, 180f, useCenter = true, topLeft = Offset(w / 2f - r, h / 2f - r), size = Size(r * 2f, r * 2f))
        }
        "TR" -> {
            drawRect(Color(0xFFE30A17), Offset.Zero, Size(w, h))
            drawCircle(Color.White, radius = h * 0.27f, center = Offset(w * 0.40f, h / 2f))
            drawCircle(Color(0xFFE30A17), radius = h * 0.21f, center = Offset(w * 0.45f, h / 2f))
            drawCircle(Color.White, radius = h * 0.09f, center = Offset(w * 0.60f, h / 2f))
        }
        "CZ" -> {
            hStripes2(w, h, Color.White, Color(0xFFD7141A))
            scratchPath.reset()
            scratchPath.moveTo(0f, 0f)
            scratchPath.lineTo(w * 0.48f, h / 2f)
            scratchPath.lineTo(0f, h)
            scratchPath.close()
            drawPath(scratchPath, Color(0xFF11457E))
        }
        "AE" -> {
            hStripes3(w, h, Color(0xFF00732F), Color.White, Color(0xFF111111))
            drawRect(Color(0xFFFF0000), Offset.Zero, Size(w * 0.26f, h))
        }
        "BR" -> {
            drawRect(Color(0xFF009C3B), Offset.Zero, Size(w, h))
            scratchPath.reset()
            scratchPath.moveTo(w / 2f, h * 0.14f)
            scratchPath.lineTo(w * 0.86f, h / 2f)
            scratchPath.lineTo(w / 2f, h * 0.86f)
            scratchPath.lineTo(w * 0.14f, h / 2f)
            scratchPath.close()
            drawPath(scratchPath, Color(0xFFFFDF00))
            drawCircle(Color(0xFF002776), radius = min(w, h) * 0.19f, center = Offset(w / 2f, h / 2f))
        }
        "KZ" -> {
            drawRect(Color(0xFF00AFCA), Offset.Zero, Size(w, h))
            drawCircle(Color(0xFFFEC50C), radius = min(w, h) * 0.24f, center = Offset(w / 2f, h / 2f))
        }
        "SG" -> {
            hStripes2(w, h, Color(0xFFEF3340), Color.White)
            drawCircle(Color.White, radius = h * 0.15f, center = Offset(w * 0.22f, h * 0.25f))
            drawCircle(Color(0xFFEF3340), radius = h * 0.13f, center = Offset(w * 0.26f, h * 0.25f))
        }
        "HK" -> {
            drawRect(Color(0xFFDE2910), Offset.Zero, Size(w, h))
            drawCircle(Color.White, radius = min(w, h) * 0.22f, center = Offset(w / 2f, h / 2f))
        }
        else -> {
            drawRect(fallbackBg, Offset.Zero, Size(w, h))
            if (textMeasurer != null) {
                val res = textMeasurer.measure(
                    text = fallbackCode,
                    style = TextStyle(
                        color = fallbackText,
                        fontSize = (h * 0.50f / density).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                drawText(
                    textLayoutResult = res,
                    topLeft = Offset((w - res.size.width) / 2f, (h - res.size.height) / 2f),
                )
            }
        }
    }
}
