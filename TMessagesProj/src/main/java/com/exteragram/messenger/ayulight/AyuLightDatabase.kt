package com.exteragram.messenger.ayulight

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.DialogObject
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.NativeByteBuffer
import org.telegram.tgnet.TLRPC
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class AyuEditHistoryEntry(
    val id: Long,
    val dialogId: Long,
    val mid: Int,
    val editDate: Int,
    val text: String,
    val mediaInfo: String?
)

data class AyuDbStats(
    val deletedCount: Int,
    val editHistoryCount: Int,
    val sizeBytes: Long
)

data class AyuImportPreview(
    val formatLabel: String,
    val deletedCount: Int,
    val editHistoryCount: Int,
    val accountIds: List<Long>,
    val currentAccountDeletedCount: Int,
    val currentAccountEditCount: Int,
)

data class AyuImportResult(
    val formatLabel: String,
    val importedDeleted: Int,
    val importedEdits: Int,
    val skippedDuplicates: Int,
)

class AyuLightDatabase private constructor(private val currentAccount: Int) :
    SQLiteOpenHelper(
        ApplicationLoader.applicationContext,
        "ayulight_history_$currentAccount.db",
        null,
        DB_VERSION
    ) {

    private val cacheLock = Any()
    private val deletedByDialog = android.util.LongSparseArray<android.util.SparseBooleanArray>()
    private val editCountByDialog = android.util.LongSparseArray<android.util.SparseIntArray>()
    private var insertsSincePrune = 0
    private var clearGeneration = 0
    private var cacheMutationGen = 0L
    private val rebuildScheduled = java.util.concurrent.atomic.AtomicBoolean(false)

    @Volatile
    private var cacheLoaded = false

    init {
        sharedExecutor.execute { preloadCaches() }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        runCatching { db.enableWriteAheadLogging() }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS deleted_messages (
                dialog_id INTEGER NOT NULL,
                mid INTEGER NOT NULL,
                deleted_at INTEGER NOT NULL,
                PRIMARY KEY (dialog_id, mid)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_deleted_at ON deleted_messages(deleted_at)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS edit_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                dialog_id INTEGER NOT NULL,
                mid INTEGER NOT NULL,
                edit_date INTEGER NOT NULL,
                text TEXT,
                media_info TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_edit_history_msg ON edit_history(dialog_id, mid)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_edit_date ON edit_history(edit_date)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_deleted_at ON deleted_messages(deleted_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_edit_date ON edit_history(edit_date)")
    }

    private fun getOrCreateDeletedLocked(dialogId: Long): android.util.SparseBooleanArray {
        var set = deletedByDialog.get(dialogId)
        if (set == null) {
            set = android.util.SparseBooleanArray()
            deletedByDialog.put(dialogId, set)
        }
        return set
    }

    private fun getOrCreateEditLocked(dialogId: Long): android.util.SparseIntArray {
        var map = editCountByDialog.get(dialogId)
        if (map == null) {
            map = android.util.SparseIntArray()
            editCountByDialog.put(dialogId, map)
        }
        return map
    }

    private fun preloadCaches() {
        try {
            val genAtStart = synchronized(cacheLock) { clearGeneration }
            val db = writableDatabase
            var deletedCount = 0
            var editCount = 0
            db.rawQuery("SELECT COUNT(*) FROM deleted_messages", null).use { c ->
                if (c.moveToFirst()) deletedCount = c.getInt(0)
            }
            db.rawQuery("SELECT COUNT(*) FROM edit_history", null).use { c ->
                if (c.moveToFirst()) editCount = c.getInt(0)
            }
            val retentionDays = AyuLightConfig.historyRetentionDays
            if (deletedCount > 25000 || editCount > 25000 || retentionDays > 0) {
                db.beginTransaction()
                try {
                    if (deletedCount > 25000) {
                        db.execSQL(
                            "DELETE FROM deleted_messages WHERE rowid NOT IN (" +
                                "SELECT rowid FROM deleted_messages ORDER BY deleted_at DESC LIMIT 25000)"
                        )
                    }
                    if (editCount > 25000) {
                        db.execSQL(
                            "DELETE FROM edit_history WHERE id <= IFNULL((" +
                                "SELECT id FROM edit_history ORDER BY id DESC LIMIT 1 OFFSET 25000), -1)"
                        )
                    }
                    if (retentionDays > 0) {
                        val cutoffSec = (System.currentTimeMillis() / 1000L) - retentionDays * 86400L
                        db.execSQL("DELETE FROM deleted_messages WHERE deleted_at < ?", arrayOf(cutoffSec))
                        db.execSQL("DELETE FROM edit_history WHERE edit_date < ?", arrayOf(cutoffSec))
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            enforceMaxDbSizeLocked(db)
            val localDeleted = android.util.LongSparseArray<android.util.SparseBooleanArray>()
            var loadedDeletedAny = false
            db.rawQuery("SELECT dialog_id, mid FROM deleted_messages", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val did = cursor.getLong(0)
                    val mid = cursor.getInt(1)
                    var set = localDeleted.get(did)
                    if (set == null) {
                        set = android.util.SparseBooleanArray()
                        localDeleted.put(did, set)
                    }
                    set.put(mid, true)
                    loadedDeletedAny = true
                }
            }
            val localEdits = android.util.LongSparseArray<android.util.SparseIntArray>()
            var loadedEditsAny = false
            db.rawQuery("SELECT dialog_id, mid, COUNT(*) FROM edit_history GROUP BY dialog_id, mid", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val did = cursor.getLong(0)
                    val mid = cursor.getInt(1)
                    val cnt = cursor.getInt(2)
                    var map = localEdits.get(did)
                    if (map == null) {
                        map = android.util.SparseIntArray()
                        localEdits.put(did, map)
                    }
                    map.put(mid, cnt)
                    loadedEditsAny = true
                }
            }
            var merged = false
            synchronized(cacheLock) {
                if (clearGeneration == genAtStart) {
                    for (i in 0 until localDeleted.size()) {
                        val did = localDeleted.keyAt(i)
                        val src = localDeleted.valueAt(i)
                        val dst = getOrCreateDeletedLocked(did)
                        for (j in 0 until src.size()) {
                            dst.put(src.keyAt(j), true)
                        }
                    }
                    for (i in 0 until localEdits.size()) {
                        val did = localEdits.keyAt(i)
                        val src = localEdits.valueAt(i)
                        val dst = getOrCreateEditLocked(did)
                        for (j in 0 until src.size()) {
                            val mid = src.keyAt(j)
                            dst.put(mid, dst.get(mid) + src.valueAt(j))
                        }
                    }
                    merged = true
                }
                cacheLoaded = true
            }
            if (merged && (loadedDeletedAny || loadedEditsAny)) {
                AndroidUtilities.runOnUIThread {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED)
                }
            }
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    fun isDeleted(dialogId: Long, mid: Int): Boolean {
        if (mid <= 0) return false
        synchronized(cacheLock) {
            return deletedByDialog.get(dialogId)?.get(mid) == true
        }
    }

    fun hasEditHistory(dialogId: Long, mid: Int): Boolean {
        if (mid <= 0) return false
        synchronized(cacheLock) {
            return (editCountByDialog.get(dialogId)?.get(mid) ?: 0) > 0
        }
    }

    fun getEditHistoryCount(dialogId: Long, mid: Int): Int {
        if (mid <= 0) return 0
        synchronized(cacheLock) {
            return editCountByDialog.get(dialogId)?.get(mid) ?: 0
        }
    }

    fun markDeleted(dialogId: Long, mids: List<Int>) {
        if (mids.isEmpty()) return
        val safeMids = ArrayList<Int>(mids.size)
        synchronized(cacheLock) {
            val set = getOrCreateDeletedLocked(dialogId)
            for (mid in mids) {
                if (mid > 0) {
                    safeMids.add(mid)
                    set.put(mid, true)
                }
            }
            if (safeMids.isNotEmpty()) cacheMutationGen++
        }
        if (safeMids.isEmpty()) return
        val now = (System.currentTimeMillis() / 1000L).toInt()
        sharedExecutor.execute {
            try {
                val db = writableDatabase
                db.beginTransaction()
                try {
                    val values = ContentValues(3)
                    for (mid in safeMids) {
                        values.clear()
                        values.put("dialog_id", dialogId)
                        values.put("mid", mid)
                        values.put("deleted_at", now)
                        db.insertWithOnConflict("deleted_messages", null, values, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                maybePruneLocked(db, safeMids.size)
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
    }

    fun markDeletedBatch(byDialog: Map<Long, List<Int>>) {
        if (byDialog.isEmpty()) return
        val snapshot = ArrayList<Pair<Long, List<Int>>>(byDialog.size)
        synchronized(cacheLock) {
            for ((dialogId, mids) in byDialog) {
                if (mids.isEmpty()) continue
                val set = getOrCreateDeletedLocked(dialogId)
                val safeMids = ArrayList<Int>(mids.size)
                for (mid in mids) {
                    if (mid > 0) {
                        safeMids.add(mid)
                        set.put(mid, true)
                    }
                }
                if (safeMids.isNotEmpty()) {
                    snapshot.add(dialogId to safeMids)
                }
            }
            if (snapshot.isNotEmpty()) cacheMutationGen++
        }
        if (snapshot.isEmpty()) return
        val now = (System.currentTimeMillis() / 1000L).toInt()
        sharedExecutor.execute {
            try {
                val db = writableDatabase
                var insertedCount = 0
                db.beginTransaction()
                try {
                    val values = ContentValues(3)
                    for ((dialogId, mids) in snapshot) {
                        for (mid in mids) {
                            values.clear()
                            values.put("dialog_id", dialogId)
                            values.put("mid", mid)
                            values.put("deleted_at", now)
                            db.insertWithOnConflict("deleted_messages", null, values, SQLiteDatabase.CONFLICT_IGNORE)
                            insertedCount++
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                maybePruneLocked(db, insertedCount)
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
    }

    fun recordEditsFromStorageSync(dialogId: Long, newMessages: List<TLRPC.Message>?) {
        if (!AyuLightConfig.saveEditHistory || newMessages.isNullOrEmpty()) return
        try {
            val storage = MessagesStorage.getInstance(currentAccount)
            val sqliteDb = storage.database ?: return
            val selfUserId = UserConfig.getInstance(currentAccount).clientUserId
            val pendingInserts = ArrayList<ContentValues>()
            val editedMids = ArrayList<Int>()

            val oldMessagesByMid = HashMap<Int, TLRPC.Message>(newMessages.size)
            val validMids = newMessages.asSequence().map { it.id }.filter { it > 0 }.distinct().toList()
            if (validMids.isEmpty()) return

            for (chunk in validMids.chunked(100)) {
                val placeholders = chunk.joinToString(",") { "?" }
                val args = Array<Any>(chunk.size + 1) { idx ->
                    if (idx == 0) dialogId else chunk[idx - 1]
                }
                val cursor = sqliteDb.queryFinalized(
                    "SELECT mid, data FROM messages_v2 WHERE uid = ? AND mid IN ($placeholders)",
                    *args
                )
                try {
                    while (cursor.next()) {
                        val mid = cursor.intValue(0)
                        val data: NativeByteBuffer? = cursor.byteBufferValue(1)
                        if (data != null) {
                            val msg = try {
                                TLRPC.Message.TLdeserialize(data, data.readInt32(false), false)?.also {
                                    it.readAttachPath(data, selfUserId)
                                }
                            } catch (t: Throwable) {
                                FileLog.e(t)
                                null
                            } finally {
                                data.reuse()
                            }
                            if (msg != null) {
                                oldMessagesByMid[mid] = msg
                            }
                        }
                    }
                } finally {
                    cursor.dispose()
                }
            }

            for (newMessage in newMessages) {
                if (newMessage.id <= 0) continue
                val oldMessage = oldMessagesByMid[newMessage.id] ?: continue

                val oldText = oldMessage.message ?: ""
                val newText = newMessage.message ?: ""
                val oldMediaDesc = describeMedia(oldMessage.media)
                val newMediaDesc = describeMedia(newMessage.media)
                if (oldText == newText && oldMediaDesc == newMediaDesc && !entitiesChanged(oldMessage.entities, newMessage.entities)) {
                    continue
                }

                val editDate = if (oldMessage.edit_date > 0) oldMessage.edit_date else oldMessage.date
                editedMids.add(newMessage.id)

                pendingInserts.add(ContentValues(5).apply {
                    put("dialog_id", dialogId)
                    put("mid", newMessage.id)
                    put("edit_date", editDate)
                    put("text", oldText)
                    put("media_info", oldMediaDesc)
                })
                oldMessagesByMid[newMessage.id] = newMessage
            }

            if (editedMids.isNotEmpty()) {
                synchronized(cacheLock) {
                    val editMap = getOrCreateEditLocked(dialogId)
                    for (mid in editedMids) {
                        editMap.put(mid, editMap.get(mid) + 1)
                    }
                    cacheMutationGen++
                }
                AndroidUtilities.runOnUIThread {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED)
                }
            }

            if (pendingInserts.isEmpty()) return
            sharedExecutor.execute {
                try {
                    val db = writableDatabase
                    db.beginTransaction()
                    try {
                        for (values in pendingInserts) {
                            db.insert("edit_history", null, values)
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                    maybePruneLocked(db, pendingInserts.size)
                } catch (t: Throwable) {
                    FileLog.e(t)
                }
            }
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    private fun entitiesChanged(
        a: ArrayList<TLRPC.MessageEntity>?,
        b: ArrayList<TLRPC.MessageEntity>?
    ): Boolean {
        val sizeA = a?.size ?: 0
        val sizeB = b?.size ?: 0
        if (sizeA != sizeB) return true
        for (i in 0 until sizeA) {
            val ea = a!![i]
            val eb = b!![i]
            if (ea.javaClass != eb.javaClass || ea.offset != eb.offset || ea.length != eb.length) {
                return true
            }
            if (ea.url != eb.url || ea.language != eb.language) {
                return true
            }
            if (ea is TLRPC.TL_messageEntityCustomEmoji && eb is TLRPC.TL_messageEntityCustomEmoji &&
                ea.document_id != eb.document_id
            ) {
                return true
            }
        }
        return false
    }

    fun getEditHistorySync(dialogId: Long, mid: Int): List<AyuEditHistoryEntry> {
        val result = ArrayList<AyuEditHistoryEntry>()
        try {
            val db = readableDatabase
            db.rawQuery(
                "SELECT id, dialog_id, mid, edit_date, text, media_info FROM edit_history WHERE dialog_id = ? AND mid = ? ORDER BY id DESC LIMIT 50",
                arrayOf(dialogId.toString(), mid.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        AyuEditHistoryEntry(
                            id = cursor.getLong(0),
                            dialogId = cursor.getLong(1),
                            mid = cursor.getInt(2),
                            editDate = cursor.getInt(3),
                            text = cursor.getString(4) ?: "",
                            mediaInfo = cursor.getString(5)
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            FileLog.e(t)
        }
        return result
    }

    fun getStatsSync(): AyuDbStats {
        var deletedCount = 0
        var editCount = 0
        var sizeBytes = 0L
        try {
            val db = readableDatabase
            db.rawQuery("SELECT COUNT(*) FROM deleted_messages", null).use { c ->
                if (c.moveToFirst()) deletedCount = c.getInt(0)
            }
            db.rawQuery("SELECT COUNT(*) FROM edit_history", null).use { c ->
                if (c.moveToFirst()) editCount = c.getInt(0)
            }
            val dbFile: File = ApplicationLoader.applicationContext.getDatabasePath("ayulight_history_$currentAccount.db")
            if (dbFile.exists()) sizeBytes += dbFile.length()
            val walFile = File("${dbFile.path}-wal")
            if (walFile.exists()) sizeBytes += walFile.length()
            val shmFile = File("${dbFile.path}-shm")
            if (shmFile.exists()) sizeBytes += shmFile.length()
        } catch (t: Throwable) {
            FileLog.e(t)
        }
        return AyuDbStats(deletedCount, editCount, sizeBytes)
    }

    private fun maybePruneLocked(db: SQLiteDatabase, delta: Int) {
        insertsSincePrune += delta
        if (insertsSincePrune < 200) return
        insertsSincePrune = 0
        runCatching {
            val genAtStart = synchronized(cacheLock) { clearGeneration }
            val prunedDeleted = ArrayList<Pair<Long, Int>>()
            db.rawQuery(
                "SELECT dialog_id, mid FROM deleted_messages WHERE rowid NOT IN (" +
                    "SELECT rowid FROM deleted_messages ORDER BY deleted_at DESC LIMIT 25000)",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    prunedDeleted.add(cursor.getLong(0) to cursor.getInt(1))
                }
            }

            var editCutoffId = -1L
            db.rawQuery(
                "SELECT IFNULL((SELECT id FROM edit_history ORDER BY id DESC LIMIT 1 OFFSET 25000), -1)",
                null
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    editCutoffId = cursor.getLong(0)
                }
            }
            val prunedEdits = ArrayList<Triple<Long, Int, Int>>()
            if (editCutoffId >= 0L) {
                db.rawQuery(
                    "SELECT dialog_id, mid, COUNT(*) FROM edit_history WHERE id <= ? GROUP BY dialog_id, mid",
                    arrayOf(editCutoffId.toString())
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        prunedEdits.add(Triple(cursor.getLong(0), cursor.getInt(1), cursor.getInt(2)))
                    }
                }
            }

            if (prunedDeleted.isEmpty() && editCutoffId < 0L) {
                pruneRetentionAndSizeLocked(db)
                return@runCatching
            }

            db.beginTransaction()
            try {
                if (prunedDeleted.isNotEmpty()) {
                    db.execSQL(
                        "DELETE FROM deleted_messages WHERE rowid NOT IN (" +
                            "SELECT rowid FROM deleted_messages ORDER BY deleted_at DESC LIMIT 25000)"
                    )
                }
                if (editCutoffId >= 0L) {
                    db.execSQL("DELETE FROM edit_history WHERE id <= ?", arrayOf(editCutoffId))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            synchronized(cacheLock) {
                if (clearGeneration == genAtStart) {
                    for ((dialogId, mid) in prunedDeleted) {
                        val set = deletedByDialog.get(dialogId)
                        if (set != null) {
                            set.delete(mid)
                            if (set.size() == 0) deletedByDialog.remove(dialogId)
                        }
                    }
                    for ((dialogId, mid, dec) in prunedEdits) {
                        val map = editCountByDialog.get(dialogId)
                        if (map != null) {
                            val next = map.get(mid) - dec
                            if (next <= 0) {
                                map.delete(mid)
                            } else {
                                map.put(mid, next)
                            }
                            if (map.size() == 0) editCountByDialog.remove(dialogId)
                        }
                    }
                }
            }
            pruneRetentionAndSizeLocked(db)
        }.onFailure { FileLog.e(it) }
    }

    private fun enforceMaxDbSizeLocked(db: SQLiteDatabase): Boolean {
        val maxMb = AyuLightConfig.historyMaxSizeMb
        if (maxMb <= 0) return false
        val maxBytes = maxMb.toLong() * 1024L * 1024L
        val dbFile = ApplicationLoader.applicationContext.getDatabasePath(databaseName)
        var totalSize = 0L
        if (dbFile.exists()) totalSize += dbFile.length()
        val walFile = File("${dbFile.path}-wal")
        if (walFile.exists()) totalSize += walFile.length()
        if (totalSize <= maxBytes) return false

        var delCount = 0
        var editCount = 0
        db.rawQuery("SELECT COUNT(*) FROM deleted_messages", null).use { c ->
            if (c.moveToFirst()) delCount = c.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*) FROM edit_history", null).use { c ->
            if (c.moveToFirst()) editCount = c.getInt(0)
        }
        if (delCount == 0 && editCount == 0) {
            runCatching {
                checkpointWalTruncate(db)
                db.execSQL("VACUUM")
            }
            return false
        }

        db.beginTransaction()
        try {
            if (delCount > 0) {
                db.execSQL(
                    "DELETE FROM deleted_messages WHERE rowid IN (" +
                        "SELECT rowid FROM deleted_messages ORDER BY deleted_at ASC LIMIT ?)",
                    arrayOf(maxOf(1, delCount / 4))
                )
            }
            if (editCount > 0) {
                db.execSQL(
                    "DELETE FROM edit_history WHERE id IN (" +
                        "SELECT id FROM edit_history ORDER BY id ASC LIMIT ?)",
                    arrayOf(maxOf(1, editCount / 4))
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        runCatching {
            checkpointWalTruncate(db)
            db.execSQL("VACUUM")
        }
        return true
    }

    private fun checkpointWalTruncate(db: SQLiteDatabase): Boolean {
        var busy = 1
        for (attempt in 0 until 5) {
            try {
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { c ->
                    if (c.moveToFirst()) {
                        busy = c.getInt(0)
                    }
                }
            } catch (t: Throwable) {
                FileLog.e("AyuLightDatabase: wal_checkpoint failed", t)
                return false
            }
            if (busy == 0) return true
            if (attempt < 4) {
                try {
                    Thread.sleep(40)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
            }
        }
        return busy == 0
    }

    private fun pruneRetentionAndSizeLocked(db: SQLiteDatabase): Boolean {
        var changed = false
        val retentionDays = AyuLightConfig.historyRetentionDays
        if (retentionDays > 0) {
            val cutoffSec = (System.currentTimeMillis() / 1000L) - retentionDays * 86400L
            db.beginTransaction()
            try {
                val d1 = db.delete("deleted_messages", "deleted_at < ?", arrayOf(cutoffSec.toString()))
                val d2 = db.delete("edit_history", "edit_date < ?", arrayOf(cutoffSec.toString()))
                if (d1 > 0 || d2 > 0) changed = true
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        if (enforceMaxDbSizeLocked(db)) {
            changed = true
        }
        if (changed) {
            rebuildCachesFromDbLocked(db)
        }
        return changed
    }

    private fun rebuildCachesFromDbLocked(db: SQLiteDatabase) {
        val (clearGenBefore, mutGenBefore) = synchronized(cacheLock) {
            clearGeneration to cacheMutationGen
        }
        val localDeleted = android.util.LongSparseArray<android.util.SparseBooleanArray>()
        db.rawQuery("SELECT dialog_id, mid FROM deleted_messages", null).use { cursor ->
            while (cursor.moveToNext()) {
                val did = cursor.getLong(0)
                val mid = cursor.getInt(1)
                var set = localDeleted.get(did)
                if (set == null) {
                    set = android.util.SparseBooleanArray()
                    localDeleted.put(did, set)
                }
                set.put(mid, true)
            }
        }
        val localEdits = android.util.LongSparseArray<android.util.SparseIntArray>()
        db.rawQuery("SELECT dialog_id, mid, COUNT(*) FROM edit_history GROUP BY dialog_id, mid", null).use { cursor ->
            while (cursor.moveToNext()) {
                val did = cursor.getLong(0)
                val mid = cursor.getInt(1)
                val cnt = cursor.getInt(2)
                var map = localEdits.get(did)
                if (map == null) {
                    map = android.util.SparseIntArray()
                    localEdits.put(did, map)
                }
                map.put(mid, cnt)
            }
        }
        var needDeferredRebuild = false
        synchronized(cacheLock) {
            if (clearGeneration != clearGenBefore) {
                return
            }
            if (cacheMutationGen == mutGenBefore) {
                deletedByDialog.clear()
                editCountByDialog.clear()
                for (i in 0 until localDeleted.size()) {
                    deletedByDialog.put(localDeleted.keyAt(i), localDeleted.valueAt(i))
                }
                for (i in 0 until localEdits.size()) {
                    editCountByDialog.put(localEdits.keyAt(i), localEdits.valueAt(i))
                }
                cacheLoaded = true
            } else {
                needDeferredRebuild = true
            }
        }
        if (needDeferredRebuild && rebuildScheduled.compareAndSet(false, true)) {
            sharedExecutor.execute {
                rebuildScheduled.set(false)
                runCatching { rebuildCachesFromDbLocked(writableDatabase) }
            }
        }
    }

    fun applyRetentionPolicyAsync(onDone: Runnable? = null) {
        sharedExecutor.execute {
            try {
                val db = writableDatabase
                val changed = pruneRetentionAndSizeLocked(db)
                if (changed) {
                    checkpointWalTruncate(db)
                }
            } catch (t: Throwable) {
                FileLog.e(t)
            } finally {
                AndroidUtilities.runOnUIThread {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED)
                    onDone?.run()
                }
            }
        }
    }

    fun clearAll(onDone: Runnable? = null) {
        synchronized(cacheLock) {
            clearGeneration++
            cacheMutationGen++
            deletedByDialog.clear()
            editCountByDialog.clear()
        }
        sharedExecutor.execute {
            try {
                val db = writableDatabase
                db.beginTransaction()
                try {
                    db.execSQL("DELETE FROM deleted_messages")
                    db.execSQL("DELETE FROM edit_history")
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                checkpointWalTruncate(db)
            } catch (t: Throwable) {
                FileLog.e(t)
            } finally {
                AndroidUtilities.runOnUIThread {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED)
                    onDone?.run()
                }
            }
        }
    }

    fun exportNativeDbAsync(destFile: File, onDone: (Result<AyuDbStats>) -> Unit) {
        sharedExecutor.execute {
            val result = runCatching {
                val db = writableDatabase
                val srcFile = ApplicationLoader.applicationContext.getDatabasePath("ayulight_history_$currentAccount.db")
                if (!srcFile.exists() || srcFile.length() == 0L) {
                    throw IllegalStateException("База истории ещё не создана")
                }
                val parent = destFile.parentFile ?: ApplicationLoader.applicationContext.cacheDir
                parent.mkdirs()
                val tempFile = File.createTempFile("ayulight_exp_", ".tmp", parent)
                try {
                    var snapshotCreated = false
                    if (Build.VERSION.SDK_INT >= 30) {
                        val escapedPath = tempFile.absolutePath.replace("'", "''")
                        // SQLite VACUUM INTO requires the destination file not to exist yet.
                        if (tempFile.delete()) {
                            runCatching {
                                db.execSQL("VACUUM INTO '$escapedPath'")
                                snapshotCreated = tempFile.exists() && tempFile.length() > 0L
                            }.onFailure {
                                FileLog.e("AyuLightDatabase: VACUUM INTO failed, falling back to checkpoint + copy", it)
                                cleanupSqliteTempFiles(tempFile)
                            }
                        }
                    }
                    if (!snapshotCreated) {
                        if (!checkpointWalTruncate(db)) {
                            throw IllegalStateException("База данных занята, попробуйте ещё раз")
                        }
                        FileInputStream(srcFile).use { input ->
                            FileOutputStream(tempFile).use { output ->
                                input.copyTo(output, bufferSize = 16 * 1024)
                                output.flush()
                            }
                        }
                    }
                    replaceFileAtomically(tempFile, destFile)
                } finally {
                    cleanupSqliteTempFiles(tempFile)
                }
                getStatsSync()
            }.onFailure { FileLog.e("AyuLightDatabase: exportNativeDbAsync failed", it) }

            AndroidUtilities.runOnUIThread { onDone(result) }
        }
    }

    fun exportAyuGramDbAsync(destFile: File, onDone: (Result<AyuDbStats>) -> Unit) {
        sharedExecutor.execute {
            val result = runCatching {
                val selfUserId = UserConfig.getInstance(currentAccount).clientUserId
                val srcDb = readableDatabase

                val deletedRows = ArrayList<ExportDeletedRow>()
                srcDb.rawQuery(
                    "SELECT dialog_id, mid, deleted_at FROM deleted_messages ORDER BY deleted_at ASC",
                    null
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        deletedRows.add(
                            ExportDeletedRow(
                                dialogId = cursor.getLong(0),
                                mid = cursor.getInt(1),
                                deletedAt = cursor.getLong(2),
                            )
                        )
                    }
                }

                val editRows = ArrayList<ExportEditRow>()
                srcDb.rawQuery(
                    "SELECT dialog_id, mid, edit_date, text, media_info FROM edit_history ORDER BY id ASC",
                    null
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        editRows.add(
                            ExportEditRow(
                                dialogId = cursor.getLong(0),
                                mid = cursor.getInt(1),
                                editDate = cursor.getLong(2),
                                text = cursor.getString(3) ?: "",
                                mediaInfo = cursor.getString(4),
                            )
                        )
                    }
                }

                val metaMap = if (deletedRows.isNotEmpty()) {
                    loadMessageMetaFromStorage(deletedRows, selfUserId)
                } else {
                    emptyMap()
                }

                val parent = destFile.parentFile ?: ApplicationLoader.applicationContext.cacheDir
                parent.mkdirs()
                val tempFile = File.createTempFile("ayulight_ayu_", ".tmp", parent)
                var outDb: SQLiteDatabase? = null
                try {
                    outDb = SQLiteDatabase.openOrCreateDatabase(tempFile, null)
                    outDb.execSQL(CREATE_AYUGRAM_DELETED_TABLE_SQL)
                    outDb.execSQL(CREATE_AYUGRAM_EDITED_TABLE_SQL)

                    val values = ContentValues(14)
                    outDb.beginTransaction()
                    try {
                        for (row in deletedRows) {
                            val meta = metaMap[row.dialogId to row.mid]
                            values.clear()
                            values.put("userId", selfUserId)
                            values.put("dialogId", row.dialogId)
                            values.put("groupedId", meta?.groupedId ?: 0L)
                            values.put("peerId", row.dialogId)
                            values.put("fromId", meta?.fromId ?: 0L)
                            values.put("topicId", meta?.topicId ?: 0L)
                            values.put("messageId", row.mid)
                            values.put("date", meta?.date ?: 0)
                            values.put("flags", 0)
                            values.put("editDate", meta?.editDate ?: 0)
                            values.put("views", meta?.views ?: 0)
                            values.put("entityCreateDate", row.deletedAt)
                            values.put("text", meta?.text ?: "")
                            if (meta?.mediaPath != null) {
                                values.put("mediaPath", meta.mediaPath)
                            }
                            outDb.insertOrThrow("DeletedMessage", null, values)
                        }
                        for (row in editRows) {
                            values.clear()
                            values.put("userId", selfUserId)
                            values.put("dialogId", row.dialogId)
                            values.put("groupedId", 0L)
                            values.put("peerId", row.dialogId)
                            values.put("fromId", 0L)
                            values.put("topicId", 0L)
                            values.put("messageId", row.mid)
                            values.put("date", 0)
                            values.put("flags", 0)
                            values.put("editDate", row.editDate)
                            values.put("views", 0)
                            values.put("entityCreateDate", row.editDate)
                            values.put("text", row.text)
                            if (row.mediaInfo != null) {
                                values.put("mediaPath", row.mediaInfo)
                            }
                            outDb.insertOrThrow("EditedMessage", null, values)
                        }
                        outDb.setTransactionSuccessful()
                    } finally {
                        outDb.endTransaction()
                    }
                    outDb.close()
                    outDb = null

                    replaceFileAtomically(tempFile, destFile)
                } finally {
                    runCatching { outDb?.close() }
                    cleanupSqliteTempFiles(tempFile)
                }

                AyuDbStats(
                    deletedCount = deletedRows.size,
                    editHistoryCount = editRows.size,
                    sizeBytes = destFile.length(),
                )
            }.onFailure { FileLog.e("AyuLightDatabase: exportAyuGramDbAsync failed", it) }

            AndroidUtilities.runOnUIThread { onDone(result) }
        }
    }

    fun inspectExternalDbAsync(sourceFile: File, onDone: (Result<AyuImportPreview>) -> Unit) {
        sharedExecutor.execute {
            val result = runCatching {
                val currentUserId = UserConfig.getInstance(currentAccount).clientUserId
                prepareReadableSqliteFile(sourceFile).use { prepared ->
                    val extDb = SQLiteDatabase.openDatabase(
                        prepared.file.path,
                        null,
                        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                    )
                    try {
                        val schema = resolveExternalSchema(extDb)
                        val accountIds = HashSet<Long>()
                        var deletedCount = 0
                        var currentDeletedCount = 0
                        var editCount = 0
                        var currentEditCount = 0

                        schema.deletedTable?.let { tbl ->
                            val qName = quoteIdent(tbl.name)
                            if (tbl.userIdCol != null) {
                                val qUser = quoteIdent(tbl.userIdCol)
                                extDb.rawQuery("SELECT $qUser, COUNT(*) FROM $qName GROUP BY $qUser", null).use { c ->
                                    while (c.moveToNext()) {
                                        val cnt = c.getInt(1)
                                        deletedCount += cnt
                                        if (!c.isNull(0)) {
                                            val uid = c.getLong(0)
                                            if (uid != 0L) accountIds.add(uid)
                                            if (uid == currentUserId) currentDeletedCount += cnt
                                        }
                                    }
                                }
                            } else {
                                extDb.rawQuery("SELECT COUNT(*) FROM $qName", null).use { c ->
                                    if (c.moveToFirst()) deletedCount = c.getInt(0)
                                }
                                currentDeletedCount = deletedCount
                            }
                        }

                        schema.editedTable?.let { tbl ->
                            val qName = quoteIdent(tbl.name)
                            if (tbl.userIdCol != null) {
                                val qUser = quoteIdent(tbl.userIdCol)
                                extDb.rawQuery("SELECT $qUser, COUNT(*) FROM $qName GROUP BY $qUser", null).use { c ->
                                    while (c.moveToNext()) {
                                        val cnt = c.getInt(1)
                                        editCount += cnt
                                        if (!c.isNull(0)) {
                                            val uid = c.getLong(0)
                                            if (uid != 0L) accountIds.add(uid)
                                            if (uid == currentUserId) currentEditCount += cnt
                                        }
                                    }
                                }
                            } else {
                                extDb.rawQuery("SELECT COUNT(*) FROM $qName", null).use { c ->
                                    if (c.moveToFirst()) editCount = c.getInt(0)
                                }
                                currentEditCount = editCount
                            }
                        }

                        AyuImportPreview(
                            formatLabel = schema.formatLabel,
                            deletedCount = deletedCount,
                            editHistoryCount = editCount,
                            accountIds = accountIds.sorted(),
                            currentAccountDeletedCount = currentDeletedCount,
                            currentAccountEditCount = currentEditCount,
                        )
                    } finally {
                        extDb.close()
                    }
                }
            }.onFailure { FileLog.e("AyuLightDatabase: inspectExternalDbAsync failed", it) }

            AndroidUtilities.runOnUIThread { onDone(result) }
        }
    }

    fun importExternalDbAsync(
        sourceFile: File,
        onlyCurrentAccount: Boolean,
        onDone: (Result<AyuImportResult>) -> Unit,
    ) {
        sharedExecutor.execute {
            var shouldNotify = false
            val result = runCatching {
                val currentUserId = UserConfig.getInstance(currentAccount).clientUserId
                val nowSec = (System.currentTimeMillis() / 1000L).toInt()

                prepareReadableSqliteFile(sourceFile).use { prepared ->
                    val extDb = SQLiteDatabase.openDatabase(
                        prepared.file.path,
                        null,
                        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                    )
                    try {
                        val schema = resolveExternalSchema(extDb)
                        val targetDb = writableDatabase
                        var importedDeleted = 0
                        var importedEdits = 0
                        var skippedDuplicates = 0

                        targetDb.beginTransaction()
                        try {
                            schema.deletedTable?.let { tbl ->
                                val cols = ArrayList<String>(4)
                                val idxDialog = cols.size.also { cols.add(quoteIdent(tbl.dialogIdCol)) }
                                val idxMid = cols.size.also { cols.add(quoteIdent(tbl.messageIdCol)) }
                                val idxTs = tbl.timestampCol?.let { col -> cols.size.also { cols.add(quoteIdent(col)) } } ?: -1
                                val idxUser = tbl.userIdCol?.let { col -> cols.size.also { cols.add(quoteIdent(col)) } } ?: -1

                                val qName = quoteIdent(tbl.name)
                                val whereClause = if (onlyCurrentAccount && idxUser >= 0) {
                                    " WHERE ${quoteIdent(tbl.userIdCol!!)} = ?"
                                } else {
                                    ""
                                }
                                val args = if (whereClause.isNotEmpty()) arrayOf(currentUserId.toString()) else null
                                val values = ContentValues(3)

                                extDb.rawQuery("SELECT ${cols.joinToString(", ")} FROM $qName$whereClause", args).use { cursor ->
                                    while (cursor.moveToNext()) {
                                        if (cursor.isNull(idxDialog) || cursor.isNull(idxMid)) continue
                                        val did = cursor.getLong(idxDialog)
                                        val mid = cursor.getInt(idxMid)
                                        if (did == 0L || mid <= 0) continue
                                        val ts = if (idxTs >= 0 && !cursor.isNull(idxTs)) {
                                            normalizeUnixSeconds(cursor.getLong(idxTs), nowSec)
                                        } else {
                                            nowSec
                                        }
                                        values.clear()
                                        values.put("dialog_id", did)
                                        values.put("mid", mid)
                                        values.put("deleted_at", ts)
                                        val rowId = targetDb.insertWithOnConflict(
                                            "deleted_messages",
                                            null,
                                            values,
                                            SQLiteDatabase.CONFLICT_IGNORE
                                        )
                                        if (rowId != -1L) {
                                            importedDeleted++
                                        } else {
                                            skippedDuplicates++
                                        }
                                    }
                                }
                            }

                            schema.editedTable?.let { tbl ->
                                val cols = ArrayList<String>(6)
                                val idxDialog = cols.size.also { cols.add(quoteIdent(tbl.dialogIdCol)) }
                                val idxMid = cols.size.also { cols.add(quoteIdent(tbl.messageIdCol)) }
                                val idxTs = tbl.timestampCol?.let { col -> cols.size.also { cols.add(quoteIdent(col)) } } ?: -1
                                val idxText = tbl.textCol?.let { col -> cols.size.also { cols.add(quoteIdent(col)) } } ?: -1
                                val idxMedia = tbl.mediaInfoCol?.let { col -> cols.size.also { cols.add(quoteIdent(col)) } } ?: -1
                                val idxUser = tbl.userIdCol?.let { col -> cols.size.also { cols.add(quoteIdent(col)) } } ?: -1

                                val qName = quoteIdent(tbl.name)
                                val whereClause = if (onlyCurrentAccount && idxUser >= 0) {
                                    " WHERE ${quoteIdent(tbl.userIdCol!!)} = ?"
                                } else {
                                    ""
                                }
                                val args = if (whereClause.isNotEmpty()) arrayOf(currentUserId.toString()) else null
                                val values = ContentValues(5)

                                extDb.rawQuery("SELECT ${cols.joinToString(", ")} FROM $qName$whereClause", args).use { cursor ->
                                    while (cursor.moveToNext()) {
                                        if (cursor.isNull(idxDialog) || cursor.isNull(idxMid)) continue
                                        val did = cursor.getLong(idxDialog)
                                        val mid = cursor.getInt(idxMid)
                                        if (did == 0L || mid <= 0) continue
                                        val editDate = if (idxTs >= 0 && !cursor.isNull(idxTs)) {
                                            normalizeUnixSeconds(cursor.getLong(idxTs), nowSec)
                                        } else {
                                            nowSec
                                        }
                                        val text = if (idxText >= 0 && !cursor.isNull(idxText)) {
                                            cursor.getString(idxText) ?: ""
                                        } else {
                                            ""
                                        }
                                        val mediaInfo = if (idxMedia >= 0 && !cursor.isNull(idxMedia)) {
                                            cursor.getString(idxMedia)?.takeIf { it.isNotEmpty() }
                                        } else {
                                            null
                                        }

                                        val exists = targetDb.rawQuery(
                                            "SELECT 1 FROM edit_history WHERE dialog_id = ? AND mid = ? AND edit_date = ? AND IFNULL(text, '') = ? AND IFNULL(media_info, '') = ? LIMIT 1",
                                            arrayOf(did.toString(), mid.toString(), editDate.toString(), text, mediaInfo ?: "")
                                        ).use { c -> c.moveToFirst() }

                                        if (exists) {
                                            skippedDuplicates++
                                        } else {
                                            values.clear()
                                            values.put("dialog_id", did)
                                            values.put("mid", mid)
                                            values.put("edit_date", editDate)
                                            values.put("text", text)
                                            if (mediaInfo != null) {
                                                values.put("media_info", mediaInfo)
                                            }
                                            targetDb.insert("edit_history", null, values)
                                            importedEdits++
                                        }
                                    }
                                }
                            }

                            targetDb.setTransactionSuccessful()
                        } finally {
                            targetDb.endTransaction()
                        }

                        if (importedDeleted > 0 || importedEdits > 0) {
                            synchronized(cacheLock) {
                                cacheMutationGen++
                            }
                            rebuildCachesFromDbLocked(targetDb)
                            shouldNotify = true
                        }
                        checkpointWalTruncate(targetDb)

                        AyuImportResult(
                            formatLabel = schema.formatLabel,
                            importedDeleted = importedDeleted,
                            importedEdits = importedEdits,
                            skippedDuplicates = skippedDuplicates,
                        )
                    } finally {
                        extDb.close()
                    }
                }
            }.onFailure { FileLog.e("AyuLightDatabase: importExternalDbAsync failed", it) }

            AndroidUtilities.runOnUIThread {
                if (shouldNotify) {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED)
                }
                onDone(result)
            }
        }
    }

    private fun loadMessageMetaFromStorage(
        deletedRows: List<ExportDeletedRow>,
        selfUserId: Long,
    ): Map<Pair<Long, Int>, ExportMsgMeta> {
        val result = HashMap<Pair<Long, Int>, ExportMsgMeta>(deletedRows.size)
        val storage = MessagesStorage.getInstance(currentAccount)
        val storageQueue = storage.storageQueue ?: return result
        val byDialog = deletedRows.groupBy({ it.dialogId }, { it.mid })

        for ((dialogId, rawMids) in byDialog) {
            val mids = rawMids.filter { it > 0 }.distinct()
            for (chunk in mids.chunked(100)) {
                val readChunk: () -> Unit = {
                    val sqliteDb = storage.database
                    if (sqliteDb != null) {
                        val placeholders = chunk.joinToString(",") { "?" }
                        val args = Array<Any>(chunk.size + 1) { idx ->
                            if (idx == 0) dialogId else chunk[idx - 1]
                        }
                        val cursor = try {
                            sqliteDb.queryFinalized(
                                "SELECT mid, data FROM messages_v2 WHERE uid = ? AND mid IN ($placeholders)",
                                *args
                            )
                        } catch (t: Throwable) {
                            FileLog.e("AyuLightDatabase: export storage query failed", t)
                            null
                        }
                        if (cursor != null) {
                            try {
                                while (cursor.next()) {
                                    val mid = cursor.intValue(0)
                                    val data: NativeByteBuffer? = cursor.byteBufferValue(1)
                                    if (data != null) {
                                        val msg = try {
                                            TLRPC.Message.TLdeserialize(data, data.readInt32(false), false)?.also {
                                                it.readAttachPath(data, selfUserId)
                                            }
                                        } catch (t: Throwable) {
                                            null
                                        } finally {
                                            data.reuse()
                                        }
                                        if (msg != null) {
                                            val fromId = DialogObject.getPeerDialogId(msg.from_id).let { id ->
                                                when {
                                                    id != 0L -> id
                                                    msg.out -> selfUserId
                                                    else -> dialogId
                                                }
                                            }
                                            val topicId = msg.reply_to?.let { rt ->
                                                if (rt.forum_topic) {
                                                    (if (rt.reply_to_top_id != 0) rt.reply_to_top_id else rt.reply_to_msg_id).toLong()
                                                } else {
                                                    0L
                                                }
                                            } ?: 0L
                                            val meta = ExportMsgMeta(
                                                date = msg.date,
                                                editDate = msg.edit_date,
                                                fromId = fromId,
                                                groupedId = msg.grouped_id,
                                                topicId = topicId,
                                                views = msg.views,
                                                text = msg.message ?: "",
                                                mediaPath = describeMedia(msg.media),
                                            )
                                            synchronized(result) {
                                                result[dialogId to mid] = meta
                                            }
                                        }
                                    }
                                }
                            } catch (t: Throwable) {
                                FileLog.e("AyuLightDatabase: export storage cursor failed", t)
                            } finally {
                                cursor.dispose()
                            }
                        }
                    }
                }

                if (Thread.currentThread() === storageQueue) {
                    readChunk()
                } else {
                    val latch = CountDownLatch(1)
                    storageQueue.postRunnable {
                        try {
                            readChunk()
                        } finally {
                            latch.countDown()
                        }
                    }
                    if (!latch.await(10, TimeUnit.SECONDS)) {
                        FileLog.e("AyuLightDatabase: timed out reading messages_v2 chunk for dialog $dialogId")
                        return synchronized(result) { HashMap(result) }
                    }
                }
            }
        }
        return synchronized(result) { HashMap(result) }
    }

    companion object {
        private const val DB_VERSION = 3
        const val MAX_EXTERNAL_DB_BYTES = 128L * 1024L * 1024L

        private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

        private const val CREATE_AYUGRAM_DELETED_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS DeletedMessage (" +
                "fakeId INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "userId INTEGER NOT NULL, " +
                "dialogId INTEGER NOT NULL, " +
                "groupedId INTEGER NOT NULL DEFAULT 0, " +
                "peerId INTEGER NOT NULL DEFAULT 0, " +
                "fromId INTEGER NOT NULL DEFAULT 0, " +
                "topicId INTEGER NOT NULL DEFAULT 0, " +
                "messageId INTEGER NOT NULL, " +
                "date INTEGER NOT NULL DEFAULT 0, " +
                "flags INTEGER NOT NULL DEFAULT 0, " +
                "editDate INTEGER NOT NULL DEFAULT 0, " +
                "views INTEGER NOT NULL DEFAULT 0, " +
                "entityCreateDate INTEGER NOT NULL, " +
                "text TEXT, " +
                "textEntities BLOB, " +
                "mediaPath TEXT, " +
                "hqThumbPath TEXT, " +
                "documentType INTEGER NOT NULL DEFAULT 0, " +
                "documentSerialized BLOB, " +
                "thumbsSerialized BLOB, " +
                "documentAttributesSerialized BLOB, " +
                "mimeType TEXT)"

        private const val CREATE_AYUGRAM_EDITED_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS EditedMessage (" +
                "fakeId INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "userId INTEGER NOT NULL, " +
                "dialogId INTEGER NOT NULL, " +
                "groupedId INTEGER NOT NULL DEFAULT 0, " +
                "peerId INTEGER NOT NULL DEFAULT 0, " +
                "fromId INTEGER NOT NULL DEFAULT 0, " +
                "topicId INTEGER NOT NULL DEFAULT 0, " +
                "messageId INTEGER NOT NULL, " +
                "date INTEGER NOT NULL DEFAULT 0, " +
                "flags INTEGER NOT NULL DEFAULT 0, " +
                "editDate INTEGER NOT NULL DEFAULT 0, " +
                "views INTEGER NOT NULL DEFAULT 0, " +
                "entityCreateDate INTEGER NOT NULL, " +
                "text TEXT, " +
                "textEntities BLOB, " +
                "mediaPath TEXT, " +
                "hqThumbPath TEXT, " +
                "documentType INTEGER NOT NULL DEFAULT 0, " +
                "documentSerialized BLOB, " +
                "thumbsSerialized BLOB, " +
                "documentAttributesSerialized BLOB, " +
                "mimeType TEXT)"

        private val DELETED_TABLE_CANDIDATES = listOf("deleted_messages", "deletedmessage", "deleted_message", "deletedmessagefull")
        private val EDITED_TABLE_CANDIDATES = listOf("edit_history", "editedmessage", "edited_message", "edited_messages")
        private val DIALOG_ID_COLS = listOf("dialog_id", "dialogid", "peer_id", "peerid")
        private val MESSAGE_ID_COLS = listOf("mid", "message_id", "messageid")
        private val DELETED_TS_COLS = listOf("deleted_at", "deletedat", "entitycreatedate", "date", "edit_date", "editdate")
        private val EDITED_TS_COLS = listOf("edit_date", "editdate", "entitycreatedate", "date", "deleted_at", "deletedat")
        private val TEXT_COLS = listOf("text", "message", "text_plain")
        private val MEDIA_COLS = listOf("media_info", "mediainfo", "mediapath", "media_path", "mimetype", "mime_type")
        private val USER_ID_COLS = listOf("user_id", "userid")

        private data class ExportDeletedRow(val dialogId: Long, val mid: Int, val deletedAt: Long)
        private data class ExportEditRow(val dialogId: Long, val mid: Int, val editDate: Long, val text: String, val mediaInfo: String?)
        private data class ExportMsgMeta(
            val date: Int,
            val editDate: Int,
            val fromId: Long,
            val groupedId: Long,
            val topicId: Long,
            val views: Int,
            val text: String,
            val mediaPath: String?,
        )

        private data class ExternalTableMapping(
            val name: String,
            val dialogIdCol: String,
            val messageIdCol: String,
            val timestampCol: String?,
            val textCol: String?,
            val mediaInfoCol: String?,
            val userIdCol: String?,
        )

        private data class ExternalSchema(
            val formatLabel: String,
            val deletedTable: ExternalTableMapping?,
            val editedTable: ExternalTableMapping?,
        )

        private class PreparedDbFile(val file: File, private val isTemp: Boolean) : Closeable {
            override fun close() {
                if (isTemp) cleanupSqliteTempFiles(file)
            }
        }

        private fun replaceFileAtomically(tempFile: File, destFile: File) {
            if (destFile.exists()) {
                destFile.delete()
            }
            if (!tempFile.renameTo(destFile)) {
                FileInputStream(tempFile).use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                        output.flush()
                    }
                }
                tempFile.delete()
            }
        }

        private fun cleanupSqliteTempFiles(file: File) {
            runCatching { if (file.exists()) file.delete() }
            runCatching { File("${file.path}-journal").takeIf { it.exists() }?.delete() }
            runCatching { File("${file.path}-wal").takeIf { it.exists() }?.delete() }
            runCatching { File("${file.path}-shm").takeIf { it.exists() }?.delete() }
        }

        private fun quoteIdent(name: String): String = "\"${name.replace("\"", "\"\"")}\""

        private fun normalizeUnixSeconds(raw: Long, fallback: Int): Int {
            if (raw <= 0L) return fallback
            val secs = if (raw > 100_000_000_000L) raw / 1000L else raw
            return secs.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        }

        private fun startsWith(bytes: ByteArray, prefix: ByteArray, length: Int): Boolean {
            if (length < prefix.size) return false
            for (i in prefix.indices) {
                if (bytes[i] != prefix[i]) return false
            }
            return true
        }

        private fun hasSqliteHeader(file: File): Boolean {
            if (!file.exists() || file.length() < SQLITE_MAGIC.size) return false
            val header = ByteArray(SQLITE_MAGIC.size)
            val read = FileInputStream(file).use { it.read(header) }
            return startsWith(header, SQLITE_MAGIC, read)
        }

        private fun prepareReadableSqliteFile(sourceFile: File): PreparedDbFile {
            if (!sourceFile.exists() || !sourceFile.isFile) {
                throw IllegalArgumentException("Файл не найден")
            }
            if (sourceFile.length() > MAX_EXTERNAL_DB_BYTES) {
                throw IllegalArgumentException("Файл слишком большой (максимум 128 МБ)")
            }
            val header = ByteArray(SQLITE_MAGIC.size)
            val read = FileInputStream(sourceFile).use { it.read(header) }
            if (startsWith(header, SQLITE_MAGIC, read)) {
                return PreparedDbFile(sourceFile, isTemp = false)
            }
            if (!startsWith(header, ZIP_MAGIC, read)) {
                throw IllegalArgumentException("Файл не похож на базу AyuGram или AyuLight")
            }

            val cacheDir = ApplicationLoader.applicationContext.cacheDir
            var inspectedEntries = 0
            var totalExtractedBytes = 0L
            val buf = ByteArray(8192)

            ZipInputStream(BufferedInputStream(FileInputStream(sourceFile))).use { zis ->
                while (inspectedEntries < 100) {
                    val entry = zis.nextEntry ?: break
                    inspectedEntries++
                    if (entry.isDirectory) continue

                    val lowerName = entry.name.lowercase()
                    val nameHintDb = lowerName.endsWith(".db") ||
                        lowerName.endsWith(".sqlite") ||
                        lowerName.endsWith(".sqlite3") ||
                        lowerName.endsWith(".db3")

                    val firstChunk = ByteArray(SQLITE_MAGIC.size)
                    var firstRead = 0
                    while (firstRead < firstChunk.size) {
                        val n = zis.read(firstChunk, firstRead, firstChunk.size - firstRead)
                        if (n <= 0) break
                        firstRead += n
                    }
                    totalExtractedBytes += firstRead
                    if (totalExtractedBytes > MAX_EXTERNAL_DB_BYTES) {
                        throw IllegalArgumentException("Распакованный архив слишком большой (максимум 128 МБ)")
                    }
                    if (!nameHintDb && !startsWith(firstChunk, SQLITE_MAGIC, firstRead)) {
                        continue
                    }

                    val tempFile = File.createTempFile("ayulight_imp_", ".db", cacheDir)
                    var keep = false
                    try {
                        FileOutputStream(tempFile).use { out ->
                            if (firstRead > 0) out.write(firstChunk, 0, firstRead)
                            var entryBytes = firstRead.toLong()
                            while (true) {
                                val n = zis.read(buf)
                                if (n < 0) break
                                entryBytes += n
                                totalExtractedBytes += n
                                if (entryBytes > MAX_EXTERNAL_DB_BYTES || totalExtractedBytes > MAX_EXTERNAL_DB_BYTES) {
                                    throw IllegalArgumentException("Распакованный файл слишком большой (максимум 128 МБ)")
                                }
                                out.write(buf, 0, n)
                            }
                            out.flush()
                        }
                        if (hasSqliteHeader(tempFile)) {
                            keep = true
                            return PreparedDbFile(tempFile, isTemp = true)
                        }
                    } finally {
                        if (!keep) cleanupSqliteTempFiles(tempFile)
                    }
                }
            }
            throw IllegalArgumentException("В архиве не найдена база SQLite AyuGram или AyuLight")
        }

        private fun resolveExternalSchema(db: SQLiteDatabase): ExternalSchema {
            val tableNames = ArrayList<String>()
            db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0)
                    if (!name.isNullOrBlank()) tableNames.add(name)
                }
            }
            val tableByLower = HashMap<String, String>(tableNames.size)
            for (name in tableNames) {
                tableByLower.putIfAbsent(name.lowercase(), name)
            }

            fun inspectTable(tableName: String, isDeleted: Boolean): ExternalTableMapping? {
                val colsByLower = HashMap<String, String>()
                db.rawQuery("PRAGMA table_info(${quoteIdent(tableName)})", null).use { c ->
                    val nameIdx = c.getColumnIndex("name")
                    while (c.moveToNext()) {
                        val colName = if (nameIdx >= 0) c.getString(nameIdx) else c.getString(1)
                        if (!colName.isNullOrBlank()) {
                            colsByLower.putIfAbsent(colName.lowercase(), colName)
                        }
                    }
                }
                fun findCol(candidates: List<String>): String? {
                    for (cand in candidates) {
                        val actual = colsByLower[cand]
                        if (actual != null) return actual
                    }
                    return null
                }
                val dialogCol = findCol(DIALOG_ID_COLS) ?: return null
                val midCol = findCol(MESSAGE_ID_COLS) ?: return null
                return ExternalTableMapping(
                    name = tableName,
                    dialogIdCol = dialogCol,
                    messageIdCol = midCol,
                    timestampCol = findCol(if (isDeleted) DELETED_TS_COLS else EDITED_TS_COLS),
                    textCol = findCol(TEXT_COLS),
                    mediaInfoCol = findCol(MEDIA_COLS),
                    userIdCol = findCol(USER_ID_COLS),
                )
            }

            var deletedTable: ExternalTableMapping? = null
            for (cand in DELETED_TABLE_CANDIDATES) {
                val actual = tableByLower[cand] ?: continue
                val mapping = inspectTable(actual, isDeleted = true)
                if (mapping != null) {
                    deletedTable = mapping
                    break
                }
            }

            var editedTable: ExternalTableMapping? = null
            for (cand in EDITED_TABLE_CANDIDATES) {
                val actual = tableByLower[cand] ?: continue
                val mapping = inspectTable(actual, isDeleted = false)
                if (mapping != null) {
                    editedTable = mapping
                    break
                }
            }

            if (deletedTable == null && editedTable == null) {
                throw IllegalArgumentException("Файл не похож на базу AyuGram или AyuLight")
            }

            val isAyuGram = listOfNotNull(deletedTable, editedTable).any { t ->
                val lowerName = t.name.lowercase()
                lowerName == "deletedmessage" ||
                    lowerName == "deletedmessagefull" ||
                    lowerName == "editedmessage" ||
                    t.userIdCol != null ||
                    t.timestampCol.equals("entityCreateDate", ignoreCase = true) ||
                    t.messageIdCol.equals("messageId", ignoreCase = true)
            }

            return ExternalSchema(
                formatLabel = if (isAyuGram) "AyuGram" else "AyuLight",
                deletedTable = deletedTable,
                editedTable = editedTable,
            )
        }

        private val sharedExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "AyuLightDb").apply { isDaemon = true }
        }
        private val instances = arrayOfNulls<AyuLightDatabase>(UserConfig.MAX_ACCOUNT_COUNT)

        @JvmStatic
        fun describeMedia(media: TLRPC.MessageMedia?): String? {
            if (media == null || media is TLRPC.TL_messageMediaEmpty) return null
            return when (media) {
                is TLRPC.TL_messageMediaPhoto -> "Фото (${media.photo?.id ?: 0})"
                is TLRPC.TL_messageMediaDocument -> {
                    val doc = media.document
                    val name = doc?.attributes?.filterIsInstance<TLRPC.TL_documentAttributeFilename>()?.firstOrNull()?.file_name
                    val docId = doc?.id ?: 0L
                    if (!name.isNullOrEmpty()) "Файл: $name ($docId)" else "Медиа (${doc?.mime_type ?: "document"} · $docId)"
                }
                is TLRPC.TL_messageMediaGeo, is TLRPC.TL_messageMediaGeoLive -> {
                    val geo = media.geo
                    if (geo != null) "Геолокация (${geo.lat}, ${geo._long})" else "Геолокация"
                }
                is TLRPC.TL_messageMediaPoll -> "Опрос: ${media.poll?.question?.text ?: ""} (${media.poll?.id ?: 0})"
                is TLRPC.TL_messageMediaWebPage -> "Ссылка: ${media.webpage?.url ?: ""}"
                else -> media.javaClass.simpleName
            }
        }

        @JvmStatic
        fun getInstance(account: Int): AyuLightDatabase {
            val idx = if (account in 0 until instances.size) {
                account
            } else {
                FileLog.e("AyuLightDatabase: invalid account index $account")
                account.coerceIn(0, instances.size - 1)
            }
            return instances[idx] ?: synchronized(this) {
                instances[idx] ?: AyuLightDatabase(idx).also { instances[idx] = it }
            }
        }
    }
}
