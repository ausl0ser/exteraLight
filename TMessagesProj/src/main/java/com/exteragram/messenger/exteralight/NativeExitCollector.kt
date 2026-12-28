package com.exteragram.messenger.exteralight

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Lightweight, dependency-free collector for native crash tombstones and ANR traces
 * via [ActivityManager.getHistoricalProcessExitReasons] (Android 11 / API 30+).
 */
object NativeExitCollector {

    private const val PREFS_NAME = "exteralight_exit_reports"
    private const val KEY_LAST_SEEN_TS = "last_seen_timestamp"
    private const val KEY_LAST_REPORT = "last_exit_report"
    private const val KEY_LAST_CRASH_REASON = "last_crash_reason"
    private const val KEY_LAST_EXIT_TS = "last_exit_timestamp"

    private const val MAX_EXITS_QUERY = 10
    private const val MAX_TOMBSTONE_BYTES = 1024 * 1024
    private const val MAX_ANR_TRACE_BYTES = 128 * 1024
    private const val MAX_REPORT_BYTES = 32 * 1024
    private const val MAX_OTHER_THREADS = 24
    private const val MAX_OTHER_THREAD_FRAMES = 8
    private const val MAX_CRASHING_THREAD_FRAMES = 64
    private const val MAX_LOGCAT_LINES = 150
    private const val LOGCAT_TIMEOUT_SECONDS = 3L

    data class ExitSummary(
        val timestamp: Long,
        val reasonCode: Int,
        val reasonLabel: String,
        val isCrashOrAnr: Boolean,
        val summary: String,
        val report: String
    )

    @JvmStatic
    fun collectLatestExitIfNeeded(context: Context): ExitSummary? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return null
        }
        return try {
            collectInternal(context.applicationContext ?: context)
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic
    fun getLastExitReport(context: Context): String? {
        return try {
            prefs(context).getString(KEY_LAST_REPORT, null)
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic
    fun getLastCrashReason(context: Context): String? {
        return try {
            prefs(context).getString(KEY_LAST_CRASH_REASON, null)
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic
    fun getLastExitTimestamp(context: Context): Long {
        return try {
            prefs(context).getLong(KEY_LAST_EXIT_TS, 0L)
        } catch (_: Throwable) {
            0L
        }
    }

    @JvmStatic
    fun clearLastExitReport(context: Context) {
        try {
            prefs(context).edit()
                .remove(KEY_LAST_REPORT)
                .remove(KEY_LAST_CRASH_REASON)
                .remove(KEY_LAST_EXIT_TS)
                .apply()
        } catch (_: Throwable) {
            // ignore
        }
    }

    private fun prefs(context: Context) =
        (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @RequiresApi(Build.VERSION_CODES.R)
    private fun collectInternal(context: Context): ExitSummary? {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val exits = am.getHistoricalProcessExitReasons(context.packageName, 0, MAX_EXITS_QUERY)
        if (exits.isNullOrEmpty()) return null

        val sp = prefs(context)
        val lastSeenTs = sp.getLong(KEY_LAST_SEEN_TS, 0L)

        var maxTs = lastSeenTs
        var target: ApplicationExitInfo? = null
        var fallback: ApplicationExitInfo? = null

        for (info in exits) {
            val ts = info.timestamp
            if (ts <= lastSeenTs) continue
            if (ts > maxTs) maxTs = ts
            if (fallback == null || ts > fallback.timestamp) {
                fallback = info
            }
            if (isCrashOrAnrReason(info.reason)) {
                if (target == null || ts > target.timestamp) {
                    target = info
                }
            }
        }

        val chosen = target ?: fallback ?: return null
        val isCrashOrAnr = isCrashOrAnrReason(chosen.reason)
        val reasonLabel = reasonToLabel(chosen.reason)

        val reportBuilder = StringBuilder(4096)
        appendHeader(reportBuilder, chosen, reasonLabel)

        val parsedSummary = when (chosen.reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE -> {
                val tombstone = readTombstoneSummary(chosen)
                if (tombstone != null) {
                    reportBuilder.append(tombstone.second)
                    tombstone.first
                } else {
                    chosen.description?.takeIf { it.isNotBlank() } ?: reasonLabel
                }
            }
            ApplicationExitInfo.REASON_ANR -> {
                val trace = readTraceText(chosen, MAX_ANR_TRACE_BYTES)
                if (!trace.isNullOrEmpty()) {
                    reportBuilder.append("\n--- ANR TRACE ---\n").append(trace)
                }
                val logcat = captureTailLogcat(MAX_LOGCAT_LINES)
                if (logcat.isNotEmpty()) {
                    reportBuilder.append("\n--- LOGCAT TAIL ---\n").append(logcat)
                }
                chosen.description?.takeIf { it.isNotBlank() } ?: reasonLabel
            }
            ApplicationExitInfo.REASON_CRASH -> {
                val trace = readTraceText(chosen, MAX_ANR_TRACE_BYTES)
                if (!trace.isNullOrEmpty()) {
                    reportBuilder.append("\n--- CRASH TRACE ---\n").append(trace)
                }
                chosen.description?.takeIf { it.isNotBlank() } ?: reasonLabel
            }
            else -> chosen.description?.takeIf { it.isNotBlank() } ?: reasonLabel
        }

        val finalReport = truncateUtf8(reportBuilder.toString(), MAX_REPORT_BYTES)
        val summaryLine = "$reasonLabel: $parsedSummary"

        val editor = sp.edit().putLong(KEY_LAST_SEEN_TS, maxTs)
        if (isCrashOrAnr) {
            editor
                .putString(KEY_LAST_REPORT, finalReport)
                .putString(KEY_LAST_CRASH_REASON, summaryLine)
                .putLong(KEY_LAST_EXIT_TS, chosen.timestamp)
        }
        editor.apply()

        return ExitSummary(
            timestamp = chosen.timestamp,
            reasonCode = chosen.reason,
            reasonLabel = reasonLabel,
            isCrashOrAnr = isCrashOrAnr,
            summary = summaryLine,
            report = finalReport
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun appendHeader(sb: StringBuilder, info: ApplicationExitInfo, reasonLabel: String) {
        val dateStr = try {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date(info.timestamp))
        } catch (_: Throwable) {
            info.timestamp.toString()
        }
        sb.append("Process: ").append(info.processName ?: "unknown").append('\n')
        sb.append("PID: ").append(info.pid).append("  Reason: ").append(reasonLabel)
            .append(" (").append(info.reason).append(")  Status: ").append(info.status).append('\n')
        sb.append("Time: ").append(dateStr).append(" (").append(info.timestamp).append(")\n")
        sb.append("Importance: ").append(info.importance)
            .append("  PSS: ").append(info.pss).append(" kB")
            .append("  RSS: ").append(info.rss).append(" kB\n")
        val desc = info.description
        if (!desc.isNullOrBlank()) {
            sb.append("Description: ").append(desc).append('\n')
        }
    }

    private fun isCrashOrAnrReason(reason: Int): Boolean {
        return reason == ApplicationExitInfo.REASON_CRASH ||
            reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
            reason == ApplicationExitInfo.REASON_ANR
    }

    private fun reasonToLabel(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_UNKNOWN -> "UNKNOWN"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                reason == ApplicationExitInfo.REASON_FREEZER
            ) {
                "FREEZER"
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                reason == ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE
            ) {
                "PACKAGE_STATE_CHANGE"
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                reason == ApplicationExitInfo.REASON_PACKAGE_UPDATED
            ) {
                "PACKAGE_UPDATED"
            } else {
                "REASON_$reason"
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readTombstoneSummary(info: ApplicationExitInfo): Pair<String, String>? {
        val bytes = try {
            info.traceInputStream?.use { readBytesLimited(it, MAX_TOMBSTONE_BYTES) }
        } catch (_: Throwable) {
            null
        } ?: return null

        if (bytes.isEmpty()) return null

        // Some devices/ROMs may provide plain text tombstones instead of protobuf.
        if (bytes[0] == '*'.code.toByte() || bytes.startsWithAscii("Build fingerprint")) {
            val text = String(bytes, 0, minOf(bytes.size, MAX_REPORT_BYTES), StandardCharsets.UTF_8)
            val firstLine = text.lineSequence().firstOrNull { it.contains("signal", ignoreCase = true) || it.contains("Abort", ignoreCase = true) }
                ?: "native crash"
            return firstLine.trim() to ("\n--- TOMBSTONE (TEXT) ---\n" + text)
        }

        return try {
            parseTombstoneProto(bytes)
        } catch (_: Throwable) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readTraceText(info: ApplicationExitInfo, maxBytes: Int): String? {
        return try {
            info.traceInputStream?.use { stream ->
                val bytes = readBytesLimited(stream, maxBytes)
                if (bytes.isEmpty()) null else String(bytes, StandardCharsets.UTF_8)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun readBytesLimited(stream: InputStream, maxBytes: Int): ByteArray {
        val bis = BufferedInputStream(stream)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buf.size, maxBytes - total)
            val read = bis.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun ByteArray.startsWithAscii(prefix: String): Boolean {
        if (size < prefix.length) return false
        for (i in prefix.indices) {
            if (this[i] != prefix[i].code.toByte()) return false
        }
        return true
    }

    private fun captureTailLogcat(maxLines: Int): String {
        var process: Process? = null
        return try {
            val started = ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", maxLines.toString())
                .redirectErrorStream(true)
                .start()
            process = started
            val lines = ArrayList<String>(maxLines)
            val readerThread = Thread({
                try {
                    BufferedReader(InputStreamReader(started.inputStream, StandardCharsets.UTF_8)).use { reader ->
                        var line = reader.readLine()
                        while (line != null) {
                            synchronized(lines) {
                                lines.add(line)
                                if (lines.size > maxLines) {
                                    lines.removeAt(0)
                                }
                            }
                            line = reader.readLine()
                        }
                    }
                } catch (_: Throwable) {
                    // ignore stream close/interrupt on timeout
                }
            }, "exteralight-logcat-reader").apply {
                isDaemon = true
                start()
            }
            val finished = started.waitFor(LOGCAT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                started.destroyForcibly()
            }
            readerThread.join(500L)
            synchronized(lines) {
                lines.joinToString("\n")
            }
        } catch (_: Throwable) {
            ""
        } finally {
            try {
                if (process != null && process.isAlive) {
                    process.destroyForcibly()
                }
            } catch (_: Throwable) {
                // ignore
            }
        }
    }

    private fun truncateUtf8(text: String, maxBytes: Int): String {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size <= maxBytes) return text
        val suffix = "\n...[truncated at ${maxBytes} bytes]"
        val budget = (maxBytes - suffix.toByteArray(StandardCharsets.UTF_8).size).coerceAtLeast(0)
        var end = budget
        // Walk back to a valid UTF-8 character boundary.
        while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) {
            end--
        }
        return String(bytes, 0, end, StandardCharsets.UTF_8) + suffix
    }

    // ---- Minimal Tombstone Protobuf Parser (AOSP debuggerd/proto/tombstone.proto) ----

    private data class SignalInfo(
        var number: Int = 0,
        var name: String = "",
        var code: Int = 0,
        var codeName: String = "",
        var hasFaultAddr: Boolean = false,
        var faultAddr: Long = 0L
    )

    private data class FrameInfo(
        var relPc: Long = 0L,
        var pc: Long = 0L,
        var functionName: String = "",
        var functionOffset: Long = 0L,
        var fileName: String = ""
    )

    private data class ThreadInfo(
        var id: Int = 0,
        var name: String = "",
        val frames: MutableList<FrameInfo> = ArrayList()
    )

    private fun parseTombstoneProto(data: ByteArray): Pair<String, String> {
        val reader = ProtoReader(data, 0, data.size)
        var crashingTid = 0
        var buildFingerprint = ""
        var signal: SignalInfo? = null
        var abortMessage = ""
        val causes = ArrayList<String>()
        var crashingThread: ThreadInfo? = null
        val otherThreads = ArrayList<ThreadInfo>()

        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when (fieldNumber) {
                2 -> if (wireType == 2) buildFingerprint = reader.readString() else reader.skip(wireType)
                6 -> if (wireType == 0) crashingTid = reader.readVarint().toInt() else reader.skip(wireType)
                10 -> if (wireType == 2) {
                    val sub = reader.readSubMessage()
                    signal = parseSignal(sub)
                } else reader.skip(wireType)
                11 -> if (wireType == 2) abortMessage = reader.readString() else reader.skip(wireType)
                12 -> if (wireType == 2) {
                    val cause = parseCause(reader.readSubMessage())
                    if (cause.isNotEmpty()) causes.add(cause)
                } else reader.skip(wireType)
                14 -> if (wireType == 2) {
                    val entry = parseThreadMapEntry(reader.readSubMessage(), crashingTid)
                    if (entry != null) {
                        val (keyTid, thread) = entry
                        if (thread.id == 0) thread.id = keyTid
                        if (crashingTid != 0 && (thread.id == crashingTid || keyTid == crashingTid)) {
                            crashingThread = thread
                        } else if (otherThreads.size < MAX_OTHER_THREADS) {
                            otherThreads.add(thread)
                        }
                    }
                } else reader.skip(wireType)
                else -> reader.skip(wireType)
            }
        }

        val sb = StringBuilder(2048)
        sb.append("\n--- TOMBSTONE ---\n")
        if (buildFingerprint.isNotEmpty()) {
            sb.append("Build: ").append(buildFingerprint).append('\n')
        }

        val shortSummary = buildString {
            if (signal != null) {
                val sigName = signal.name.ifEmpty { "SIG${signal.number}" }
                append(sigName)
                if (signal.codeName.isNotEmpty()) {
                    append(" (").append(signal.codeName).append(')')
                } else if (signal.code != 0) {
                    append(" (code ").append(signal.code).append(')')
                }
                if (signal.hasFaultAddr) {
                    append(" fault=0x").append(java.lang.Long.toHexString(signal.faultAddr))
                }
            } else {
                append("native crash")
            }
            if (abortMessage.isNotEmpty()) {
                append(" | ").append(abortMessage.take(160))
            }
        }

        if (signal != null) {
            sb.append("Signal: ").append(shortSummary).append('\n')
        }
        if (abortMessage.isNotEmpty()) {
            sb.append("Abort message: ").append(abortMessage).append('\n')
        }
        for (cause in causes) {
            sb.append("Cause: ").append(cause).append('\n')
        }

        if (crashingThread != null) {
            sb.append("\nCrashing thread (tid=").append(crashingThread.id)
                .append(", name=").append(crashingThread.name.ifEmpty { "?" }).append("):\n")
            appendFrames(sb, crashingThread.frames, MAX_CRASHING_THREAD_FRAMES)
        } else if (crashingTid != 0) {
            sb.append("\nCrashing tid: ").append(crashingTid).append(" (no trace entry)\n")
        }

        if (otherThreads.isNotEmpty()) {
            sb.append("\nOther threads (").append(otherThreads.size).append("):\n")
            for (t in otherThreads) {
                sb.append("  tid=").append(t.id).append(" (").append(t.name.ifEmpty { "?" }).append("):\n")
                appendFrames(sb, t.frames, MAX_OTHER_THREAD_FRAMES, indent = "    ")
            }
        }

        return shortSummary to sb.toString()
    }

    private fun appendFrames(
        sb: StringBuilder,
        frames: List<FrameInfo>,
        limit: Int,
        indent: String = "  "
    ) {
        val count = minOf(frames.size, limit)
        for (i in 0 until count) {
            val f = frames[i]
            val addr = if (f.relPc != 0L) f.relPc else f.pc
            sb.append(indent).append('#').append(i).append(" pc 0x")
                .append(java.lang.Long.toHexString(addr))
            if (f.fileName.isNotEmpty()) {
                sb.append(' ').append(f.fileName)
            }
            if (f.functionName.isNotEmpty()) {
                sb.append(" (").append(f.functionName)
                if (f.functionOffset != 0L) {
                    sb.append('+').append(f.functionOffset)
                }
                sb.append(')')
            }
            sb.append('\n')
        }
        if (frames.size > count) {
            sb.append(indent).append("... (").append(frames.size - count).append(" more frames)\n")
        }
    }

    private fun parseSignal(reader: ProtoReader): SignalInfo {
        val info = SignalInfo()
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when (fieldNumber) {
                1 -> if (wireType == 0) info.number = reader.readVarint().toInt() else reader.skip(wireType)
                2 -> if (wireType == 2) info.name = reader.readString() else reader.skip(wireType)
                3 -> if (wireType == 0) info.code = reader.readVarint().toInt() else reader.skip(wireType)
                4 -> if (wireType == 2) info.codeName = reader.readString() else reader.skip(wireType)
                8 -> if (wireType == 0) info.hasFaultAddr = reader.readVarint() != 0L else reader.skip(wireType)
                9 -> if (wireType == 0) info.faultAddr = reader.readVarint() else reader.skip(wireType)
                else -> reader.skip(wireType)
            }
        }
        return info
    }

    private fun parseCause(reader: ProtoReader): String {
        var humanReadable = ""
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when (fieldNumber) {
                1 -> if (wireType == 2) humanReadable = reader.readString() else reader.skip(wireType)
                else -> reader.skip(wireType)
            }
        }
        return humanReadable
    }

    private fun parseThreadMapEntry(reader: ProtoReader, crashingTid: Int): Pair<Int, ThreadInfo>? {
        var key = 0
        var threadBytes: ProtoReader? = null
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when (fieldNumber) {
                1 -> if (wireType == 0) key = reader.readVarint().toInt() else reader.skip(wireType)
                2 -> if (wireType == 2) threadBytes = reader.readSubMessage() else reader.skip(wireType)
                else -> reader.skip(wireType)
            }
        }
        val sub = threadBytes ?: return null
        val frameLimit = if (crashingTid != 0 && key == crashingTid) MAX_CRASHING_THREAD_FRAMES else MAX_OTHER_THREAD_FRAMES
        return key to parseThread(sub, frameLimit)
    }

    private fun parseThread(reader: ProtoReader, frameLimit: Int): ThreadInfo {
        val thread = ThreadInfo()
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when (fieldNumber) {
                1 -> if (wireType == 0) thread.id = reader.readVarint().toInt() else reader.skip(wireType)
                2 -> if (wireType == 2) thread.name = reader.readString() else reader.skip(wireType)
                6 -> if (wireType == 2) {
                    if (thread.frames.size < frameLimit) {
                        thread.frames.add(parseFrame(reader.readSubMessage()))
                    } else {
                        reader.skip(wireType)
                    }
                } else reader.skip(wireType)
                else -> reader.skip(wireType)
            }
        }
        return thread
    }

    private fun parseFrame(reader: ProtoReader): FrameInfo {
        val frame = FrameInfo()
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x7L).toInt()
            when (fieldNumber) {
                1 -> if (wireType == 0) frame.relPc = reader.readVarint() else reader.skip(wireType)
                2 -> if (wireType == 0) frame.pc = reader.readVarint() else reader.skip(wireType)
                4 -> if (wireType == 2) frame.functionName = reader.readString() else reader.skip(wireType)
                5 -> if (wireType == 0) frame.functionOffset = reader.readVarint() else reader.skip(wireType)
                6 -> if (wireType == 2) frame.fileName = reader.readString() else reader.skip(wireType)
                else -> reader.skip(wireType)
            }
        }
        return frame
    }

    private class ProtoReader(
        private val data: ByteArray,
        private var pos: Int,
        private val limit: Int
    ) {
        fun isAtEnd(): Boolean = pos >= limit

        fun readVarint(): Long {
            var result = 0L
            var shift = 0
            while (shift < 64) {
                if (pos >= limit) {
                    throw IllegalArgumentException("Truncated varint")
                }
                val b = data[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) {
                    return result
                }
                shift += 7
            }
            throw IllegalArgumentException("Malformed varint")
        }

        fun readString(): String {
            val rawLen = readVarint()
            if (rawLen < 0L || rawLen > (limit - pos).toLong()) {
                throw IllegalArgumentException("Invalid string length: $rawLen")
            }
            val len = rawLen.toInt()
            val s = String(data, pos, len, StandardCharsets.UTF_8)
            pos += len
            return s
        }

        fun readSubMessage(): ProtoReader {
            val rawLen = readVarint()
            if (rawLen < 0L || rawLen > (limit - pos).toLong()) {
                throw IllegalArgumentException("Invalid submessage length: $rawLen")
            }
            val len = rawLen.toInt()
            val sub = ProtoReader(data, pos, pos + len)
            pos += len
            return sub
        }

        fun skip(wireType: Int) {
            when (wireType) {
                0 -> readVarint()
                1 -> skipBytes(8)
                2 -> {
                    val rawLen = readVarint()
                    if (rawLen < 0L || rawLen > (limit - pos).toLong()) {
                        throw IllegalArgumentException("Invalid length-delimited skip: $rawLen")
                    }
                    pos += rawLen.toInt()
                }
                5 -> skipBytes(4)
                else -> throw IllegalArgumentException("Unsupported wire type: $wireType")
            }
        }

        private fun skipBytes(count: Int) {
            if (count < 0 || count > limit - pos) {
                throw IllegalArgumentException("Truncated fixed-size field")
            }
            pos += count
        }
    }
}
