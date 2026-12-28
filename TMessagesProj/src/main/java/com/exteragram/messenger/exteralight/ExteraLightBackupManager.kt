/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.exteragram.messenger.ayulight.AyuLightConfig
import com.exteragram.messenger.exterabox.ExteraBoxController
import com.exteragram.messenger.exteralight.badges.ExteraLightBadgesController
import com.exteragram.messenger.exteralight.chipfolders.ChipFoldersConfig
import com.exteragram.messenger.exteralight.modularsections.ModularSectionsConfig
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.InternalPathGuard
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import java.io.File
import java.lang.ref.WeakReference
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object ExteraLightBackupManager {

    private const val BACKUP_VERSION = 1
    const val REQUEST_PICK_BACKUP = 0x4C42
    private const val MAX_BACKUP_BYTES = 8 * 1024 * 1024
    private const val MIN_PASSWORD_LEN = 8
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val TAG_LEN_BITS = 128

    private var activeSheetRef: WeakReference<BackupSheet>? = null

    fun createEncryptedBackup(password: String): String {
        val payload = JSONObject().apply {
            put("v", BACKUP_VERSION)
            put("createdAt", System.currentTimeMillis())
            put("style", ExteraLightStyleConfig.exportToJson())
            put("chipfolders", ChipFoldersConfig.exportToJson())
            put("modularsections", ModularSectionsConfig.exportToJson())
            put("ayulight", AyuLightConfig.exportToJson())
            put("exterabox", ExteraBoxController.getInstance().exportStateJsonForBackup())
            put("badges", ExteraLightBadgesController.exportStateJsonForBackup())
            put("nowPlayingSyncBio", NowPlayingManager.syncBioEnabled)
        }.toString().toByteArray(Charsets.UTF_8)

        val rng = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LEN_BITS, iv))
        val encrypted = cipher.doFinal(payload)

        return JSONObject().apply {
            put("format", "exteralight-backup")
            put("v", BACKUP_VERSION)
            put("kdf", "PBKDF2WithHmacSHA256")
            put("iter", PBKDF2_ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }.toString()
    }

    fun restoreEncryptedBackup(envelopeText: String, password: String): Result<String> {
        return try {
            val env = JSONObject(envelopeText.trim())
            if (env.optString("format") != "exteralight-backup") {
                return Result.failure(IllegalArgumentException("Неверный формат файла бэкапа"))
            }
            if (env.optString("kdf") != "PBKDF2WithHmacSHA256") {
                return Result.failure(IllegalArgumentException("Неподдерживаемый алгоритм шифрования бэкапа"))
            }
            val iter = env.optInt("iter", PBKDF2_ITERATIONS).coerceIn(10_000, 500_000)
            val salt = Base64.decode(env.getString("salt"), Base64.NO_WRAP)
            val iv = Base64.decode(env.getString("iv"), Base64.NO_WRAP)
            val data = Base64.decode(env.getString("data"), Base64.NO_WRAP)
            if (salt.size != SALT_LEN || iv.size != IV_LEN) {
                return Result.failure(IllegalArgumentException("Повреждённые параметры шифрования бэкапа"))
            }
            val key = deriveKey(password, salt, iter)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LEN_BITS, iv))
            val plain = String(cipher.doFinal(data), Charsets.UTF_8)
            val payload = JSONObject(plain)

            val restoredParts = ArrayList<String>()
            val prevFontId = ExteraLightStyleConfig.customFontId
            payload.optJSONObject("style")?.let {
                ExteraLightStyleConfig.importFromJson(it)
                if (ExteraLightStyleConfig.customFontId != prevFontId) {
                    AndroidUtilities.runOnUIThread {
                        ExteraFontManager.clearVariantCache()
                        AndroidUtilities.clearTypefaceCache()
                    }
                }
                restoredParts.add("Стиль")
            }
            payload.optJSONObject("chipfolders")?.let {
                ChipFoldersConfig.importFromJson(it)
                restoredParts.add("Чипсы папок")
            }
            payload.optJSONObject("modularsections")?.let {
                ModularSectionsConfig.importFromJson(it)
                restoredParts.add("Модульные секции")
            }
            payload.optJSONObject("ayulight")?.let {
                AyuLightConfig.importFromJson(it)
                restoredParts.add("AyuLight")
            }
            val boxJson = payload.optString("exterabox", "")
            if (boxJson.isNotBlank() && ExteraBoxController.getInstance().importStateJsonFromBackup(boxJson)) {
                restoredParts.add("Monarch")
            }
            val badgesJson = payload.optString("badges", "")
            if (badgesJson.isNotBlank() && ExteraLightBadgesController.importStateJsonFromBackup(badgesJson)) {
                restoredParts.add("Бейджи")
            }
            if (payload.has("nowPlayingSyncBio")) {
                val syncBio = payload.optBoolean("nowPlayingSyncBio", false)
                AndroidUtilities.runOnUIThread {
                    NowPlayingManager.syncBioEnabled = syncBio
                }
            }
            val parts = restoredParts.toMutableList()
            if (parts.contains("Monarch")) {
                parts[parts.indexOf("Monarch")] = "Monarch (выключен, включите вручную)"
            }
            Result.success(if (parts.isEmpty()) "Готово" else parts.joinToString(" · "))
        } catch (e: javax.crypto.AEADBadTagException) {
            Result.failure(IllegalArgumentException("Неверный пароль или повреждённый бэкап"))
        } catch (t: Throwable) {
            FileLog.e("ExteraLightBackupManager: restore failed", t)
            Result.failure(t)
        }
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }

    fun showBackupSheet(fragment: BaseFragment) {
        if (fragment.parentActivity == null) return
        val sheet = BackupSheet(fragment, initialImportEnvelope = null)
        activeSheetRef = WeakReference(sheet)
        fragment.showDialog(sheet)
    }

    private fun shareBackupFile(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, ApplicationLoader.getApplicationId() + ".provider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Сохранить или отправить бэкап exteraLight"))
        } catch (t: Throwable) {
            FileLog.e("ExteraLightBackupManager: share failed", t)
        }
    }

    private fun pickBackupFile(fragment: BaseFragment) {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            fragment.startActivityForResult(intent, REQUEST_PICK_BACKUP)
        } catch (t: Throwable) {
            FileLog.e("ExteraLightBackupManager: picker failed", t)
            BulletinFactory.of(fragment).createErrorBulletin("Не удалось открыть выбор файла").show()
        }
    }

    /** Call from the fragment's onActivityResultFragment; returns true if the result was ours. */
    fun handleActivityResult(fragment: BaseFragment, requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_PICK_BACKUP) return false
        val uri = data?.data
        if (resultCode != android.app.Activity.RESULT_OK || uri == null) return true
        val weakFrag = WeakReference(fragment)
        Utilities.globalQueue.postRunnable {
            val ctx = ApplicationLoader.applicationContext
            val raw = try {
                if ("file".equals(uri.scheme, ignoreCase = true) &&
                    InternalPathGuard.isBlockedInternalPath(ctx, uri.path)
                ) {
                    null
                } else {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_BACKUP_BYTES) throw IllegalStateException("too big")
                            out.write(buf, 0, n)
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                }
            } catch (_: Throwable) {
                null
            }
            AndroidUtilities.runOnUIThread {
                val frag = weakFrag.get() ?: return@runOnUIThread
                if (frag.isFinished || frag.fragmentView == null || frag.parentActivity == null) {
                    return@runOnUIThread
                }
                if (raw.isNullOrBlank() || !raw.contains("exteralight-backup")) {
                    BulletinFactory.of(frag).createErrorBulletin("Файл не похож на бэкап exteraLight").show()
                } else {
                    val existing = activeSheetRef?.get()
                    if (existing != null && existing.isShowing) {
                        existing.openImportPassword(raw)
                    } else {
                        val sheet = BackupSheet(frag, initialImportEnvelope = raw)
                        activeSheetRef = WeakReference(sheet)
                        frag.showDialog(sheet)
                    }
                }
            }
        }
        return true
    }

    private sealed interface BackupDialogState {
        data object None : BackupDialogState
        data object ExportPassword : BackupDialogState
        data class ImportPassword(val envelope: String) : BackupDialogState
        data class SavedFilesPicker(val files: List<File>) : BackupDialogState
    }

    private class BackupSheet(
        private val fragment: BaseFragment,
        initialImportEnvelope: String?,
    ) : ExteraComposeBottomSheet(fragment, needFocus = true) {

        private var dialogState by mutableStateOf<BackupDialogState>(
            if (initialImportEnvelope != null) BackupDialogState.ImportPassword(initialImportEnvelope)
            else BackupDialogState.None,
        )
        private var busy by mutableStateOf(false)

        fun openImportPassword(envelope: String) {
            dialogState = BackupDialogState.ImportPassword(envelope)
        }

        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
        @Composable
        override fun SheetContent() {
            val scheme = MaterialTheme.colorScheme
            val bottomInset = LocalExteraSafeInsets.current.bottom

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
                            .clip(RoundedPolygonShape(MaterialShapes.Cookie9Sided))
                            .background(scheme.primaryContainer),
                    ) {
                        if (busy) {
                            LoadingIndicator(
                                color = scheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            Icon(
                                imageVector = ExteraIcons.Backup,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Зашифрованный бэкап",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "PBKDF2 + AES-256-GCM · Зашифрованные бэкапы всех настроек exteraLight",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                ExteraSegmentedSection {
                    ExteraSegmentedRow(
                        title = "Экспортировать бэкап",
                        subtitle = "Создать .elbak\u00A0файл",
                        icon = ExteraIcons.UploadFile,
                        trailingText = "AES-256",
                        trailingAccent = true,
                        index = 0,
                        count = 4,
                        onClick = {
                            if (!busy) dialogState = BackupDialogState.ExportPassword
                        },
                    )
                    ExteraSegmentedRow(
                        title = "Восстановить из буфера обмена",
                        subtitle = "Вставить зашифрованный конверт из буфера",
                        icon = ExteraIcons.ContentPaste,
                        index = 1,
                        count = 4,
                        onClick = {
                            if (!busy) {
                                val act = fragment.parentActivity ?: return@ExteraSegmentedRow
                                val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                val clipData = cm?.primaryClip
                                val clip = if (clipData != null && clipData.itemCount > 0) {
                                    clipData.getItemAt(0)?.coerceToText(act)?.toString()?.trim().orEmpty()
                                } else {
                                    ""
                                }
                                if (clip.isEmpty() || !clip.contains("exteralight-backup")) {
                                    if (!fragment.isFinished && fragment.fragmentView != null) {
                                        BulletinFactory.of(fragment)
                                            .createErrorBulletin("В буфере обмена не найден бэкап exteraLight")
                                            .show()
                                    }
                                } else {
                                    dialogState = BackupDialogState.ImportPassword(clip)
                                }
                            }
                        },
                    )
                    ExteraSegmentedRow(
                        title = "Выбрать файл .elbak…",
                        subtitle = "Открыть системный проводник",
                        icon = ExteraIcons.FolderOpen,
                        index = 2,
                        count = 4,
                        onClick = {
                            if (!busy) pickBackupFile(fragment)
                        },
                    )
                    ExteraSegmentedRow(
                        title = "Ранее созданные файлы",
                        subtitle = "Сохранённые .elbak на этом устройстве",
                        icon = ExteraIcons.History,
                        index = 3,
                        count = 4,
                        onClick = {
                            if (!busy) {
                                busy = true
                                val weakSelf = WeakReference(this@BackupSheet)
                                val weakFrag = WeakReference(fragment)
                                Utilities.globalQueue.postRunnable {
                                    val dir = File(
                                        ApplicationLoader.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                                            ?: ApplicationLoader.applicationContext.cacheDir,
                                        "backups",
                                    )
                                    val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".elbak") }
                                        ?.sortedByDescending { it.lastModified() }
                                        ?: emptyList()
                                    AndroidUtilities.runOnUIThread {
                                        val self = weakSelf.get() ?: return@runOnUIThread
                                        self.busy = false
                                        val frag = weakFrag.get()
                                        if (files.isEmpty()) {
                                            if (frag != null && !frag.isFinished && frag.fragmentView != null && frag.parentActivity != null) {
                                                BulletinFactory.of(frag)
                                                    .createSimpleBulletin(
                                                        R.raw.info,
                                                        "Сохранённых .elbak файлов пока нет. Можно восстановить из буфера обмена.",
                                                    )
                                                    .show()
                                            }
                                        } else {
                                            self.dialogState = BackupDialogState.SavedFilesPicker(files)
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
            }

            when (val st = dialogState) {
                is BackupDialogState.ExportPassword -> {
                    PasswordEntryDialog(
                        title = "Создать бэкап",
                        description = "Включает Monarch (серверы и подписки), AyuLight, стиль MD3 и локальные бейджи. Задайте пароль шифрования (минимум $MIN_PASSWORD_LEN символов):",
                        confirmLabel = "Зашифровать",
                        minLength = MIN_PASSWORD_LEN,
                        onDismiss = { dialogState = BackupDialogState.None },
                        onConfirm = { pwd ->
                            dialogState = BackupDialogState.None
                            busy = true
                            val weakSelf = WeakReference(this@BackupSheet)
                            val weakFrag = WeakReference(fragment)
                            Utilities.globalQueue.postRunnable {
                                try {
                                    val encrypted = createEncryptedBackup(pwd)
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                    val fileName = "exteralight_backup_$stamp.elbak"
                                    val outDir = File(
                                        ApplicationLoader.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                                            ?: ApplicationLoader.applicationContext.cacheDir,
                                        "backups",
                                    ).apply { mkdirs() }
                                    val outFile = File(outDir, fileName)
                                    outFile.writeText(encrypted, Charsets.UTF_8)
                                    AndroidUtilities.runOnUIThread {
                                        weakSelf.get()?.busy = false
                                        val frag = weakFrag.get() ?: return@runOnUIThread
                                        val act = frag.parentActivity
                                        if (act != null && !frag.isFinished) shareBackupFile(act, outFile)
                                        if (!frag.isFinished && frag.fragmentView != null && act != null) {
                                            BulletinFactory.of(frag).createSuccessBulletin("Бэкап создан").show()
                                        }
                                    }
                                } catch (t: Throwable) {
                                    FileLog.e("ExteraLightBackupManager: export failed", t)
                                    AndroidUtilities.runOnUIThread {
                                        weakSelf.get()?.busy = false
                                        val frag = weakFrag.get() ?: return@runOnUIThread
                                        if (!frag.isFinished && frag.fragmentView != null && frag.parentActivity != null) {
                                            BulletinFactory.of(frag).createErrorBulletin("Ошибка экспорта: ${t.message}").show()
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
                is BackupDialogState.ImportPassword -> {
                    PasswordEntryDialog(
                        title = "Восстановить бэкап",
                        description = "Введите пароль для расшифровки файла бэкапа exteraLight:",
                        confirmLabel = "Восстановить",
                        minLength = 1,
                        onDismiss = { dialogState = BackupDialogState.None },
                        onConfirm = { pwd ->
                            dialogState = BackupDialogState.None
                            busy = true
                            val weakSelf = WeakReference(this@BackupSheet)
                            val weakFrag = WeakReference(fragment)
                            Utilities.globalQueue.postRunnable {
                                val res = restoreEncryptedBackup(st.envelope, pwd)
                                AndroidUtilities.runOnUIThread {
                                    val self = weakSelf.get()
                                    self?.busy = false
                                    val frag = weakFrag.get()
                                    val canShow = frag != null && !frag.isFinished && frag.fragmentView != null && frag.parentActivity != null
                                    res.onSuccess { parts ->
                                        if (canShow) {
                                            BulletinFactory.of(frag!!).createSuccessBulletin("Восстановлено: $parts").show()
                                        }
                                        self?.dismiss()
                                    }.onFailure { err ->
                                        if (canShow) {
                                            BulletinFactory.of(frag!!)
                                                .createErrorBulletin(err.message ?: "Ошибка расшифровки")
                                                .show()
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
                is BackupDialogState.SavedFilesPicker -> {
                    AlertDialog(
                        onDismissRequest = { dialogState = BackupDialogState.None },
                        title = { Text("Выберите файл бэкапа") },
                        text = {
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                st.files.forEach { file ->
                                    Surface(
                                        onClick = {
                                            dialogState = BackupDialogState.None
                                            busy = true
                                            val weakSelf = WeakReference(this@BackupSheet)
                                            val weakFrag = WeakReference(fragment)
                                            Utilities.globalQueue.postRunnable {
                                                val raw = runCatching {
                                                    if (InternalPathGuard.isBlockedInternalPath(ApplicationLoader.applicationContext, file.path)) null
                                                    else if (file.length() > MAX_BACKUP_BYTES) null
                                                    else file.readText(Charsets.UTF_8)
                                                }.getOrNull()
                                                AndroidUtilities.runOnUIThread {
                                                    val self = weakSelf.get() ?: return@runOnUIThread
                                                    self.busy = false
                                                    if (raw.isNullOrBlank()) {
                                                        val frag = weakFrag.get()
                                                        if (frag != null && !frag.isFinished && frag.fragmentView != null && frag.parentActivity != null) {
                                                            BulletinFactory.of(frag)
                                                                .createErrorBulletin("Не удалось прочитать файл")
                                                                .show()
                                                        }
                                                    } else {
                                                        self.dialogState = BackupDialogState.ImportPassword(raw)
                                                    }
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { dialogState = BackupDialogState.None }) {
                                Text(LocaleController.getString(R.string.Cancel))
                            }
                        },
                    )
                }
                BackupDialogState.None -> Unit
            }
        }
    }
}

@Composable
private fun PasswordEntryDialog(
    title: String,
    description: String,
    confirmLabel: String,
    minLength: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(ExteraIcons.Lock, contentDescription = null) },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorText = null
                    },
                    label = { Text("Пароль") },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { err -> { Text(err) } },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) ExteraIcons.VisibilityOff else ExteraIcons.Visibility,
                                contentDescription = if (visible) "Скрыть" else "Показать",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = password.length >= minLength,
                onClick = {
                    if (password.length < minLength) {
                        errorText = "Минимум $minLength символов"
                    } else {
                        onConfirm(password)
                    }
                },
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(LocaleController.getString(R.string.Cancel))
            }
        },
    )
}
