/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.docviewer

import org.telegram.messenger.FileLoader
import org.telegram.messenger.MessageObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale

data class DocumentTypeInfo(
    val badge: String,
    val isCodeLike: Boolean,
)

data class LoadedDocument(
    val lines: List<String>,
    val detectedEncoding: DocumentEncoding,
    val activeEncoding: DocumentEncoding,
    val fileSizeBytes: Long,
    val loadedBytes: Long,
    val truncated: Boolean,
    val totalChars: Int,
    val maxLineLength: Int,
    val typeInfo: DocumentTypeInfo,
)

sealed interface LoadResult {
    data class Success(val doc: LoadedDocument) : LoadResult
    data object BinaryFile : LoadResult
    data class Error(val message: String) : LoadResult
}

object DocumentFileLoader {

    const val MAX_LOAD_BYTES = 16L * 1024L * 1024L
    const val MAX_MARKDOWN_INLINE_BYTES = 64L * 1024L
    const val MAX_DIFF_INLINE_BYTES = 2L * 1024L * 1024L
    private const val SAMPLE_BYTES = 64 * 1024

    private val EXCLUDED_EXTENSIONS: Set<String> = setOf(
        "pdf", "attheme", "plugin", "icons", "elbak", "extera_backup", "pill",
        "apk", "xapk", "apkm", "zip", "rar", "7z", "tar", "gz", "bz2", "xz",
        "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp",
        "epub", "fb2", "djvu",
        "png", "jpg", "jpeg", "webp", "gif", "bmp",
        "mp3", "mp4", "mkv", "ogg", "opus", "wav", "flac", "tgs", "webm",
        "ttf", "otf", "woff", "woff2",
        "so", "dex", "jar", "db", "sqlite", "bin", "exe", "dll",
    )

    private val PLAIN_TEXT_EXTENSIONS: Set<String> = setOf(
        "txt", "text", "nfo", "srt", "vtt", "ass", "sub", "ics", "vcf", "m3u", "m3u8",
        "md", "mkd", "mdwn", "mkdn", "mdown", "markdown", "url", "desktop",
    )

    private val CODE_EXTENSIONS: Set<String> = setOf(
        "log", "out", "err", "trace",
        "json", "json5", "jsonl", "ndjson", "webmanifest", "har",
        "xml", "rss", "atom", "plist", "svg", "xaml",
        "yaml", "yml", "toml", "ini", "cfg", "conf", "config", "properties", "props", "env", "dotenv",
        "csv", "tsv", "reg", "htaccess",
        "gitignore", "gitattributes", "gitmodules", "editorconfig", "dockerignore",
        "http", "html", "htm", "xhtml", "css", "scss", "sass", "less",
        "sql", "graphql", "gql", "proto", "protobuf",
        "py", "pyw", "kt", "kts", "java", "gradle", "groovy",
        "js", "mjs", "cjs", "jsx", "ts", "tsx",
        "c", "h", "cpp", "cc", "cxx", "hpp", "hh", "hxx",
        "cs", "fs", "fsx", "rs", "go", "swift", "dart",
        "php", "phtml", "rb", "gemspec", "lua", "pl", "pm", "r",
        "scala", "hs", "ex", "exs", "erl", "hrl",
        "sh", "bash", "zsh", "fish", "shell", "ps1", "psm1", "psd1", "bat", "cmd",
        "vb", "vba", "glsl", "vert", "frag", "geom", "comp",
        "cmake", "make", "mk", "mak", "dockerfile",
        "diff", "patch", "nix", "tf", "hcl", "vue", "svelte", "astro",
    )

    private val MARKDOWN_EXTENSIONS: Set<String> = setOf(
        "md", "mkd", "mdwn", "mkdn", "mdown", "markdown",
    )

    private val DIFF_EXTENSIONS: Set<String> = setOf(
        "diff", "patch",
    )

    private val SPECIAL_PLAIN_FILENAMES: Set<String> = setOf(
        "readme", "license", "changelog",
    )

    private val SPECIAL_CODE_FILENAMES: Set<String> = setOf(
        "dockerfile", "makefile", "gnumakefile", "cmakelists.txt",
        ".gitignore", ".gitattributes", ".gitmodules", ".dockerignore",
        ".editorconfig", ".env", "procfile", "gemfile", "rakefile", "vagrantfile",
    )

    private val SUPPORTED_MIME_EXACT: Set<String> = setOf(
        "application/json",
        "application/ld+json",
        "application/json5",
        "application/xml",
        "application/yaml",
        "application/x-yaml",
        "application/javascript",
        "application/x-javascript",
        "application/x-sh",
        "application/sql",
        "application/toml",
    )

    fun isSupportedDocument(fileName: String?, ext: String?, mimeType: String?): Boolean {
        val baseName = baseName(fileName).lowercase(Locale.ROOT)
        val normalizedExt = resolveExtension(baseName, ext)

        if (normalizedExt.isNotEmpty() && normalizedExt in EXCLUDED_EXTENSIONS) {
            return false
        }
        if (baseName in SPECIAL_CODE_FILENAMES || baseName in SPECIAL_PLAIN_FILENAMES) {
            return true
        }
        if (baseName.startsWith("dockerfile.") || baseName.startsWith("makefile.") || baseName.startsWith(".env.")) {
            return true
        }
        if (normalizedExt.isNotEmpty() && (normalizedExt in PLAIN_TEXT_EXTENSIONS || normalizedExt in CODE_EXTENSIONS)) {
            return true
        }
        val cleanMime = cleanMime(mimeType)
        if (cleanMime.startsWith("text/")) {
            return true
        }
        if (cleanMime in SUPPORTED_MIME_EXACT) {
            return true
        }
        return false
    }

    fun isPureMarkdownOrDiffSmall(message: MessageObject?): Boolean {
        val doc = message?.document ?: return false
        val fileName = FileLoader.getDocumentFileName(doc)
        val base = baseName(fileName).lowercase(Locale.ROOT)
        val ext = resolveExtension(base, message.extension)
        val mime = cleanMime(message.mimeType)
        val size = doc.size

        val isMd = ext in MARKDOWN_EXTENSIONS ||
            mime == "text/markdown" || mime == "text/x-markdown" || mime == "text/x-web-markdown"
        if (isMd && size <= MAX_MARKDOWN_INLINE_BYTES) {
            return true
        }

        val isDiff = ext in DIFF_EXTENSIONS ||
            mime == "text/x-diff" || mime == "text/x-patch"
        if (isDiff && size <= MAX_DIFF_INLINE_BYTES) {
            return true
        }
        return false
    }

    fun resolveTypeInfo(fileName: String?, ext: String?, mimeType: String?): DocumentTypeInfo {
        val base = baseName(fileName).lowercase(Locale.ROOT)
        val resolvedExt = resolveExtension(base, ext)

        if (base in SPECIAL_CODE_FILENAMES || base.startsWith("dockerfile.") || base.startsWith("makefile.") || base.startsWith(".env.")) {
            val badge = when {
                base.startsWith("dockerfile") -> "DOCKER"
                base.startsWith("makefile") || base == "gnumakefile" -> "MAKE"
                base == "cmakelists.txt" -> "CMAKE"
                base.startsWith(".env") -> "ENV"
                else -> base.removePrefix(".").uppercase(Locale.ROOT).take(8)
            }
            return DocumentTypeInfo(badge = badge, isCodeLike = true)
        }
        if (base in SPECIAL_PLAIN_FILENAMES) {
            return DocumentTypeInfo(badge = base.uppercase(Locale.ROOT), isCodeLike = false)
        }
        if (resolvedExt in CODE_EXTENSIONS) {
            return DocumentTypeInfo(badge = resolvedExt.uppercase(Locale.ROOT).take(8), isCodeLike = true)
        }
        if (resolvedExt in PLAIN_TEXT_EXTENSIONS) {
            return DocumentTypeInfo(badge = resolvedExt.uppercase(Locale.ROOT).take(8), isCodeLike = false)
        }

        val cleanMime = cleanMime(mimeType)
        return when {
            cleanMime == "application/json" || cleanMime == "application/ld+json" || cleanMime == "application/json5" ->
                DocumentTypeInfo("JSON", true)
            cleanMime == "application/xml" || cleanMime == "text/xml" ->
                DocumentTypeInfo("XML", true)
            cleanMime.contains("yaml") ->
                DocumentTypeInfo("YAML", true)
            cleanMime.contains("javascript") ->
                DocumentTypeInfo("JS", true)
            cleanMime == "application/x-sh" ->
                DocumentTypeInfo("SH", true)
            cleanMime == "application/sql" ->
                DocumentTypeInfo("SQL", true)
            cleanMime == "application/toml" ->
                DocumentTypeInfo("TOML", true)
            cleanMime == "text/csv" ->
                DocumentTypeInfo("CSV", true)
            cleanMime == "text/html" ->
                DocumentTypeInfo("HTML", true)
            cleanMime == "text/css" ->
                DocumentTypeInfo("CSS", true)
            else -> DocumentTypeInfo("TXT", false)
        }
    }

    fun loadDocument(
        file: File,
        fileName: String,
        mimeType: String?,
        forcedEncodingId: String = AUTO_ENCODING_ID,
    ): LoadResult {
        if (!file.exists() || !file.isFile) {
            return LoadResult.Error("Файл не найден")
        }
        return try {
            val fileSize = file.length()
            val toReadLong = fileSize.coerceAtMost(MAX_LOAD_BYTES)
            val truncated = fileSize > MAX_LOAD_BYTES
            val initialCap = toReadLong.toInt().coerceIn(256, 2 * 1024 * 1024)
            val out = ByteArrayOutputStream(initialCap)
            val buffer = ByteArray(32 * 1024)
            var remaining = toReadLong

            FileInputStream(file).use { input ->
                while (remaining > 0L) {
                    val chunk = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = input.read(buffer, 0, chunk)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }

            var rawBytes = out.toByteArray()
            val sampleLen = minOf(rawBytes.size, SAMPLE_BYTES)
            val isAuto = forcedEncodingId == AUTO_ENCODING_ID || forcedEncodingId.isBlank()

            if (isAuto && DocumentEncodingDetector.isLikelyBinary(rawBytes, sampleLen)) {
                return LoadResult.BinaryFile
            }

            val detected = DocumentEncodingDetector.detect(rawBytes, sampleLen)
            val active = if (isAuto) detected else (DocumentEncoding.fromId(forcedEncodingId) ?: detected)

            // When truncated at the byte limit, trim back to the last newline so we don't split a line or multi-byte char.
            if (truncated && rawBytes.isNotEmpty()) {
                val lastNl = rawBytes.indexOfLast { it == '\n'.code.toByte() }
                if (lastNl > rawBytes.size / 2) {
                    rawBytes = rawBytes.copyOfRange(0, lastNl)
                }
            }

            val decoded = DocumentEncodingDetector.decodeBytes(rawBytes, active)
            val lines = splitLinesFast(decoded)
            var maxLen = 0
            for (i in lines.indices) {
                val l = lines[i].length
                if (l > maxLen) maxLen = l
            }
            val typeInfo = resolveTypeInfo(fileName, null, mimeType)

            LoadResult.Success(
                LoadedDocument(
                    lines = lines,
                    detectedEncoding = detected,
                    activeEncoding = active,
                    fileSizeBytes = fileSize,
                    loadedBytes = rawBytes.size.toLong(),
                    truncated = truncated,
                    totalChars = decoded.length,
                    maxLineLength = maxLen,
                    typeInfo = typeInfo,
                ),
            )
        } catch (t: Throwable) {
            LoadResult.Error(t.localizedMessage ?: "Не удалось прочитать файл")
        }
    }

    private fun splitLinesFast(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val result = ArrayList<String>(minOf(text.length / 40 + 1, 65536))
        val len = text.length
        var start = 0
        var i = 0
        while (i < len) {
            if (text[i] == '\n') {
                val end = if (i > start && text[i - 1] == '\r') i - 1 else i
                result.add(text.substring(start, end))
                start = i + 1
            }
            i++
        }
        if (start <= len) {
            val end = if (len > start && text[len - 1] == '\r') len - 1 else len
            result.add(text.substring(start, end))
        }
        return result
    }

    private fun baseName(fileName: String?): String {
        if (fileName.isNullOrBlank()) return ""
        val slash = maxOf(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'))
        return if (slash >= 0) fileName.substring(slash + 1) else fileName
    }

    private fun resolveExtension(lowerBaseName: String, rawExt: String?): String {
        val cleanedRaw = rawExt?.trim()?.trimStart('.')?.lowercase(Locale.ROOT).orEmpty()
        if (cleanedRaw.isNotEmpty()) return cleanedRaw
        val dot = lowerBaseName.lastIndexOf('.')
        if (dot <= 0 || dot >= lowerBaseName.length - 1) return ""
        return lowerBaseName.substring(dot + 1)
    }

    private fun cleanMime(mimeType: String?): String {
        if (mimeType.isNullOrBlank()) return ""
        val semi = mimeType.indexOf(';')
        val raw = if (semi >= 0) mimeType.substring(0, semi) else mimeType
        return raw.trim().lowercase(Locale.ROOT)
    }
}
