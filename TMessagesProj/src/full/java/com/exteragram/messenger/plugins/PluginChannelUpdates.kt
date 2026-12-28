/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.plugins

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.exteragram.messenger.plugins.updates.TelegramUpdateSource
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.DialogObject
import org.telegram.messenger.FileLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

object PluginChannelUpdates {

    private const val PREFS_NAME = "plugin_channel_updates"
    private const val KEY_SOURCES = "sources_json"
    private const val KEY_AVAILABLE = "available_updates_json"

    const val HISTORY_LIMIT = 40
    const val MAX_FILE_BYTES = 16L * 1024L * 1024L
    const val AUTO_CHECK_THROTTLE_MS = 6L * 60L * 60L * 1000L

    data class PluginSource(
        val pluginId: String,
        val dialogId: Long,
        val messageId: Int,
        val fileName: String,
        val account: Int,
        val lastCheckedAt: Long,
        val version: String
    )

    data class AvailableUpdate(
        val pluginId: String,
        val dialogId: Long,
        val messageId: Int,
        val fileName: String,
        val account: Int,
        val fileSize: Long,
        val date: Int,
        val currentVersion: String
    )

    data class CheckSummary(
        val checkedCount: Int,
        val updates: List<AvailableUpdate>,
        val skippedByThrottle: Boolean,
        val totalSources: Int
    )

    private val sourcesCache = ConcurrentHashMap<String, PluginSource>()
    private val availableUpdates = ConcurrentHashMap<String, AvailableUpdate>()
    private val cachedMessages = ConcurrentHashMap<String, TLRPC.Message>()
    private val loaded = AtomicBoolean(false)
    private val checking = AtomicBoolean(false)
    private val activeDownloads = ConcurrentHashMap<String, TelegramUpdateSource.Download>()

    private fun prefs(): SharedPreferences =
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun ensureLoaded() {
        if (!loaded.compareAndSet(false, true)) {
            return
        }
        try {
            val sp = prefs()
            sp.getString(KEY_SOURCES, null)?.let { raw ->
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pluginId = obj.optString("pluginId")
                    if (pluginId.isEmpty()) continue
                    sourcesCache[pluginId] = PluginSource(
                        pluginId = pluginId,
                        dialogId = obj.optLong("dialogId"),
                        messageId = obj.optInt("messageId"),
                        fileName = obj.optString("fileName"),
                        account = obj.optInt("account", UserConfig.selectedAccount),
                        lastCheckedAt = obj.optLong("lastCheckedAt", 0L),
                        version = obj.optString("version")
                    )
                }
            }
            sp.getString(KEY_AVAILABLE, null)?.let { raw ->
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pluginId = obj.optString("pluginId")
                    if (pluginId.isEmpty()) continue
                    availableUpdates[pluginId] = AvailableUpdate(
                        pluginId = pluginId,
                        dialogId = obj.optLong("dialogId"),
                        messageId = obj.optInt("messageId"),
                        fileName = obj.optString("fileName"),
                        account = obj.optInt("account", UserConfig.selectedAccount),
                        fileSize = obj.optLong("fileSize", 0L),
                        date = obj.optInt("date", 0),
                        currentVersion = obj.optString("currentVersion")
                    )
                }
            }
        } catch (e: Exception) {
            FileLog.e("Failed to load plugin channel update metadata", e)
        }
    }

    private fun persistSources() {
        try {
            val arr = JSONArray()
            for (src in sourcesCache.values) {
                arr.put(JSONObject().apply {
                    put("pluginId", src.pluginId)
                    put("dialogId", src.dialogId)
                    put("messageId", src.messageId)
                    put("fileName", src.fileName)
                    put("account", src.account)
                    put("lastCheckedAt", src.lastCheckedAt)
                    put("version", src.version)
                })
            }
            prefs().edit { putString(KEY_SOURCES, arr.toString()) }
        } catch (e: Exception) {
            FileLog.e("Failed to save plugin channel sources", e)
        }
    }

    private fun persistAvailable() {
        try {
            val arr = JSONArray()
            for (upd in availableUpdates.values) {
                arr.put(JSONObject().apply {
                    put("pluginId", upd.pluginId)
                    put("dialogId", upd.dialogId)
                    put("messageId", upd.messageId)
                    put("fileName", upd.fileName)
                    put("account", upd.account)
                    put("fileSize", upd.fileSize)
                    put("date", upd.date)
                    put("currentVersion", upd.currentVersion)
                })
            }
            prefs().edit { putString(KEY_AVAILABLE, arr.toString()) }
        } catch (e: Exception) {
            FileLog.e("Failed to save available plugin channel updates", e)
        }
    }

    @JvmStatic
    fun isPluginFileName(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return false
        val lower = fileName.lowercase(Locale.ROOT)
        return lower.endsWith(PluginsConstants.PLUGINS_EXT) || lower.endsWith(".py")
    }

    @JvmStatic
    fun recordPluginSource(pluginId: String?, version: String?, messageObject: MessageObject?) {
        if (pluginId.isNullOrEmpty() || messageObject == null) {
            return
        }
        val dialogId = messageObject.dialogId
        val messageId = messageObject.id
        if (!DialogObject.isChatDialog(dialogId) || messageId <= 0) {
            return
        }
        val doc = messageObject.document
        val fileName = doc?.let { FileLoader.getDocumentFileName(it) }
            ?.takeIf { it.isNotBlank() }
            ?: messageObject.documentName
        if (!isPluginFileName(fileName)) {
            return
        }
        ensureLoaded()
        val source = PluginSource(
            pluginId = pluginId,
            dialogId = dialogId,
            messageId = messageId,
            fileName = fileName!!,
            account = messageObject.currentAccount,
            lastCheckedAt = System.currentTimeMillis(),
            version = version.orEmpty()
        )
        sourcesCache[pluginId] = source
        val existingUpdate = availableUpdates[pluginId]
        if (existingUpdate != null && existingUpdate.messageId <= messageId) {
            availableUpdates.remove(pluginId)
            cachedMessages.remove(pluginId)
            persistAvailable()
        }
        persistSources()
    }

    @JvmStatic
    fun removePlugin(pluginId: String?) {
        if (pluginId.isNullOrEmpty()) return
        ensureLoaded()
        var changedSources = false
        var changedUpdates = false
        if (sourcesCache.remove(pluginId) != null) changedSources = true
        if (availableUpdates.remove(pluginId) != null) changedUpdates = true
        cachedMessages.remove(pluginId)
        if (changedSources) persistSources()
        if (changedUpdates) persistAvailable()
    }

    @JvmStatic
    fun getSourceCount(): Int {
        ensureLoaded()
        return sourcesCache.size
    }

    @JvmStatic
    fun getAvailableUpdates(): List<AvailableUpdate> {
        ensureLoaded()
        return availableUpdates.values.sortedByDescending { it.date }
    }

    @JvmStatic
    fun isChecking(): Boolean = checking.get()

    @JvmStatic
    fun checkForUpdates(force: Boolean, onComplete: ((CheckSummary) -> Unit)? = null) {
        ensureLoaded()
        val installedIds = PluginsController.getInstance().plugins.keys
        val allSources = if (installedIds.isNotEmpty()) {
            sourcesCache.values.filter { it.pluginId in installedIds }
        } else {
            sourcesCache.values.toList()
        }

        if (allSources.isEmpty()) {
            onComplete?.invoke(CheckSummary(0, emptyList(), skippedByThrottle = false, totalSources = 0))
            return
        }

        val now = System.currentTimeMillis()
        val toCheck = if (force) {
            allSources
        } else {
            allSources.filter { now - it.lastCheckedAt >= AUTO_CHECK_THROTTLE_MS }
        }

        if (toCheck.isEmpty()) {
            onComplete?.invoke(
                CheckSummary(
                    checkedCount = 0,
                    updates = getAvailableUpdates(),
                    skippedByThrottle = true,
                    totalSources = allSources.size
                )
            )
            return
        }

        if (!checking.compareAndSet(false, true)) {
            onComplete?.invoke(
                CheckSummary(
                    checkedCount = 0,
                    updates = getAvailableUpdates(),
                    skippedByThrottle = false,
                    totalSources = allSources.size
                )
            )
            return
        }

        val remaining = AtomicInteger(toCheck.size)
        val finishedSources = AtomicInteger(0)

        fun markOneDone() {
            finishedSources.incrementAndGet()
            if (remaining.decrementAndGet() == 0) {
                persistSources()
                persistAvailable()
                checking.set(false)
                val summary = CheckSummary(
                    checkedCount = finishedSources.get(),
                    updates = getAvailableUpdates(),
                    skippedByThrottle = false,
                    totalSources = allSources.size
                )
                AndroidUtilities.runOnUIThread {
                    onComplete?.invoke(summary)
                }
            }
        }

        for (source in toCheck) {
            val peer = try {
                MessagesController.getInstance(source.account).getInputPeer(source.dialogId)
            } catch (e: Exception) {
                FileLog.e("Failed to resolve peer for plugin update ${source.pluginId}", e)
                null
            }
            if (peer == null || peer is TLRPC.TL_inputPeerEmpty) {
                markOneDone()
                continue
            }

            val req = TLRPC.TL_messages_getHistory().apply {
                this.peer = peer
                this.limit = HISTORY_LIMIT
                this.offset_id = 0
                this.min_id = source.messageId
            }

            ConnectionsManager.getInstance(source.account).sendRequest(req) { response, error ->
                try {
                    val checkedTime = System.currentTimeMillis()
                    sourcesCache[source.pluginId]?.let { current ->
                        sourcesCache[source.pluginId] = current.copy(lastCheckedAt = checkedTime)
                    }
                    if (error == null && response is TLRPC.messages_Messages) {
                        val match = findBestUpdateMessage(source, response.messages)
                        if (match != null) {
                            val (msg, doc, fileName) = match
                            val update = AvailableUpdate(
                                pluginId = source.pluginId,
                                dialogId = source.dialogId,
                                messageId = msg.id,
                                fileName = fileName,
                                account = source.account,
                                fileSize = doc.size,
                                date = msg.date,
                                currentVersion = source.version
                            )
                            availableUpdates[source.pluginId] = update
                            cachedMessages[source.pluginId] = msg
                        }
                    } else if (error != null) {
                        FileLog.w("PluginChannelUpdates failed for ${source.pluginId}: ${error.text}")
                    }
                } catch (e: Exception) {
                    FileLog.e("Failed to process history for plugin ${source.pluginId}", e)
                } finally {
                    markOneDone()
                }
            }
        }
    }

    private fun findBestUpdateMessage(
        source: PluginSource,
        messages: List<TLRPC.Message>
    ): Triple<TLRPC.Message, TLRPC.Document, String>? {
        val targetNameLower = source.fileName.lowercase(Locale.ROOT)
        val pluginIdLower = source.pluginId.lowercase(Locale.ROOT)

        var exactMatch: Triple<TLRPC.Message, TLRPC.Document, String>? = null
        var idMatch: Triple<TLRPC.Message, TLRPC.Document, String>? = null

        for (msg in messages) {
            if (msg !is TLRPC.TL_message || msg.id <= source.messageId) continue
            val media = msg.media
            if (media !is TLRPC.TL_messageMediaDocument) continue
            val doc = media.document ?: continue
            if (doc.size <= 0L || doc.size > MAX_FILE_BYTES) continue
            val fileName = FileLoader.getDocumentFileName(doc)
            if (!isPluginFileName(fileName)) continue

            val fileNameLower = fileName.lowercase(Locale.ROOT)
            val stem = fileNameLower.substringBeforeLast('.')
            if (fileNameLower == targetNameLower) {
                if (exactMatch == null || msg.id > exactMatch.first.id) {
                    exactMatch = Triple(msg, doc, fileName)
                }
            } else if (
                pluginIdLower.isNotEmpty() && (
                    stem == pluginIdLower ||
                        stem.startsWith("${pluginIdLower}_") ||
                        stem.startsWith("${pluginIdLower}-") ||
                        stem.startsWith("${pluginIdLower}.")
                    )
            ) {
                if (idMatch == null || msg.id > idMatch.first.id) {
                    idMatch = Triple(msg, doc, fileName)
                }
            }
        }

        return exactMatch ?: idMatch
    }

    @JvmStatic
    fun showUpdatesDialog(fragment: BaseFragment, updates: List<AvailableUpdate>) {
        val activity = fragment.parentActivity ?: return
        if (fragment.isFinished || activity.isFinishing || activity.isDestroyed || updates.isEmpty()) {
            return
        }
        val items = updates.map { upd ->
            val pluginName = PluginsController.getInstance().plugins[upd.pluginId]?.getName() ?: upd.pluginId
            val sizeKb = (upd.fileSize / 1024L).coerceAtLeast(1L)
            "$pluginName — ${upd.fileName} ($sizeKb KB)"
        }.toTypedArray()

        AlertDialog.Builder(activity, fragment.resourceProvider)
            .setTitle("Доступны обновления плагинов")
            .setItems(items) { _, which ->
                val selected = updates.getOrNull(which) ?: return@setItems
                promptInstallUpdate(fragment, selected)
            }
            .setNegativeButton(LocaleController.getString(R.string.Close), null)
            .show()
    }

    @JvmStatic
    fun promptInstallUpdate(fragment: BaseFragment, update: AvailableUpdate) {
        val fragmentRef = WeakReference(fragment)
        val cached = cachedMessages[update.pluginId]?.takeIf { it.id == update.messageId }
        if (cached != null) {
            downloadAndShowInstallDialog(fragmentRef, update, cached)
            return
        }

        val peer = try {
            MessagesController.getInstance(update.account).getInputPeer(update.dialogId)
        } catch (_: Exception) {
            null
        }
        if (peer == null || peer is TLRPC.TL_inputPeerEmpty) {
            return
        }

        val req = TLRPC.TL_messages_getHistory().apply {
            this.peer = peer
            this.offset_id = update.messageId + 1
            this.limit = 1
        }
        ConnectionsManager.getInstance(update.account).sendRequest(req) { response, _ ->
            val msg = (response as? TLRPC.messages_Messages)?.messages
                ?.firstOrNull { it is TLRPC.TL_message && it.id == update.messageId }
            if (msg != null) {
                cachedMessages[update.pluginId] = msg
                AndroidUtilities.runOnUIThread {
                    downloadAndShowInstallDialog(fragmentRef, update, msg)
                }
            }
        }
    }

    private fun downloadAndShowInstallDialog(
        fragmentRef: WeakReference<BaseFragment>,
        update: AvailableUpdate,
        message: TLRPC.Message
    ) {
        val doc = (message.media as? TLRPC.TL_messageMediaDocument)?.document ?: return
        if (doc.size <= 0L || doc.size > MAX_FILE_BYTES) return

        val frag = fragmentRef.get()
        if (frag != null && !frag.isFinished) {
            BulletinFactory.of(frag)
                .createSimpleBulletin(R.raw.ic_download, "Загрузка ${update.fileName}...")
                .show()
        }

        val download = TelegramUpdateSource.Download()
        if (activeDownloads.putIfAbsent(update.pluginId, download) != null) {
            return
        }
        try {
            download.start(update.account, message, doc) { downloaded ->
                activeDownloads.remove(update.pluginId, download)
                AndroidUtilities.runOnUIThread {
                    val targetFragment = fragmentRef.get() ?: return@runOnUIThread
                    val activity = targetFragment.parentActivity ?: return@runOnUIThread
                    if (targetFragment.isFinished || activity.isFinishing || activity.isDestroyed) {
                        return@runOnUIThread
                    }
                    if (downloaded == null || !downloaded.isFile) {
                        BulletinFactory.of(targetFragment)
                            .createSimpleBulletin(R.raw.error, "Не удалось загрузить обновление")
                            .show()
                        return@runOnUIThread
                    }
                    val messageObject = MessageObject(update.account, message, false, true)
                    PluginsController.getInstance().showInstallDialog(
                        targetFragment,
                        messageObject,
                        downloaded.absolutePath
                    )
                }
            }
        } catch (t: Throwable) {
            activeDownloads.remove(update.pluginId, download)
            FileLog.e("Failed to start plugin update download for ${update.pluginId}", t)
        }
    }
}
