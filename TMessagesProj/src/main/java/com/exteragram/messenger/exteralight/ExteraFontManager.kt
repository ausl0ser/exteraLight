/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import android.graphics.Typeface
import android.os.Build
import android.os.Looper
import com.exteragram.messenger.utils.network.ExteraHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.NotificationCenter
import org.telegram.ui.ActionBar.INavigationLayout
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class ExteraFontEntry(
    val id: String,
    val displayName: String,
    val familyQuery: String,
    val category: String,
    val supportsCyrillic: Boolean,
    val sampleNote: String,
) {
    val downloadUrl: String
        get() = ExteraFontManager.buildCssUrl(familyQuery, withWeight = true)
}

object ExteraFontManager {

    interface Listener {
        fun onFontsStateChanged()
    }

    private const val FONTS_DIR_NAME = "exteralight_fonts"
    private const val MAX_FONT_BYTES = 5 * 1024 * 1024L
    private const val MIN_FONT_BYTES = 1024L
    private const val MAX_CSS_BYTES = 64 * 1024
    private const val MAX_REDIRECTS = 3
    private const val LEGACY_TTF_USER_AGENT = "Mozilla/4.0"

    private val SAFE_ID_REGEX = Regex("^[a-z0-9_]{1,40}$")
    private val ALLOWED_CSS_HOSTS = setOf("fonts.googleapis.com")
    private val ALLOWED_FONT_HOSTS = setOf("fonts.gstatic.com")
    private val FONT_FACE_BLOCK_REGEX by lazy {
        Regex("""@font-face\s*\{([^}]+)\}""", RegexOption.IGNORE_CASE)
    }
    private val CSS_URL_REGEX by lazy {
        Regex(
            """url\(\s*['"]?(https://fonts\.gstatic\.com/[^'")\s]+)['"]?\s*\)""",
            RegexOption.IGNORE_CASE,
        )
    }
    private val FONT_WEIGHT_REGEX by lazy {
        Regex("""font-weight\s*:\s*(\d+)""", RegexOption.IGNORE_CASE)
    }
    private val FONT_STYLE_REGEX by lazy {
        Regex("""font-style\s*:\s*([a-z]+)""", RegexOption.IGNORE_CASE)
    }

    private val SKIP_PATH_TOKENS = arrayOf(
        "rmono",
        "num.otf",
        "emoji",
        "icon",
        "gram.ttf",
        "fontawesome",
        "symbols",
        "material",
    )

    private val catalogList: List<ExteraFontEntry> = listOf(
        ExteraFontEntry("inter", "Inter", "Inter", "Sans", true, "Чёткий интерфейс и высокая читаемость"),
        ExteraFontEntry("manrope", "Manrope", "Manrope", "Sans", true, "Современный геометричный гротеск"),
        ExteraFontEntry("plus_jakarta_sans", "Plus Jakarta Sans", "Plus Jakarta Sans", "Sans", false, "Мягкие формы для латиницы"),
        ExteraFontEntry("rubik", "Rubik", "Rubik", "Rounded", true, "Аккуратные скруглённые углы"),
        ExteraFontEntry("nunito", "Nunito", "Nunito", "Rounded", true, "Дружелюбный округлый шрифт"),
        ExteraFontEntry("montserrat", "Montserrat", "Montserrat", "Sans", true, "Выразительная геометрия"),
        ExteraFontEntry("jetbrains_mono", "JetBrains Mono", "JetBrains Mono", "Mono", true, "Моноширинный для кода и логов"),
        ExteraFontEntry("fira_sans", "Fira Sans", "Fira Sans", "Sans", true, "Баланс компактности и контраста"),
        ExteraFontEntry("onest", "Onest", "Onest", "Sans", true, "Гуманистичный экранный гротеск"),
        ExteraFontEntry("golos_text", "Golos Text", "Golos Text", "Sans", true, "Создан специально для кириллицы"),
        ExteraFontEntry("roboto_flex", "Roboto Flex", "Roboto Flex", "Sans", true, "Эволюция классического Roboto"),
        ExteraFontEntry("comfortaa", "Comfortaa", "Comfortaa", "Rounded", true, "Игривый круглый характер"),
        ExteraFontEntry("raleway", "Raleway", "Raleway", "Sans", true, "Элегантные тонкие штрихи"),
        ExteraFontEntry("oswald", "Oswald", "Oswald", "Display", true, "Узкий акцентный заголовочный"),
        ExteraFontEntry("playfair_display", "Playfair Display", "Playfair Display", "Serif", true, "Контрастная антиква с засечками"),
        ExteraFontEntry("ibm_plex_sans", "IBM Plex Sans", "IBM Plex Sans", "Sans", true, "Инженерная строгость и чёткость"),
        ExteraFontEntry("outfit", "Outfit", "Outfit", "Sans", false, "Чистый минимализм для латиницы"),
        ExteraFontEntry("space_grotesk", "Space Grotesk", "Space Grotesk", "Display", false, "Необычная графика для латиницы"),
        ExteraFontEntry("ubuntu", "Ubuntu", "Ubuntu", "Sans", true, "Узнаваемый мягкий ритм"),
        ExteraFontEntry("pt_sans", "PT Sans", "PT Sans", "Sans", true, "Классический текстовый с кириллицей"),
    )

    private val catalogMap: Map<String, ExteraFontEntry> = catalogList.associateBy { it.id }

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ExteraFontDl").apply { isDaemon = true }
    }

    private val httpClient: OkHttpClient by lazy {
        val base = try {
            ExteraHttpClient.client
        } catch (_: Throwable) {
            null
        }
        (base?.newBuilder() ?: OkHttpClient.Builder())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val listeners = CopyOnWriteArraySet<Listener>()
    private val activeDownloads = ConcurrentHashMap<String, Boolean>()
    private val downloadProgress = ConcurrentHashMap<String, Float>()
    private val variantCache = ConcurrentHashMap<String, Typeface>()
    private val previewCache = ConcurrentHashMap<String, Typeface>()

    @Volatile
    private var activeFontId: String = ""

    @Volatile
    private var cachedBaseFontId: String = ""

    @Volatile
    private var cachedBaseTypeface: Typeface? = null

    fun buildCssUrl(familyQuery: String, withWeight: Boolean): String {
        val encoded = URLEncoder.encode(familyQuery, "UTF-8").replace("+", "%20")
        return if (withWeight) {
            "https://fonts.googleapis.com/css2?family=$encoded:wght@400&display=swap"
        } else {
            "https://fonts.googleapis.com/css2?family=$encoded&display=swap"
        }
    }

    fun getCatalog(): List<ExteraFontEntry> = catalogList

    fun findEntry(id: String): ExteraFontEntry? = catalogMap[id]

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        val action = Runnable {
            for (l in listeners) {
                try {
                    l.onFontsStateChanged()
                } catch (t: Throwable) {
                    FileLog.e(t)
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run()
        } else {
            AndroidUtilities.runOnUIThread(action)
        }
    }

    @JvmStatic
    fun getActiveFontId(): String {
        if (ApplicationLoader.applicationContext == null) return ""
        return try {
            val id = ExteraLightStyleConfig.customFontId.trim()
            if (id != activeFontId) {
                activeFontId = id
            }
            id
        } catch (_: Throwable) {
            activeFontId
        }
    }

    fun isDownloading(id: String): Boolean = activeDownloads.containsKey(id)

    fun getDownloadProgress(id: String): Float = downloadProgress[id] ?: 0f

    private fun getFontsDir(): File? {
        val ctx = ApplicationLoader.applicationContext ?: return null
        val dir = File(ctx.filesDir, FONTS_DIR_NAME)
        if (!dir.exists() && !dir.mkdirs()) {
            return null
        }
        return dir
    }

    private fun resolveSafeFile(id: String, suffix: String = ".ttf"): File? {
        if (!SAFE_ID_REGEX.matches(id) || !catalogMap.containsKey(id)) return null
        val dir = getFontsDir() ?: return null
        val file = File(dir, "$id$suffix")
        return try {
            val dirCanon = dir.canonicalPath + File.separator
            val fileCanon = file.canonicalPath
            if (fileCanon.startsWith(dirCanon)) file else null
        } catch (_: Throwable) {
            null
        }
    }

    fun getFontFile(id: String): File? = resolveSafeFile(id, ".ttf")

    fun isDownloaded(id: String): Boolean {
        val file = resolveSafeFile(id, ".ttf") ?: return false
        return file.isFile && file.length() in MIN_FONT_BYTES..MAX_FONT_BYTES
    }

    fun getDownloadedSizeBytes(id: String): Long {
        val file = resolveSafeFile(id, ".ttf") ?: return 0L
        return if (file.isFile) file.length() else 0L
    }

    fun getPreviewTypeface(id: String): Typeface? {
        if (id.isBlank()) return null
        previewCache[id]?.let { return it }
        val file = resolveSafeFile(id, ".ttf") ?: return null
        if (!file.isFile || file.length() !in MIN_FONT_BYTES..MAX_FONT_BYTES) return null
        return try {
            val tf = Typeface.createFromFile(file)
            if (tf != null) {
                previewCache[id] = tf
            }
            tf
        } catch (t: Throwable) {
            FileLog.e("ExteraFontManager preview failed for $id", t)
            null
        }
    }

    /**
     * Быстрый перехватчик для `AndroidUtilities.getTypeface(assetPath)`.
     * Возвращает `null`, если пользовательский шрифт не выбран или `assetPath` является служебным
     * (моноширинный, цифры, эмодзи, иконки и т. п.).
     */
    @JvmStatic
    fun getTypefaceForAsset(assetPath: String?): Typeface? {
        if (assetPath.isNullOrBlank()) return null
        val fontId = getActiveFontId()
        if (fontId.isEmpty()) return null

        val lower = assetPath.lowercase(Locale.ROOT)
        if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) return null
        for (token in SKIP_PATH_TOKENS) {
            if (lower.contains(token)) return null
        }

        // Подменяем только стандартные текстовые шрифты интерфейса (Roboto/Sans).
        val isUiTextFont = lower.contains("rregular") ||
            lower.contains("rmedium") ||
            lower.contains("ritalic") ||
            lower.contains("rextrabold") ||
            lower.contains("rcondensed") ||
            lower.contains("roboto") ||
            lower.contains("sans")
        if (!isUiTextFont) return null

        val base = getOrLoadBaseTypeface(fontId) ?: return null
        val italic = lower.contains("italic")
        val weight = when {
            lower.contains("extrabold") || lower.contains("black") -> 800
            lower.contains("bold") -> 700
            lower.contains("semibold") -> 600
            lower.contains("medium") -> 500
            else -> 400
        }

        val cacheKey = "$fontId|$weight|$italic"
        variantCache[cacheKey]?.let { return it }

        val derived = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Typeface.create(base, weight, italic)
            } else {
                val style = when {
                    weight >= 600 && italic -> Typeface.BOLD_ITALIC
                    weight >= 600 -> Typeface.BOLD
                    italic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                }
                Typeface.create(base, style)
            }
        } catch (t: Throwable) {
            FileLog.e("ExteraFontManager variant failed for $cacheKey", t)
            base
        }

        variantCache[cacheKey] = derived
        return derived
    }

    private fun getOrLoadBaseTypeface(fontId: String): Typeface? {
        if (cachedBaseFontId == fontId) {
            val cached = cachedBaseTypeface
            if (cached != null) return cached
        }
        synchronized(this) {
            if (cachedBaseFontId == fontId) {
                val cached = cachedBaseTypeface
                if (cached != null) return cached
            }
            val file = resolveSafeFile(fontId, ".ttf") ?: return null
            if (!file.isFile || file.length() !in MIN_FONT_BYTES..MAX_FONT_BYTES) {
                cachedBaseFontId = ""
                cachedBaseTypeface = null
                return null
            }
            val loaded = try {
                Typeface.createFromFile(file)
            } catch (t: Throwable) {
                FileLog.e("ExteraFontManager load failed for $fontId", t)
                null
            }
            if (loaded != null) {
                cachedBaseFontId = fontId
                cachedBaseTypeface = loaded
                previewCache[fontId] = loaded
            } else {
                cachedBaseFontId = ""
                cachedBaseTypeface = null
            }
            return loaded
        }
    }

    @JvmStatic
    fun clearVariantCache() {
        variantCache.clear()
    }

    fun applyFont(id: String, layout: INavigationLayout? = null): Boolean {
        if (id.isBlank()) {
            resetToSystem(layout)
            return true
        }
        if (!isDownloaded(id)) return false
        activeFontId = id
        cachedBaseFontId = ""
        cachedBaseTypeface = null
        variantCache.clear()
        ExteraLightStyleConfig.customFontId = id
        reloadUiAfterFontChange(layout)
        notifyListeners()
        return true
    }

    fun resetToSystem(layout: INavigationLayout? = null) {
        activeFontId = ""
        cachedBaseFontId = ""
        cachedBaseTypeface = null
        variantCache.clear()
        ExteraLightStyleConfig.customFontId = ""
        reloadUiAfterFontChange(layout)
        notifyListeners()
    }

    private fun reloadUiAfterFontChange(layout: INavigationLayout?) {
        val action = Runnable {
            AndroidUtilities.clearTypefaceCache()
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.reloadInterface)
            try {
                layout?.rebuildFragments(0)
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run()
        } else {
            AndroidUtilities.runOnUIThread(action)
        }
    }

    fun downloadFont(
        id: String,
        onProgress: ((Float) -> Unit)? = null,
        onDone: ((Result<File>) -> Unit)? = null,
    ) {
        val entry = catalogMap[id]
        if (entry == null || !SAFE_ID_REGEX.matches(id)) {
            AndroidUtilities.runOnUIThread {
                onDone?.invoke(Result.failure(IllegalArgumentException("Неизвестный шрифт: $id")))
            }
            return
        }
        if (activeDownloads.putIfAbsent(id, true) != null) {
            return
        }
        downloadProgress[id] = 0f
        notifyListeners()

        executor.execute {
            val targetFile = resolveSafeFile(id, ".ttf")
            val tmpFile = resolveSafeFile(id, ".ttf.tmp")
            if (targetFile == null || tmpFile == null) {
                finishDownload(id, Result.failure(IllegalStateException("Не удалось подготовить каталог шрифтов")), onDone)
                return@execute
            }

            try {
                val resolvedFontUrl = resolveGoogleFontBinaryUrl(entry)
                reportProgress(id, 0.08f, onProgress)

                executeAllowedGet(
                    initialUrl = resolvedFontUrl,
                    allowedHosts = ALLOWED_FONT_HOSTS,
                    userAgent = LEGACY_TTF_USER_AGENT,
                ).use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Сервер вернул HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Пустой ответ при загрузке шрифта")
                    val contentLength = body.contentLength()
                    if (contentLength > MAX_FONT_BYTES) {
                        throw IllegalStateException("Файл шрифта превышает лимит 5 МБ")
                    }

                    var totalRead = 0L
                    var lastReported = 0.08f
                    FileOutputStream(tmpFile).use { out ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                totalRead += read
                                if (totalRead > MAX_FONT_BYTES) {
                                    throw IllegalStateException("Файл шрифта превышает лимит 5 МБ")
                                }
                                out.write(buffer, 0, read)
                                if (contentLength > 0L) {
                                    val p = (0.08f + 0.87f * (totalRead.toFloat() / contentLength.toFloat())).coerceIn(0.08f, 0.95f)
                                    if (p - lastReported >= 0.03f) {
                                        lastReported = p
                                        reportProgress(id, p, onProgress)
                                    }
                                }
                            }
                        }
                        out.flush()
                        try {
                            out.fd.sync()
                        } catch (_: Throwable) {
                        }
                    }

                    if (totalRead < MIN_FONT_BYTES) {
                        throw IllegalStateException("Загруженный файл слишком мал ($totalRead байт)")
                    }
                }

                if (!hasValidSfntHeader(tmpFile)) {
                    throw IllegalStateException("Полученный файл не является валидным TTF/OTF шрифтом")
                }

                // Проверяем шрифт на фоновом потоке до атомарной замены.
                val probeTypeface = try {
                    Typeface.createFromFile(tmpFile)
                } catch (t: Throwable) {
                    throw IllegalStateException("Не удалось инициализировать шрифт: ${t.message}", t)
                } ?: throw IllegalStateException("Система отклонила файл шрифта")

                var replaced = tmpFile.renameTo(targetFile)
                if (!replaced) {
                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    replaced = tmpFile.renameTo(targetFile)
                }
                if (!replaced) {
                    throw IllegalStateException("Не удалось сохранить файл шрифта")
                }

                previewCache[id] = probeTypeface
                if (activeFontId == id) {
                    cachedBaseFontId = ""
                    cachedBaseTypeface = null
                    variantCache.clear()
                }
                reportProgress(id, 1f, onProgress)
                finishDownload(id, Result.success(targetFile), onDone)
            } catch (t: Throwable) {
                FileLog.e("ExteraFontManager download failed for $id", t)
                finishDownload(id, Result.failure(t), onDone)
            } finally {
                if (tmpFile.exists()) {
                    try {
                        tmpFile.delete()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    private fun reportProgress(id: String, progress: Float, onProgress: ((Float) -> Unit)?) {
        downloadProgress[id] = progress
        if (onProgress != null) {
            AndroidUtilities.runOnUIThread { onProgress(progress) }
        }
        notifyListeners()
    }

    private fun finishDownload(
        id: String,
        result: Result<File>,
        onDone: ((Result<File>) -> Unit)?,
    ) {
        activeDownloads.remove(id)
        downloadProgress.remove(id)
        notifyListeners()
        AndroidUtilities.runOnUIThread { onDone?.invoke(result) }
    }

    fun deleteFont(id: String, layout: INavigationLayout? = null): Boolean {
        val wasActive = getActiveFontId() == id
        if (wasActive) {
            resetToSystem(layout)
        }
        previewCache.remove(id)
        val file = resolveSafeFile(id, ".ttf")
        val tmp = resolveSafeFile(id, ".ttf.tmp")
        var deleted = false
        try {
            if (tmp != null && tmp.exists()) tmp.delete()
            if (file != null && file.exists()) {
                deleted = file.delete()
            }
        } catch (t: Throwable) {
            FileLog.e(t)
        }
        notifyListeners()
        return deleted
    }

    fun clearCache(layout: INavigationLayout? = null) {
        val hadActive = getActiveFontId().isNotEmpty()
        if (hadActive) {
            resetToSystem(layout)
        }
        previewCache.clear()
        variantCache.clear()
        cachedBaseFontId = ""
        cachedBaseTypeface = null
        try {
            getFontsDir()?.listFiles()?.forEach { f ->
                if (f.isFile && (f.name.endsWith(".ttf") || f.name.endsWith(".tmp"))) {
                    f.delete()
                }
            }
        } catch (t: Throwable) {
            FileLog.e(t)
        }
        notifyListeners()
    }

    private fun resolveGoogleFontBinaryUrl(entry: ExteraFontEntry): String {
        val candidates = listOf(
            buildCssUrl(entry.familyQuery, withWeight = true),
            buildCssUrl(entry.familyQuery, withWeight = false),
        )
        var lastError: Throwable? = null
        for (cssUrl in candidates) {
            try {
                val css = executeAllowedGet(
                    initialUrl = cssUrl,
                    allowedHosts = ALLOWED_CSS_HOSTS,
                    userAgent = LEGACY_TTF_USER_AGENT,
                ).use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Google Fonts CSS HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IllegalStateException("Пустой CSS-ответ Google Fonts")
                    val bytes = readLimitedBytes(body.byteStream(), MAX_CSS_BYTES)
                    String(bytes, Charsets.UTF_8)
                }
                val fontUrl = extractBestFontUrl(css)
                if (fontUrl != null) {
                    validateAllowedHttpsUrl(fontUrl, ALLOWED_FONT_HOSTS)
                    return fontUrl
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw IllegalStateException("Не удалось получить ссылку на шрифт ${entry.displayName}", lastError)
    }

    private fun extractBestFontUrl(css: String): String? {
        var bestTtf: String? = null
        var bestRegularTtf: String? = null
        var fallbackAny: String? = null

        for (blockMatch in FONT_FACE_BLOCK_REGEX.findAll(css)) {
            val block = blockMatch.groupValues[1]
            val urlMatch = CSS_URL_REGEX.find(block) ?: continue
            val url = urlMatch.groupValues[1]
            val weight = FONT_WEIGHT_REGEX.find(block)?.groupValues?.get(1)?.toIntOrNull() ?: 400
            val style = FONT_STYLE_REGEX.find(block)?.groupValues?.get(1)?.lowercase(Locale.ROOT) ?: "normal"
            val isTtf = url.substringBefore('?').endsWith(".ttf", ignoreCase = true)
            val isRegular = weight == 400 && style == "normal"

            if (isTtf && isRegular) {
                bestRegularTtf = url
                break
            }
            if (isTtf && bestTtf == null) {
                bestTtf = url
            }
            if (fallbackAny == null) {
                fallbackAny = url
            }
        }

        if (bestRegularTtf != null) return bestRegularTtf
        if (bestTtf != null) return bestTtf

        val directMatches = CSS_URL_REGEX.findAll(css).map { it.groupValues[1] }.toList()
        return directMatches.firstOrNull { it.substringBefore('?').endsWith(".ttf", ignoreCase = true) }
            ?: fallbackAny
            ?: directMatches.firstOrNull()
    }

    private fun executeAllowedGet(
        initialUrl: String,
        allowedHosts: Set<String>,
        userAgent: String,
    ): okhttp3.Response {
        var currentUrl = initialUrl
        for (attempt in 0..MAX_REDIRECTS) {
            val parsed = validateAllowedHttpsUrl(currentUrl, allowedHosts)
            val request = Request.Builder()
                .url(parsed)
                .header("User-Agent", userAgent)
                .get()
                .build()
            val response = httpClient.newCall(request).execute()
            if (response.code in intArrayOf(301, 302, 303, 307, 308)) {
                val location = response.header("Location")
                response.close()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Пустой заголовок Location при редиректе")
                }
                val nextUrl = parsed.resolve(location)?.toString()
                    ?: throw IllegalStateException("Некорректный URL редиректа")
                validateAllowedHttpsUrl(nextUrl, allowedHosts)
                currentUrl = nextUrl
                continue
            }
            return response
        }
        throw IllegalStateException("Превышено число редиректов ($MAX_REDIRECTS)")
    }

    private fun validateAllowedHttpsUrl(rawUrl: String, allowedHosts: Set<String>): okhttp3.HttpUrl {
        val url = rawUrl.toHttpUrlOrNull()
            ?: throw SecurityException("Некорректный URL шрифта")
        if (!url.scheme.equals("https", ignoreCase = true)) {
            throw SecurityException("Разрешён только HTTPS")
        }
        if (url.encodedUsername.isNotEmpty() || url.encodedPassword.isNotEmpty()) {
            throw SecurityException("Учётные данные в URL запрещены")
        }
        if (url.port != 443) {
            throw SecurityException("Нестандартный порт запрещён")
        }
        val host = url.host.lowercase(Locale.ROOT)
        if (host !in allowedHosts) {
            throw SecurityException("Хост $host не входит в allowlist")
        }
        return url
    }

    private fun readLimitedBytes(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalStateException("Ответ превышает допустимый размер ($maxBytes байт)")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun hasValidSfntHeader(file: File): Boolean {
        return try {
            java.io.FileInputStream(file).use { input ->
                val header = ByteArray(4)
                if (input.read(header) != 4) return false
                val b0 = header[0].toInt() and 0xFF
                val b1 = header[1].toInt() and 0xFF
                val b2 = header[2].toInt() and 0xFF
                val b3 = header[3].toInt() and 0xFF
                val isTrueType = b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00
                val tag = String(header, Charsets.US_ASCII)
                isTrueType || tag == "OTTO" || tag == "true" || tag == "typ1" || tag == "ttcf"
            }
        } catch (_: Throwable) {
            false
        }
    }
}
