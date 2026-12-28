/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.inline

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Безопасный рекурсивный парсер арифметических выражений и конвертации единиц.
 * Не использует ScriptEngine, eval или рефлексию.
 */
object ExteraMathEvaluator {

    private const val MAX_INPUT_LEN = 256
    private const val MAX_DEPTH = 32
    private const val MAX_EXPONENT_ABS = 10_000.0

    data class EvalResult(
        val expression: String,
        val resultText: String,
        val formattedLine: String,
    )

    enum class UnitCategory(val title: String) {
        LENGTH("Длина"),
        MASS("Масса"),
        TEMPERATURE("Температура"),
        VOLUME("Объём"),
        DATA("Данные"),
        TIME("Время"),
        SPEED("Скорость"),
    }

    data class UnitDef(
        val id: String,
        val label: String,
        val category: UnitCategory,
        val factorToBase: Double,
        val aliases: Set<String>,
    )

    val UNITS: List<UnitDef> = listOf(
        // Длина (база: метр)
        UnitDef("mm", "мм", UnitCategory.LENGTH, 0.001, setOf("mm", "мм")),
        UnitDef("cm", "см", UnitCategory.LENGTH, 0.01, setOf("cm", "см")),
        UnitDef("m", "м", UnitCategory.LENGTH, 1.0, setOf("m", "м")),
        UnitDef("km", "км", UnitCategory.LENGTH, 1000.0, setOf("km", "км")),
        UnitDef("in", "in", UnitCategory.LENGTH, 0.0254, setOf("in", "inch", "inches", "дюйм", "дюйма", "дюймов")),
        UnitDef("ft", "ft", UnitCategory.LENGTH, 0.3048, setOf("ft", "foot", "feet", "фут", "фута", "футов")),
        UnitDef("yd", "yd", UnitCategory.LENGTH, 0.9144, setOf("yd", "yard", "yards", "ярд", "ярда", "ярдов")),
        UnitDef("mi", "mi", UnitCategory.LENGTH, 1609.344, setOf("mi", "mile", "miles", "миль", "миля", "мили")),

        // Масса (база: грамм)
        UnitDef("mg", "мг", UnitCategory.MASS, 0.001, setOf("mg", "мг")),
        UnitDef("g", "г", UnitCategory.MASS, 1.0, setOf("g", "г", "гр")),
        UnitDef("kg", "кг", UnitCategory.MASS, 1000.0, setOf("kg", "кг")),
        UnitDef("t", "т", UnitCategory.MASS, 1_000_000.0, setOf("t", "ton", "tons", "т", "тонн", "тонна", "тонны")),
        UnitDef("oz", "oz", UnitCategory.MASS, 28.349523125, setOf("oz", "унц", "унция", "унции", "унций")),
        UnitDef("lb", "lb", UnitCategory.MASS, 453.59237, setOf("lb", "lbs", "pound", "pounds", "фунт", "фунта", "фунтов")),

        // Температура (особая формула; factor не используется)
        UnitDef("c", "°C", UnitCategory.TEMPERATURE, 1.0, setOf("c", "°c", "с", "°с", "celsius")),
        UnitDef("f", "°F", UnitCategory.TEMPERATURE, 1.0, setOf("f", "°f", "fahrenheit")),
        UnitDef("k", "K", UnitCategory.TEMPERATURE, 1.0, setOf("k", "°k", "kelvin")),

        // Объём (база: литр)
        UnitDef("ml", "мл", UnitCategory.VOLUME, 0.001, setOf("ml", "мл")),
        UnitDef("l", "л", UnitCategory.VOLUME, 1.0, setOf("l", "л")),
        UnitDef("cup", "cup", UnitCategory.VOLUME, 0.2365882365, setOf("cup", "cups")),
        UnitDef("pt", "pt", UnitCategory.VOLUME, 0.473176473, setOf("pt", "pint", "pints")),
        UnitDef("gal", "gal", UnitCategory.VOLUME, 3.785411784, setOf("gal", "gallon", "gallons", "гал")),

        // Данные (база: байт, двоичная система 1024)
        UnitDef("b", "Б", UnitCategory.DATA, 1.0, setOf("b", "byte", "bytes", "б", "байт")),
        UnitDef("kb", "КБ", UnitCategory.DATA, 1024.0, setOf("kb", "кб")),
        UnitDef("mb", "МБ", UnitCategory.DATA, 1024.0 * 1024.0, setOf("mb", "мб")),
        UnitDef("gb", "ГБ", UnitCategory.DATA, 1024.0 * 1024.0 * 1024.0, setOf("gb", "гб")),
        UnitDef("tb", "ТБ", UnitCategory.DATA, 1024.0 * 1024.0 * 1024.0 * 1024.0, setOf("tb", "тб")),

        // Время (база: секунда)
        UnitDef("ms", "мс", UnitCategory.TIME, 0.001, setOf("ms", "мс")),
        UnitDef("s", "с", UnitCategory.TIME, 1.0, setOf("s", "sec", "secs", "с", "сек")),
        UnitDef("min", "мин", UnitCategory.TIME, 60.0, setOf("min", "mins", "мин")),
        UnitDef("h", "ч", UnitCategory.TIME, 3600.0, setOf("h", "hr", "hrs", "ч", "час", "часа", "часов")),
        UnitDef("d", "д", UnitCategory.TIME, 86400.0, setOf("d", "day", "days", "д", "дней", "день", "дня")),
        UnitDef("wk", "нед", UnitCategory.TIME, 604800.0, setOf("wk", "week", "weeks", "нед")),

        // Скорость (база: м/с)
        UnitDef("m/s", "м/с", UnitCategory.SPEED, 1.0, setOf("m/s", "м/с")),
        UnitDef("km/h", "км/ч", UnitCategory.SPEED, 1.0 / 3.6, setOf("km/h", "kmh", "км/ч")),
        UnitDef("mph", "mph", UnitCategory.SPEED, 0.44704, setOf("mph", "миль/ч")),
        UnitDef("kn", "уз", UnitCategory.SPEED, 0.5144444444444445, setOf("kn", "kt", "kts", "knot", "knots", "уз")),
    )

    private val unitAliasMap: Map<String, List<UnitDef>> = buildMap {
        val grouped = HashMap<String, MutableList<UnitDef>>()
        for (def in UNITS) {
            for (alias in def.aliases) {
                val key = alias.lowercase(Locale.ROOT)
                grouped.getOrPut(key) { mutableListOf() }.add(def)
            }
        }
        putAll(grouped)
    }

    private val CONVERSION_REGEX = Regex(
        """^(.+?)\s+([a-zа-яё°/]+)\s+(?:to|in|в|->|→)\s+([a-zа-яё°/]+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val COMPACT_CONVERSION_REGEX = Regex(
        """^([+-]?\d+(?:[.,]\d+)?)\s*([a-zа-яё°/]+)\s+(?:to|in|в|->|→)\s+([a-zа-яё°/]+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val PLAIN_NUMBER_REGEX = Regex(
        """^[+-]?(?:\d+(?:\.\d+)?|\.\d+|0x[0-9a-f]+|0b[01]+)$""",
        RegexOption.IGNORE_CASE,
    )

    @JvmStatic
    fun findUnits(raw: String): List<UnitDef> {
        val key = raw.trim().lowercase(Locale.ROOT)
        if (key.isEmpty()) return emptyList()
        return unitAliasMap[key].orEmpty()
    }

    @JvmStatic
    fun findUnit(raw: String): UnitDef? = findUnits(raw).firstOrNull()

    @JvmStatic
    fun resolveUnitPair(fromRaw: String, toRaw: String): Pair<UnitDef, UnitDef>? {
        val fromCandidates = findUnits(fromRaw)
        val toCandidates = findUnits(toRaw)
        if (fromCandidates.isEmpty() || toCandidates.isEmpty()) return null
        for (from in fromCandidates) {
            for (to in toCandidates) {
                if (from.category == to.category) {
                    return from to to
                }
            }
        }
        return null
    }

    @JvmStatic
    fun convertUnits(value: Double, fromAlias: String, toAlias: String): Double? {
        val (from, to) = resolveUnitPair(fromAlias, toAlias) ?: return null
        return convertUnit(value, from, to)
    }

    @JvmStatic
    fun convertUnit(value: Double, from: UnitDef, to: UnitDef): Double? {
        if (!value.isFinite() || from.category != to.category) return null
        if (from.id == to.id) return value
        val converted = if (from.category == UnitCategory.TEMPERATURE) {
            val celsius = when (from.id) {
                "c" -> value
                "f" -> (value - 32.0) * 5.0 / 9.0
                "k" -> value - 273.15
                else -> return null
            }
            if (celsius < -273.15 - 1e-9) return null
            when (to.id) {
                "c" -> celsius
                "f" -> celsius * 9.0 / 5.0 + 32.0
                "k" -> celsius + 273.15
                else -> return null
            }
        } else {
            val base = value * from.factorToBase
            base / to.factorToBase
        }
        return if (converted.isFinite()) converted else null
    }

    @JvmStatic
    fun formatResult(value: Double): String? {
        if (value.isNaN() || value.isInfinite()) return null
        if (abs(value) < 1e-12) return "0"
        val rounded = try {
            BigDecimal.valueOf(value).round(MathContext(12, RoundingMode.HALF_UP))
        } catch (_: Throwable) {
            return null
        }
        val stripped = rounded.stripTrailingZeros()
        val absVal = abs(value)
        return if (absVal >= 1e15 || absVal < 1e-9) {
            stripped.toString()
        } else {
            val plain = stripped.toPlainString()
            if (plain == "-0") "0" else plain
        }
    }

    @JvmStatic
    fun evaluate(raw: String): EvalResult? {
        if (raw.isEmpty() || raw.length > MAX_INPUT_LEN + 1) return null
        if (raw.indexOf('\n') >= 0 || raw.indexOf('\r') >= 0) return null
        var expr = raw.trim()
        if (expr.startsWith("=")) {
            expr = expr.substring(1).trim()
        }
        if (expr.isEmpty() || expr.length > MAX_INPUT_LEN) return null

        val normalizedExpr = expr
            .replace('×', '*')
            .replace('·', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace("π", "pi")
            .replace(',', '.')

        // 1. Попытка разобрать конвертацию единиц вида "10 km to mi" / "100 f to c"
        val convEval = tryEvaluateConversion(normalizedExpr, expr)
        if (convEval != null) return convEval

        // Не показываем тривиальное эхо для голого числа без операторов/функций
        if (PLAIN_NUMBER_REGEX.matches(normalizedExpr)) return null

        // 2. Арифметическое выражение
        val parser = Parser(normalizedExpr)
        val value = parser.parse() ?: return null
        val formatted = formatResult(value) ?: return null
        return EvalResult(
            expression = expr,
            resultText = formatted,
            formattedLine = "= $formatted",
        )
    }

    private fun tryEvaluateConversion(normalized: String, original: String): EvalResult? {
        val match = COMPACT_CONVERSION_REGEX.matchEntire(normalized)
            ?: CONVERSION_REGEX.matchEntire(normalized)
            ?: return null
        val lhsExpr = match.groupValues[1].trim()
        val fromRaw = match.groupValues[2].trim()
        val toRaw = match.groupValues[3].trim()

        val (fromUnit, toUnit) = resolveUnitPair(fromRaw, toRaw) ?: return null

        val lhsVal = lhsExpr.toDoubleOrNull() ?: Parser(lhsExpr).parse() ?: return null
        val converted = convertUnit(lhsVal, fromUnit, toUnit) ?: return null
        val numText = formatResult(converted) ?: return null
        val resultText = "$numText ${toUnit.label}"
        return EvalResult(
            expression = original,
            resultText = resultText,
            formattedLine = "= $resultText",
        )
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parse(): Double? {
            return try {
                val res = parseExpr(0) ?: return null
                skipWs()
                if (pos != src.length) return null
                if (!res.isFinite()) return null
                res
            } catch (_: Throwable) {
                null
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        private fun parseExpr(depth: Int): Double? {
            if (depth > MAX_DEPTH) return null
            var left = parseTerm(depth + 1) ?: return null
            while (true) {
                skipWs()
                val op = peek()
                if (op == '+' || op == '-') {
                    pos++
                    val right = parseTerm(depth + 1) ?: return null
                    left = if (op == '+') left + right else left - right
                    if (!left.isFinite()) return null
                } else {
                    break
                }
            }
            return left
        }

        private fun parseTerm(depth: Int): Double? {
            if (depth > MAX_DEPTH) return null
            var left = parsePower(depth + 1) ?: return null
            while (true) {
                skipWs()
                val op = peek()
                when (op) {
                    '*' -> {
                        pos++
                        val right = parsePower(depth + 1) ?: return null
                        left *= right
                    }
                    '/' -> {
                        pos++
                        val right = parsePower(depth + 1) ?: return null
                        if (abs(right) == 0.0) return null
                        left /= right
                    }
                    '%' -> {
                        pos++
                        val right = parsePower(depth + 1) ?: return null
                        if (abs(right) == 0.0) return null
                        left %= right
                    }
                    '(' -> {
                        // Неявное умножение вида 2(3+4)
                        val right = parsePower(depth + 1) ?: return null
                        left *= right
                    }
                    else -> return left
                }
                if (!left.isFinite()) return null
            }
        }

        private fun parsePower(depth: Int): Double? {
            if (depth > MAX_DEPTH) return null
            val base = parseUnary(depth + 1) ?: return null
            skipWs()
            if (peek() == '^') {
                pos++
                val exp = parsePower(depth + 1) ?: return null
                if (abs(exp) > MAX_EXPONENT_ABS) return null
                val res = base.pow(exp)
                return if (res.isFinite()) res else null
            }
            return base
        }

        private fun parseUnary(depth: Int): Double? {
            if (depth > MAX_DEPTH) return null
            skipWs()
            return when (peek()) {
                '+' -> {
                    pos++
                    parseUnary(depth + 1)
                }
                '-' -> {
                    pos++
                    val v = parseUnary(depth + 1) ?: return null
                    if (v == 0.0) 0.0 else -v
                }
                else -> parsePrimary(depth + 1)
            }
        }

        private fun parsePrimary(depth: Int): Double? {
            if (depth > MAX_DEPTH) return null
            skipWs()
            if (pos >= src.length) return null
            val ch = src[pos]

            if (ch == '(') {
                pos++
                val inner = parseExpr(depth + 1) ?: return null
                skipWs()
                if (peek() != ')') return null
                pos++
                return inner
            }

            if (ch.isDigit() || ch == '.') {
                return parseNumber()
            }

            if (ch.isLetter()) {
                val start = pos
                while (pos < src.length && src[pos].isLetter()) {
                    pos++
                }
                val ident = src.substring(start, pos).lowercase(Locale.ROOT)
                return when (ident) {
                    "pi" -> PI
                    "e" -> Math.E
                    else -> parseFunction(ident, depth + 1)
                }
            }

            return null
        }

        private fun parseFunction(name: String, depth: Int): Double? {
            skipWs()
            if (peek() != '(') return null
            pos++
            val arg = parseExpr(depth + 1) ?: return null
            skipWs()
            if (peek() != ')') return null
            pos++
            val res = when (name) {
                "sqrt" -> if (arg < 0.0) return null else sqrt(arg)
                "sin" -> sin(arg)
                "cos" -> cos(arg)
                "tan" -> {
                    val c = cos(arg)
                    if (abs(c) < 1e-15) return null
                    tan(arg)
                }
                "abs" -> abs(arg)
                "round" -> round(arg)
                "floor" -> floor(arg)
                "ceil" -> ceil(arg)
                "ln" -> if (arg <= 0.0) return null else ln(arg)
                "log" -> if (arg <= 0.0) return null else log10(arg)
                else -> return null
            }
            return if (res.isFinite()) res else null
        }

        private fun parseNumber(): Double? {
            val start = pos
            if (src[pos] == '0' && pos + 1 < src.length) {
                val next = src[pos + 1]
                if (next == 'x' || next == 'X') {
                    pos += 2
                    val hexStart = pos
                    while (pos < src.length && isHexDigit(src[pos])) pos++
                    if (pos == hexStart || pos - hexStart > 14) return null
                    return src.substring(hexStart, pos).toLongOrNull(16)?.toDouble()
                }
                if (next == 'b' || next == 'B') {
                    pos += 2
                    val binStart = pos
                    while (pos < src.length && (src[pos] == '0' || src[pos] == '1')) pos++
                    if (pos == binStart || pos - binStart > 53) return null
                    return src.substring(binStart, pos).toLongOrNull(2)?.toDouble()
                }
            }

            var hasDot = false
            var hasDigit = false
            while (pos < src.length) {
                val c = src[pos]
                if (c.isDigit()) {
                    hasDigit = true
                    pos++
                } else if (c == '.' && !hasDot) {
                    hasDot = true
                    pos++
                } else {
                    break
                }
            }
            if (!hasDigit) return null

            // Научная нотация: 1e5, 2.5E-3
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                val save = pos
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                val expStart = pos
                while (pos < src.length && src[pos].isDigit()) pos++
                if (pos == expStart) {
                    pos = save
                }
            }

            val token = src.substring(start, pos)
            return token.toDoubleOrNull()?.takeIf { it.isFinite() }
        }

        private fun isHexDigit(c: Char): Boolean =
            c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
    }
}
