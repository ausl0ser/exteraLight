/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.plugins.utils

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.edit
import com.exteragram.messenger.plugins.Plugin
import com.exteragram.messenger.plugins.PluginsController
import com.exteragram.messenger.plugins.pip.PipController
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.LaunchActivity
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.system.exitProcess

class PluginsWatchdog(private val controller: PluginsController) {
    data class WatchdogCrashInfo(
        val pluginId: String,
        val strikes: Int,
        val autoDisabled: Boolean
    )

    private data class ExecutionInfo(val pluginId: String)

    private val executingPlugins = ConcurrentHashMap<Thread, ExecutionInfo>()
    private val frozenExecutions = ConcurrentHashMap<Thread, ExecutionInfo>()
    private val scheduledChecks = ConcurrentHashMap<Thread, ScheduledFuture<*>>()
    private val markerScheduledChecks = ConcurrentHashMap<Thread, ScheduledFuture<*>>()
    private val idleClearFutureRef = AtomicReference<ScheduledFuture<*>?>()
    private val markerFileLock = Any()

    @Volatile
    private var markerWritten = false

    @Volatile
    private var scheduler: ScheduledExecutorService? = null

    private val watchdogFile: File
        get() = File(controller.pluginsDir, WATCHDOG_FILENAME)

    fun start() {
        val currentScheduler = scheduler
        if (currentScheduler != null && !currentScheduler.isShutdown) {
            return
        }

        val threadFactory = ThreadFactory { runnable ->
            Thread(runnable, "plugin-watchdog").apply {
                isDaemon = true
            }
        }
        scheduler = ScheduledThreadPoolExecutor(1, threadFactory).apply {
            removeOnCancelPolicy = true
        }
    }

    /**
     * Reads and deletes any leftover `plugins/.watchdog` marker from a previous crash,
     * increments the per-plugin crash strike counter, and auto-disables the plugin once
     * [CRASH_STRIKES_BEFORE_DISABLE] strikes are reached.
     *
     * Must be called during startup, never on the hook execution hot path.
     */
    fun consumePreviousWatchdogCrash(): WatchdogCrashInfo? {
        val file = watchdogFile
        if (!file.exists()) {
            return null
        }
        val rawPluginId = try {
            synchronized(markerFileLock) {
                if (!file.isFile) {
                    null
                } else {
                    val length = file.length().coerceAtMost(MAX_MARKER_BYTES).toInt()
                    if (length <= 0) {
                        null
                    } else {
                        val buf = ByteArray(length)
                        RandomAccessFile(file, "r").use { raf ->
                            raf.readFully(buf)
                        }
                        String(buf, StandardCharsets.UTF_8).trim().ifEmpty { null }
                    }
                }
            }
        } catch (e: Exception) {
            FileLog.e("Failed to read plugins watchdog marker", e)
            null
        } finally {
            runCatching { file.delete() }
            markerWritten = false
        }

        val pluginId = rawPluginId ?: return null
        val prefs = controller.preferences
        val strikeKey = PREF_STRIKE_KEY_PREFIX + pluginId
        val strikes = prefs.getInt(strikeKey, 0) + 1
        val autoDisabled = strikes >= CRASH_STRIKES_BEFORE_DISABLE
        prefs.edit {
            if (autoDisabled) {
                remove(strikeKey)
                putBoolean(PluginsController.PREF_PLUGIN_ENABLED_KEY_PREFIX + pluginId, false)
            } else {
                putInt(strikeKey, strikes)
            }
        }
        FileLog.w("PluginsWatchdog detected previous hang/crash in plugin '$pluginId' (strikes=$strikes, autoDisabled=$autoDisabled)")
        return WatchdogCrashInfo(pluginId, strikes, autoDisabled)
    }

    fun clearPluginStrikes(pluginId: String) {
        val strikeKey = PREF_STRIKE_KEY_PREFIX + pluginId
        if (controller.preferences.contains(strikeKey)) {
            controller.preferences.edit { remove(strikeKey) }
        }
    }

    fun stop() {
        idleClearFutureRef.getAndSet(null)?.cancel(false)
        for (check in markerScheduledChecks.values) {
            check.cancel(false)
        }
        markerScheduledChecks.clear()
        for (check in scheduledChecks.values) {
            check.cancel(false)
        }
        scheduledChecks.clear()
        scheduler?.shutdownNow()
        scheduler = null
        for (info in frozenExecutions.values) {
            controller.plugins[info.pluginId]?.setNotResponding(false)
        }
        frozenExecutions.clear()
        executingPlugins.clear()
        if (markerWritten) {
            clearMarkerFile()
        }
    }

    fun onPluginExecutionStarted(pluginId: String?) {
        if (pluginId == null) {
            return
        }
        val thread = Thread.currentThread()
        val info = ExecutionInfo(pluginId)
        executingPlugins[thread] = info
        idleClearFutureRef.getAndSet(null)?.cancel(false)

        val previousFrozenExecution = frozenExecutions.remove(thread)
        if (previousFrozenExecution != null) {
            if (previousFrozenExecution.pluginId == pluginId) {
                frozenExecutions[thread] = info
            } else if (frozenExecutions.values.none { it.pluginId == previousFrozenExecution.pluginId }) {
                controller.plugins[previousFrozenExecution.pluginId]?.setNotResponding(false)
                NotificationCenter.getGlobalInstance()
                    .postNotificationNameOnUIThread(NotificationCenter.pluginIsNotResponding)
            }
        }
        markerScheduledChecks.remove(thread)?.cancel(false)
        scheduledChecks.remove(thread)?.cancel(false)
        val currentScheduler = scheduler ?: return
        try {
            markerScheduledChecks[thread] = currentScheduler.schedule({
                if (executingPlugins[thread] === info) {
                    writeMarkerFile(pluginId)
                }
            }, MARKER_AFTER_MS, TimeUnit.MILLISECONDS)

            scheduledChecks[thread] = currentScheduler.schedule({
                try {
                    var stateChanged = false
                    executingPlugins.computeIfPresent(thread) { _, currentInfo ->
                        if (currentInfo === info) {
                            frozenExecutions[thread] = info
                            val plugin = controller.plugins[pluginId]
                            if (plugin != null && !plugin.isNotResponding()) {
                                plugin.setNotResponding(true)
                                stateChanged = true
                            }
                        }
                        currentInfo
                    }
                    if (stateChanged) {
                        NotificationCenter.getGlobalInstance()
                            .postNotificationNameOnUIThread(NotificationCenter.pluginIsNotResponding)
                    }
                } catch (e: Exception) {
                    FileLog.e(e)
                }
            }, NOT_RESPONDING_AFTER_MS, TimeUnit.MILLISECONDS)
        } catch (_: RejectedExecutionException) {
            markerScheduledChecks.remove(thread)?.cancel(false)
            scheduledChecks.remove(thread)?.cancel(false)
            executingPlugins.remove(thread, info)
        }
    }

    fun onPluginExecutionFinished(pluginId: String) {
        val thread = Thread.currentThread()
        val info = executingPlugins[thread]
        if (info != null && info.pluginId == pluginId && executingPlugins.remove(thread, info)) {
            markerScheduledChecks.remove(thread)?.cancel(false)
            scheduledChecks.remove(thread)?.cancel(false)

            val frozenExecution = frozenExecutions.remove(thread)
            if (frozenExecution != null && frozenExecutions.values.none { it.pluginId == frozenExecution.pluginId }) {
                controller.plugins[frozenExecution.pluginId]?.setNotResponding(false)
                NotificationCenter.getGlobalInstance()
                    .postNotificationNameOnUIThread(NotificationCenter.pluginIsNotResponding)
            }

            if (markerWritten && executingPlugins.isEmpty()) {
                scheduleIdleMarkerClear()
            }
        }
    }

    private fun scheduleIdleMarkerClear() {
        val currentScheduler = scheduler ?: return
        val newFuture = try {
            currentScheduler.schedule({
                if (executingPlugins.isEmpty() && markerWritten) {
                    clearMarkerFile()
                }
            }, IDLE_CLEAR_DELAY_MS, TimeUnit.MILLISECONDS)
        } catch (_: RejectedExecutionException) {
            return
        }
        val previous = idleClearFutureRef.getAndSet(newFuture)
        previous?.cancel(false)
    }

    private fun writeMarkerFile(pluginId: String) {
        try {
            val file = watchdogFile
            val parent = file.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            val bytes = pluginId.toByteArray(StandardCharsets.UTF_8)
            synchronized(markerFileLock) {
                // Intentionally no fsync/fd.sync() to keep the watchdog lightweight.
                RandomAccessFile(file, "rw").use { raf ->
                    raf.setLength(0L)
                    raf.write(bytes)
                }
                markerWritten = true
                if (executingPlugins.isEmpty()) {
                    scheduleIdleMarkerClear()
                }
            }
        } catch (e: Exception) {
            FileLog.e("Failed to write plugins watchdog marker", e)
        }
    }

    private fun clearMarkerFile() {
        try {
            synchronized(markerFileLock) {
                val file = watchdogFile
                if (file.exists()) {
                    file.delete()
                }
                markerWritten = false
            }
        } catch (e: Exception) {
            FileLog.e("Failed to clear plugins watchdog marker", e)
        }
    }

    fun forceDisablePlugin(pluginId: String, activity: Activity?) {
        disablePluginPref(pluginId)
        restartApp(activity)
    }

    fun forceDeletePlugin(pluginId: String, activity: Activity?) {
        disablePluginPref(pluginId)
        PluginsController.setPluginPinned(pluginId, false)
        controller.cleanupPlugin(pluginId)
        try {
            PipController.uninstallDependencies(pluginId)
        } catch (e: Exception) {
            FileLog.e("Failed to uninstall dependencies for frozen plugin $pluginId", e)
        }
        controller.clearPluginSettingsPreferences(pluginId, true)
        File(controller.pluginsDir, "$pluginId.py").delete()
        controller.plugins.remove(pluginId)
        controller.notifyPluginsChanged()
        restartApp(activity)
    }

    private fun disablePluginPref(pluginId: String) {
        controller.preferences.edit {
            putBoolean(PluginsController.PREF_PLUGIN_ENABLED_KEY_PREFIX + pluginId, false)
            remove(PREF_STRIKE_KEY_PREFIX + pluginId)
        }
    }

    private fun restartApp(activity: Activity?) {
        AndroidUtilities.runOnUIThread({
            if (activity != null) {
                val pm: PackageManager = activity.packageManager
                val intent: Intent? = pm.getLaunchIntentForPackage(activity.packageName)
                activity.finishAffinity()
                if (intent != null) {
                    activity.startActivity(intent)
                }
            }
            exitProcess(0)
        }, 200)
    }

    companion object {
        const val WATCHDOG_FILENAME = ".watchdog"
        const val MARKER_AFTER_MS = 1000L
        const val IDLE_CLEAR_DELAY_MS = 2000L
        const val CRASH_STRIKES_BEFORE_DISABLE = 2

        private const val NOT_RESPONDING_AFTER_MS = 5000L
        private const val PREF_STRIKE_KEY_PREFIX = "watchdog_strikes_"
        private const val MAX_MARKER_BYTES = 1024L

        @JvmStatic
        fun showNotRespondingAlert(plugin: Plugin) {
            val fragment = LaunchActivity.getSafeLastFragment() ?: return
            val activity = fragment.parentActivity
            val builder = AlertDialog.Builder(activity, fragment.resourceProvider)
                .setTitle(
                    LocaleController.formatString(
                        R.string.PluginIsNotRespondingAlert,
                        plugin.getName()
                    )
                )
                .setItems(
                    arrayOf(
                        LocaleController.getString(R.string.WaitMore),
                        LocaleController.getString(R.string.Disable),
                        LocaleController.getString(R.string.Delete)
                    ),
                    intArrayOf(
                        R.drawable.msg_recent,
                        R.drawable.msg_block,
                        R.drawable.msg_delete
                    )
                ) { _, which ->
                    if (which == 1) {
                        PluginsController.getInstance().watchdog.forceDisablePlugin(
                            plugin.getId(),
                            activity
                        )
                    } else if (which == 2) {
                        PluginsController.getInstance().watchdog.forceDeletePlugin(
                            plugin.getId(),
                            activity
                        )
                    }
                }

            val dialog = builder.create()
            dialog.show()
            dialog.setItemColor(
                dialog.itemsCount - 1,
                Theme.getColor(Theme.key_text_RedBold),
                Theme.getColor(Theme.key_text_RedRegular)
            )
        }
    }
}