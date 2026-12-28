/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.speech

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import com.exteragram.messenger.recognitionLanguage as exteraRecognitionLanguage
import com.exteragram.messenger.speech.utils.FormatConverter
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Провайдер локального распознавания речи на базе системного Android On-Device SpeechRecognizer
 * (API 33+, стриминг PCM через ParcelFileDescriptor pipe в RecognizerIntent.EXTRA_AUDIO_SOURCE).
 */
class AndroidSpeechRecognizerProvider : VoiceRecognitionController.RecognitionProvider {

    class UnavailableException(message: String) : IllegalStateException(message)

    private val streamThreadCounter = AtomicInteger(0)
    private val streamExecutor = ThreadPoolExecutor(
        2,
        2,
        30L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue(),
        ThreadFactory { runnable ->
            Thread(runnable, "AndroidSTT-Stream-${streamThreadCounter.incrementAndGet()}").apply {
                isDaemon = true
            }
        },
    ).apply {
        allowCoreThreadTimeOut(true)
    }

    override fun listAvailableModels(): List<VoiceRecognitionController.RecognitionModel> = emptyList()

    override fun listDownloadedModels(): List<VoiceRecognitionController.RecognitionModel> = emptyList()

    override fun downloadModel(
        modelName: String,
        callback: VoiceRecognitionController.DownloadModelCallback,
    ) {
        callback.onError(UnsupportedOperationException("On-device system STT manages its own language packs"))
    }

    override fun deleteModel(modelName: String) {
        throw UnsupportedOperationException("On-device system STT manages its own language packs")
    }

    override fun recognize(
        filePath: String,
        language: String?,
        callback: VoiceRecognitionController.RecognitionCallback,
    ) {
        val context = ApplicationLoader.applicationContext
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            callback.onError(UnavailableException("ANDROID_STT_REQUIRES_API_33"))
            return
        }
        if (!isAvailable(context)) {
            callback.onError(UnavailableException("ON_DEVICE_STT_UNAVAILABLE"))
            return
        }

        recognizeApi33(context, filePath, language, callback)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun recognizeApi33(
        context: Context,
        filePath: String,
        language: String?,
        callback: VoiceRecognitionController.RecognitionCallback,
    ) {
        val resolvedLang = resolveLanguageTag(language)
        val sampleRate = try {
            FormatConverter.getSampleRate(filePath).takeIf { it > 0 } ?: 16000
        } catch (t: Throwable) {
            FileLog.e("AndroidSTT: failed to detect sample rate", t)
            16000
        }

        val pipe = try {
            ParcelFileDescriptor.createPipe()
        } catch (e: IOException) {
            FileLog.e("AndroidSTT: failed to create PCM pipe", e)
            callback.onError(e)
            return
        }

        val readFd = pipe[0]
        val writeFd = pipe[1]
        val finished = AtomicBoolean(false)
        val cleaned = AtomicBoolean(false)
        val cancelled = AtomicBoolean(false)
        val streamingStarted = AtomicBoolean(false)
        val streamingFinished = AtomicBoolean(false)
        val writeFdClosed = AtomicBoolean(false)

        val speechRecognizerRef = AtomicReference<SpeechRecognizer?>(null)
        val watchdogRef = AtomicReference<Runnable?>(null)

        fun closeWriteFdOnce() {
            if (writeFdClosed.compareAndSet(false, true)) {
                closeQuietly(writeFd)
            }
        }

        fun cleanup(forceCloseWriteFd: Boolean = false) {
            cancelled.set(true)
            watchdogRef.getAndSet(null)?.let { AndroidUtilities.cancelRunOnUIThread(it) }
            if (!cleaned.compareAndSet(false, true)) {
                if (forceCloseWriteFd) {
                    closeWriteFdOnce()
                }
                return
            }
            closeQuietly(readFd)
            if (forceCloseWriteFd || !streamingStarted.get() || streamingFinished.get()) {
                closeWriteFdOnce()
            } else {
                AndroidUtilities.runOnUIThread({
                    if (!streamingFinished.get()) {
                        closeWriteFdOnce()
                    }
                }, 5_000L)
            }
            AndroidUtilities.runOnUIThread {
                val sr = speechRecognizerRef.getAndSet(null)
                if (sr != null) {
                    try {
                        sr.cancel()
                    } catch (_: Throwable) {
                    }
                    try {
                        sr.destroy()
                    } catch (t: Throwable) {
                        FileLog.e("AndroidSTT: destroy failed", t)
                    }
                }
            }
        }

        fun finishSuccess(text: String) {
            if (!finished.compareAndSet(false, true)) {
                return
            }
            cleanup()
            callback.onCompleted(text)
        }

        fun finishError(error: Exception, forceCloseWriteFd: Boolean = false) {
            if (!finished.compareAndSet(false, true)) {
                return
            }
            cleanup(forceCloseWriteFd = forceCloseWriteFd)
            callback.onError(error)
        }

        fun finishLanguageNotSupported(lang: String) {
            if (!finished.compareAndSet(false, true)) {
                return
            }
            cleanup()
            callback.onLanguageNotSupported(lang)
        }

        val watchdogRunnable = Runnable {
            if (!finished.get()) {
                FileLog.e("AndroidSTT: recognition timed out after ${SESSION_TIMEOUT_MS}ms lang=$resolvedLang")
                finishError(IllegalStateException("ANDROID_STT_TIMEOUT"), forceCloseWriteFd = true)
            }
        }
        watchdogRef.set(watchdogRunnable)
        AndroidUtilities.runOnUIThread(watchdogRunnable, SESSION_TIMEOUT_MS)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, resolvedLang)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readFd)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, sampleRate)
        }

        val startStreamingPcm = {
            streamingStarted.set(true)
            try {
                streamExecutor.execute {
                    var pcmStream: InputStream? = null
                    var out: ParcelFileDescriptor.AutoCloseOutputStream? = null
                    try {
                        pcmStream = FormatConverter.extractAndConvertToPcm(filePath, true)
                        out = ParcelFileDescriptor.AutoCloseOutputStream(writeFd)
                        val buffer = ByteArray(8192)
                        while (!cancelled.get()) {
                            val read = pcmStream.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                        if (!cancelled.get()) {
                            out.flush()
                        }
                    } catch (e: IOException) {
                        if (!cancelled.get() && !finished.get()) {
                            FileLog.e("AndroidSTT: PCM pipe streaming failed", e)
                            // EPIPE может прийти, если recognizer уже отменил/завершил сессию с ошибкой;
                            // если ошибка ещё не пришла, подождём её или завершим после короткой задержки.
                            AndroidUtilities.runOnUIThread({
                                if (!finished.get()) {
                                    finishError(e)
                                }
                            }, 300L)
                        }
                    } catch (t: Throwable) {
                        if (!cancelled.get() && !finished.get()) {
                            FileLog.e("AndroidSTT: PCM decode failed", t)
                            finishError(if (t is Exception) t else RuntimeException(t))
                        }
                    } finally {
                        try {
                            pcmStream?.close()
                        } catch (t: Throwable) {
                            FileLog.e("AndroidSTT: pcmStream close failed", t)
                        }
                        if (writeFdClosed.compareAndSet(false, true)) {
                            if (out != null) {
                                try {
                                    out.close()
                                } catch (_: Throwable) {
                                    closeQuietly(writeFd)
                                }
                            } else {
                                closeQuietly(writeFd)
                            }
                        }
                        streamingFinished.set(true)
                    }
                }
            } catch (t: Throwable) {
                streamingStarted.set(false)
                streamingFinished.set(true)
                FileLog.e("AndroidSTT: failed to submit PCM streamer", t)
                finishError(if (t is Exception) t else RuntimeException(t), forceCloseWriteFd = true)
            }
        }

        AndroidUtilities.runOnUIThread {
            if (finished.get()) {
                cleanup()
                return@runOnUIThread
            }
            val sr = try {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } catch (t: Throwable) {
                FileLog.e("AndroidSTT: createOnDeviceSpeechRecognizer failed", t)
                finishError(if (t is Exception) t else UnavailableException(t.message ?: "ON_DEVICE_STT_CREATE_FAILED"))
                return@runOnUIThread
            }
            speechRecognizerRef.set(sr)

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.trim().orEmpty()
                    finishSuccess(text)
                }

                override fun onError(error: Int) {
                    FileLog.e("AndroidSTT: recognition error=$error lang=$resolvedLang")
                    when (error) {
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                        -> finishLanguageNotSupported(resolvedLang)

                        SpeechRecognizer.ERROR_NO_MATCH -> finishSuccess("")

                        else -> finishError(
                            IllegalStateException("ANDROID_STT_ERROR_$error")
                        )
                    }
                }
            })

            try {
                sr.startListening(intent)
                startStreamingPcm()
            } catch (t: Throwable) {
                FileLog.e("AndroidSTT: startListening failed", t)
                finishError(if (t is Exception) t else RuntimeException(t))
            }
        }
    }

    override fun unloadModels() = Unit

    override fun hasLoadedModels(): Boolean = false

    companion object {
        const val PROVIDER_KEY = "android_stt"
        private const val SESSION_TIMEOUT_MS = 90_000L

        private val SHORT_TO_BCP47 = mapOf(
            "ca" to "ca-ES",
            "cs" to "cs-CZ",
            "de" to "de-DE",
            "en" to "en-US",
            "eo" to "eo",
            "es" to "es-ES",
            "fa" to "fa-IR",
            "fr" to "fr-FR",
            "gu" to "gu-IN",
            "hi" to "hi-IN",
            "it" to "it-IT",
            "ja" to "ja-JP",
            "kk" to "kk-KZ",
            "ko" to "ko-KR",
            "nl" to "nl-NL",
            "pl" to "pl-PL",
            "pt" to "pt-BR",
            "ru" to "ru-RU",
            "tg" to "tg-TJ",
            "tr" to "tr-TR",
            "uk" to "uk-UA",
            "uz" to "uz-UZ",
            "vi" to "vi-VN",
            "zh" to "zh-CN",
        )

        @JvmStatic
        @JvmOverloads
        fun isAvailable(context: Context = ApplicationLoader.applicationContext): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                return false
            }
            return try {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            } catch (t: Throwable) {
                FileLog.e("AndroidSTT: isOnDeviceRecognitionAvailable failed", t)
                false
            }
        }

        @JvmStatic
        fun resolveLanguageTag(rawLanguage: String?): String {
            val lang = rawLanguage?.trim().orEmpty()
                .ifEmpty { exteraRecognitionLanguage.trim() }
            if (lang.isEmpty() || lang.equals("none", ignoreCase = true) || lang.equals("auto", ignoreCase = true)) {
                return Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
            }
            val normalized = lang.replace('_', '-')
            if (normalized.contains('-')) {
                return normalized
            }
            return SHORT_TO_BCP47[normalized.lowercase(Locale.ROOT)]
                ?: Locale.forLanguageTag(normalized).toLanguageTag().ifBlank { normalized }
        }

        private fun closeQuietly(fd: ParcelFileDescriptor?) {
            if (fd == null) return
            try {
                fd.close()
            } catch (_: Throwable) {
            }
        }
    }
}
