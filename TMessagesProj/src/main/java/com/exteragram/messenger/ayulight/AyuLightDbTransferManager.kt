/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.ayulight

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AyuLightDbTransferManager {

    const val REQUEST_PICK_AYU_DB: Int = 0x4159

    private var activeSheetRef: WeakReference<DbTransferSheet>? = null

    fun showSheet(
        fragment: BaseFragment,
        onDatabaseChanged: (() -> Unit)? = null,
    ) {
        if (fragment.parentActivity == null || fragment.isFinished) return
        val sheet = DbTransferSheet(
            fragment = fragment,
            onDatabaseChanged = onDatabaseChanged,
            initialImport = null,
        )
        activeSheetRef = WeakReference(sheet)
        fragment.showDialog(sheet)
    }

    fun handleActivityResult(
        fragment: BaseFragment,
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ): Boolean {
        if (requestCode != REQUEST_PICK_AYU_DB) return false
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) return true

        val weakFrag = WeakReference(fragment)
        val appContext = ApplicationLoader.applicationContext
        Utilities.globalQueue.postRunnable {
            var tempFile: File? = null
            var displayName = "Выбранный файл"
            var copyError: String? = null
            try {
                displayName = queryDisplayName(appContext, uri) ?: displayName
                val dst = File.createTempFile("ayulight_pick_", ".tmp", appContext.cacheDir)
                tempFile = dst
                val input = appContext.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть выбранный файл")
                input.use { stream ->
                    FileOutputStream(dst).use { out ->
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val n = stream.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > AyuLightDatabase.MAX_EXTERNAL_DB_BYTES) {
                                throw IllegalArgumentException("Файл слишком большой (максимум 128 МБ)")
                            }
                            out.write(buf, 0, n)
                        }
                        out.flush()
                    }
                }
                if (dst.length() == 0L) {
                    throw IllegalArgumentException("Выбранный файл пуст")
                }
            } catch (t: Throwable) {
                FileLog.e("AyuLightDbTransferManager: failed to read picked uri", t)
                copyError = t.message?.takeIf { it.isNotBlank() } ?: "Не удалось прочитать файл"
                safeDelete(tempFile)
                tempFile = null
            }

            val finalTempFile = tempFile
            val finalDisplayName = displayName
            val finalError = copyError

            AndroidUtilities.runOnUIThread {
                val frag = weakFrag.get()
                if (!isFragmentAlive(frag)) {
                    safeDeleteAsync(finalTempFile)
                    return@runOnUIThread
                }
                if (finalError != null || finalTempFile == null) {
                    safeDeleteAsync(finalTempFile)
                    BulletinFactory.of(frag!!)
                        .createErrorBulletin(finalError ?: "Не удалось прочитать файл")
                        .show()
                    return@runOnUIThread
                }

                val pending = PendingImportSource(
                    file = finalTempFile,
                    isTemp = true,
                    displayName = finalDisplayName,
                )
                val existing = activeSheetRef?.get()
                if (existing != null && existing.isAcceptingNewImport()) {
                    existing.inspectAndPreview(pending)
                } else {
                    val sheet = DbTransferSheet(
                        fragment = frag!!,
                        onDatabaseChanged = null,
                        initialImport = pending,
                    )
                    activeSheetRef = WeakReference(sheet)
                    frag.showDialog(sheet)
                }
            }
        }
        return true
    }

    private fun isFragmentAlive(fragment: BaseFragment?): Boolean =
        fragment != null && !fragment.isFinished && fragment.fragmentView != null && fragment.parentActivity != null

    private fun getExportsDir(createDir: Boolean = true): File {
        val ctx = ApplicationLoader.applicationContext
        val base = ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: ctx.cacheDir
        return File(base, "exteraLight/ayulight_db").also {
            if (createDir) it.mkdirs()
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else {
                    null
                }
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    private fun safeDelete(file: File?) {
        if (file == null) return
        runCatching { if (file.exists()) file.delete() }
        runCatching { File("${file.path}-journal").takeIf { it.exists() }?.delete() }
        runCatching { File("${file.path}-wal").takeIf { it.exists() }?.delete() }
        runCatching { File("${file.path}-shm").takeIf { it.exists() }?.delete() }
    }

    private fun safeDeleteAsync(file: File?) {
        if (file == null) return
        Utilities.globalQueue.postRunnable { safeDelete(file) }
    }

    private fun listSavedExports(): List<SavedExportItem> {
        val dir = getExportsDir(createDir = true)
        val formatter = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        return dir.listFiles { f ->
            if (!f.isFile) return@listFiles false
            val lower = f.name.lowercase(Locale.US)
            lower.endsWith(".db") ||
                lower.endsWith(".sqlite") ||
                lower.endsWith(".sqlite3") ||
                lower.endsWith(".zip")
        }?.map { f ->
            val modified = f.lastModified()
            val length = f.length()
            SavedExportItem(
                file = f,
                name = f.name,
                sizeLabel = AndroidUtilities.formatFileSize(length),
                dateLabel = formatter.format(Date(modified)),
                lastModified = modified,
            )
        }?.sortedByDescending { it.lastModified } ?: emptyList()
    }

    private fun shareDbFile(fragment: BaseFragment, file: File, chooserTitle: String) {
        val context = fragment.parentActivity ?: return
        val weakFrag = WeakReference(fragment)
        try {
            val uri = FileProvider.getUriForFile(
                context,
                ApplicationLoader.getApplicationId() + ".provider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        } catch (t: Throwable) {
            FileLog.e("AyuLightDbTransferManager: share failed", t)
            AndroidUtilities.runOnUIThread {
                val frag = weakFrag.get()
                if (isFragmentAlive(frag)) {
                    BulletinFactory.of(frag!!)
                        .createErrorBulletin("Не удалось поделиться файлом")
                        .show()
                }
            }
        }
    }

    private fun pickDbFile(fragment: BaseFragment) {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            fragment.startActivityForResult(intent, REQUEST_PICK_AYU_DB)
        } catch (t: Throwable) {
            FileLog.e("AyuLightDbTransferManager: picker failed", t)
            if (isFragmentAlive(fragment)) {
                BulletinFactory.of(fragment)
                    .createErrorBulletin("Не удалось открыть выбор файла")
                    .show()
            }
        }
    }

    private data class PendingImportSource(
        val file: File,
        val isTemp: Boolean,
        val displayName: String,
    ) {
        fun cleanupAsync() {
            if (isTemp) safeDeleteAsync(file)
        }
    }

    private sealed interface TransferDialogState {
        data object None : TransferDialogState
        data class SavedFiles(val items: List<SavedExportItem>) : TransferDialogState
        data class ImportPreview(
            val source: PendingImportSource,
            val preview: AyuImportPreview,
        ) : TransferDialogState
    }

    private class DbTransferSheet(
        private val fragment: BaseFragment,
        private var onDatabaseChanged: (() -> Unit)?,
        private val initialImport: PendingImportSource?,
    ) : ExteraComposeBottomSheet(fragment, needFocus = false) {

        private var dialogState by mutableStateOf<TransferDialogState>(TransferDialogState.None)
        private var stats by mutableStateOf<AyuDbStats?>(null)
        private var busy by mutableStateOf(false)
        private var inspectInFlight = false
        private var importInFlight = false
        private var isClosingOrDismissed = false
        private var activeTempSource: PendingImportSource? = initialImport

        fun isAcceptingNewImport(): Boolean = isShowing && !isClosingOrDismissed

        private fun refreshStats() {
            val account = fragment.currentAccount
            val weakSelf = WeakReference(this)
            val weakFrag = WeakReference(fragment)
            Utilities.globalQueue.postRunnable {
                val loaded = AyuLightDatabase.getInstance(account).getStatsSync()
                AndroidUtilities.runOnUIThread {
                    val frag = weakFrag.get()
                    if (!isFragmentAlive(frag)) return@runOnUIThread
                    weakSelf.get()?.stats = loaded
                }
            }
        }

        private fun exportDb(asAyuGram: Boolean) {
            if (busy) return
            busy = true
            val account = fragment.currentAccount
            val weakSelf = WeakReference(this)
            val weakFrag = WeakReference(fragment)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = if (asAyuGram) {
                "ayu-data_$stamp.db"
            } else {
                "ayulight_history_${account}_$stamp.db"
            }
            val destFile = File(getExportsDir(createDir = false), fileName)
            val db = AyuLightDatabase.getInstance(account)
            val onDone: (Result<AyuDbStats>) -> Unit = { result ->
                val self = weakSelf.get()
                self?.busy = false
                val frag = weakFrag.get()
                if (isFragmentAlive(frag)) {
                    result.onSuccess { exportedStats ->
                        if (!asAyuGram) {
                            self?.stats = exportedStats
                        }
                        shareDbFile(
                            frag!!,
                            destFile,
                            if (asAyuGram) "Поделиться базой AyuGram" else "Поделиться базой AyuLight",
                        )
                        BulletinFactory.of(frag)
                            .createSuccessBulletin(
                                "Экспортировано: ${exportedStats.deletedCount} уд., ${exportedStats.editHistoryCount} пр."
                            )
                            .show()
                    }.onFailure { err ->
                        BulletinFactory.of(frag!!)
                            .createErrorBulletin(err.message ?: "Ошибка экспорта базы")
                            .show()
                    }
                }
            }
            if (asAyuGram) {
                db.exportAyuGramDbAsync(destFile, onDone)
            } else {
                db.exportNativeDbAsync(destFile, onDone)
            }
        }

        fun inspectAndPreview(source: PendingImportSource) {
            if (busy) {
                if (isFragmentAlive(fragment)) {
                    BulletinFactory.of(fragment)
                        .createSimpleBulletin(R.raw.info, "Дождитесь завершения текущей операции с базой")
                        .show()
                }
                source.cleanupAsync()
                return
            }
            // Release any previously held temp file before starting a new inspection.
            if (activeTempSource !== source) {
                activeTempSource?.cleanupAsync()
                activeTempSource = if (source.isTemp) source else null
            }
            busy = true
            inspectInFlight = true
            val account = fragment.currentAccount
            val weakSelf = WeakReference(this)
            val weakFrag = WeakReference(fragment)
            AyuLightDatabase.getInstance(account).inspectExternalDbAsync(source.file) { result ->
                val self = weakSelf.get()
                if (self != null) {
                    self.inspectInFlight = false
                    self.busy = false
                }
                val frag = weakFrag.get()
                if (!isFragmentAlive(frag) || self == null || self.isClosingOrDismissed) {
                    if (self?.activeTempSource === source) {
                        self.activeTempSource = null
                    }
                    source.cleanupAsync()
                    return@inspectExternalDbAsync
                }
                result.onSuccess { preview ->
                    self.dialogState = TransferDialogState.ImportPreview(source = source, preview = preview)
                }.onFailure { err ->
                    source.cleanupAsync()
                    if (self.activeTempSource === source) {
                        self.activeTempSource = null
                    }
                    BulletinFactory.of(frag!!)
                        .createErrorBulletin(err.message ?: "Не удалось прочитать базу")
                        .show()
                }
            }
        }

        private fun performImport(source: PendingImportSource, onlyCurrentAccount: Boolean) {
            if (busy) return
            dialogState = TransferDialogState.None
            busy = true
            importInFlight = true
            val account = fragment.currentAccount
            val weakSelf = WeakReference(this)
            val weakFrag = WeakReference(fragment)
            AyuLightDatabase.getInstance(account).importExternalDbAsync(
                sourceFile = source.file,
                onlyCurrentAccount = onlyCurrentAccount,
            ) { result ->
                source.cleanupAsync()
                val self = weakSelf.get()
                if (self != null) {
                    if (self.activeTempSource === source) {
                        self.activeTempSource = null
                    }
                    self.importInFlight = false
                    self.busy = false
                }
                val frag = weakFrag.get()
                if (!isFragmentAlive(frag)) return@importExternalDbAsync

                result.onSuccess { res ->
                    self?.refreshStats()
                    self?.onDatabaseChanged?.invoke()
                    val msg = "Импортировано: ${res.importedDeleted} уд., ${res.importedEdits} пр." +
                        if (res.skippedDuplicates > 0) " (дубликатов: ${res.skippedDuplicates})" else ""
                    BulletinFactory.of(frag!!).createSuccessBulletin(msg).show()
                }.onFailure { err ->
                    BulletinFactory.of(frag!!)
                        .createErrorBulletin(err.message ?: "Ошибка импорта базы")
                        .show()
                }
            }
        }

        private fun openSavedExports() {
            if (busy) return
            busy = true
            val weakSelf = WeakReference(this)
            val weakFrag = WeakReference(fragment)
            Utilities.globalQueue.postRunnable {
                val items = listSavedExports()
                AndroidUtilities.runOnUIThread {
                    val self = weakSelf.get()
                    self?.busy = false
                    val frag = weakFrag.get()
                    if (!isFragmentAlive(frag) || self == null) return@runOnUIThread
                    if (items.isEmpty()) {
                        BulletinFactory.of(frag!!)
                            .createSimpleBulletin(R.raw.info, "Сохранённых экспортов базы пока нет")
                            .show()
                    } else {
                        self.dialogState = TransferDialogState.SavedFiles(items)
                    }
                }
            }
        }

        private fun dismissPreviewDialog(source: PendingImportSource) {
            source.cleanupAsync()
            if (activeTempSource === source) {
                activeTempSource = null
            }
            dialogState = TransferDialogState.None
        }

        private fun releaseResourcesOnClose() {
            isClosingOrDismissed = true
            onDatabaseChanged = null
            if (!importInFlight && !inspectInFlight) {
                (dialogState as? TransferDialogState.ImportPreview)?.source?.cleanupAsync()
                activeTempSource?.cleanupAsync()
                activeTempSource = null
            }
            if (activeSheetRef?.get() === this) {
                activeSheetRef = null
            }
        }

        override fun dismiss() {
            releaseResourcesOnClose()
            super.dismiss()
        }

        override fun onStop() {
            super.onStop()
            if (isClosingOrDismissed || !isShowing) {
                releaseResourcesOnClose()
            }
        }

        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
        @Composable
        override fun SheetContent() {
            val scheme = MaterialTheme.colorScheme
            val bottomInset = LocalExteraSafeInsets.current.bottom

            LaunchedEffect(Unit) {
                refreshStats()
                initialImport?.let { pending ->
                    if (!isClosingOrDismissed) {
                        inspectAndPreview(pending)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp + bottomInset),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.outlineVariant.copy(alpha = 0.7f)),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedPolygonShape(MaterialShapes.Cookie7Sided))
                            .background(scheme.primaryContainer),
                    ) {
                        if (busy) {
                            LoadingIndicator(
                                color = scheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            Icon(
                                imageVector = ExteraIcons.Storage,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "База истории AyuLight",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = scheme.onSurface,
                        )
                        val curStats = stats
                        val summary = if (curStats != null) {
                            "Удалённых: ${curStats.deletedCount} · Правок: ${curStats.editHistoryCount} · ${AndroidUtilities.formatFileSize(curStats.sizeBytes)}"
                        } else {
                            "Загрузка статистики..."
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                ExteraSegmentedSection(title = "Экспорт") {
                    ExteraSegmentedRow(
                        title = "Экспорт в формате AyuGram (.db)",
                        subtitle = "Экспорт базы совместимой с AyuGram",
                        icon = ExteraIcons.UploadFile,
                        trailingText = "AyuGram",
                        trailingAccent = true,
                        index = 0,
                        count = 2,
                        onClick = { exportDb(asAyuGram = true) },
                    )
                    ExteraSegmentedRow(
                        title = "Экспорт базы AyuLight (.db)",
                        subtitle = "Нативный снимок текущей базы для переноса в exteraLight",
                        icon = ExteraIcons.Backup,
                        trailingText = "AyuLight",
                        index = 1,
                        count = 2,
                        onClick = { exportDb(asAyuGram = false) },
                    )
                }

                ExteraSegmentedSection(title = "Импорт") {
                    ExteraSegmentedRow(
                        title = "Импорт из файла (AyuGram / AyuLight)",
                        subtitle = "Выберите .db, .sqlite или .zip (например из tg://ayu/db_export)",
                        icon = ExteraIcons.FolderOpen,
                        showChevron = true,
                        index = 0,
                        count = 2,
                        onClick = {
                            if (!busy) pickDbFile(fragment)
                        },
                    )
                    ExteraSegmentedRow(
                        title = "Сохранённые экспорты",
                        subtitle = "Локальные файлы из папки exteraLight/ayulight_db",
                        icon = ExteraIcons.History,
                        showChevron = true,
                        index = 1,
                        count = 2,
                        onClick = { openSavedExports() },
                    )
                }
            }

            when (val st = dialogState) {
                is TransferDialogState.SavedFiles -> {
                    SavedExportsDialog(
                        items = st.items,
                        onDismiss = { dialogState = TransferDialogState.None },
                        onImport = { item ->
                            dialogState = TransferDialogState.None
                            inspectAndPreview(
                                PendingImportSource(
                                    file = item.file,
                                    isTemp = false,
                                    displayName = item.name,
                                )
                            )
                        },
                        onShare = { item ->
                            shareDbFile(fragment, item.file, "Поделиться базой истории")
                        },
                        onDelete = { item ->
                            safeDeleteAsync(item.file)
                            val updated = st.items.filter { it.file.absolutePath != item.file.absolutePath }
                            if (updated.isEmpty()) {
                                dialogState = TransferDialogState.None
                                if (isFragmentAlive(fragment)) {
                                    BulletinFactory.of(fragment)
                                        .createSimpleBulletin(R.raw.info, "Файл удалён")
                                        .show()
                                }
                            } else {
                                dialogState = TransferDialogState.SavedFiles(updated)
                            }
                        },
                    )
                }
                is TransferDialogState.ImportPreview -> {
                    ImportPreviewDialog(
                        fileName = st.source.displayName,
                        preview = st.preview,
                        onDismiss = { dismissPreviewDialog(st.source) },
                        onConfirm = { onlyCurrentAccount ->
                            performImport(st.source, onlyCurrentAccount)
                        },
                    )
                }
                TransferDialogState.None -> Unit
            }
        }
    }
}

private data class SavedExportItem(
    val file: File,
    val name: String,
    val sizeLabel: String,
    val dateLabel: String,
    val lastModified: Long,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SavedExportsDialog(
    items: List<SavedExportItem>,
    onDismiss: () -> Unit,
    onImport: (SavedExportItem) -> Unit,
    onShare: (SavedExportItem) -> Unit,
    onDelete: (SavedExportItem) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(ExteraIcons.History, contentDescription = null) },
        title = { Text("Сохранённые экспорты") },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.Top,
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.file.absolutePath },
                ) { index, item ->
                    val shape = ListItemDefaults.segmentedShapes(index = index, count = items.size).shape
                    Surface(
                        shape = shape,
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (index < items.lastIndex) ListItemDefaults.SegmentedGap else 0.dp)
                            .clip(shape)
                            .clickable { onImport(item) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${item.dateLabel} · ${item.sizeLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { onShare(item) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.UploadFile,
                                    contentDescription = "Поделиться",
                                    tint = scheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { onDelete(item) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.Delete,
                                    contentDescription = "Удалить",
                                    tint = scheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LocaleController.getString(R.string.Close))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportPreviewDialog(
    fileName: String,
    preview: AyuImportPreview,
    onDismiss: () -> Unit,
    onConfirm: (onlyCurrentAccount: Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val canFilterByAccount = preview.accountIds.size > 1 &&
        (preview.currentAccountDeletedCount > 0 || preview.currentAccountEditCount > 0)
    var onlyCurrentAccount by remember(preview) { mutableStateOf(canFilterByAccount) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(ExteraIcons.Storage, contentDescription = null) },
        title = { Text("Импорт базы ${preview.formatLabel}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExteraStatusPill(
                        text = "Формат: ${preview.formatLabel}",
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                    )
                    ExteraStatusPill(
                        text = "Удалённых: ${preview.deletedCount}",
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExteraStatusPill(
                        text = "Правок: ${preview.editHistoryCount}",
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                    )
                    if (preview.accountIds.size > 1) {
                        ExteraStatusPill(
                            text = "Аккаунтов: ${preview.accountIds.size}",
                            containerColor = scheme.surfaceContainerHighest,
                            contentColor = scheme.onSurfaceVariant,
                        )
                    }
                }

                if (canFilterByAccount) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onlyCurrentAccount = !onlyCurrentAccount },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Checkbox(
                                checked = onlyCurrentAccount,
                                onCheckedChange = { onlyCurrentAccount = it },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Импортировать только текущий аккаунт",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    text = "Для текущего: ${preview.currentAccountDeletedCount} уд., ${preview.currentAccountEditCount} пр.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = ExteraIcons.Info,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp),
                    )
                    Text(
                        text = "Существующие записи сохранятся, дубликаты будут пропущены.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(canFilterByAccount && onlyCurrentAccount) },
            ) {
                Text("Импортировать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(LocaleController.getString(R.string.Cancel))
            }
        },
    )
}
