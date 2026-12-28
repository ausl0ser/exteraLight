/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.ayulight

import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraExpandableToggleGrid
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRadioRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSwitchRow
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.ExteraToggleChipSpec
import com.exteragram.messenger.exteralight.compose.ExteraWavySectionDivider
import com.exteragram.messenger.exteralight.compose.MorphPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import com.exteragram.messenger.exteralight.preview.BotPrivacyAndLastSeenPreview
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.DialogObject
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import java.lang.ref.WeakReference

class AyuLightPreferencesActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "AyuLight"
    private var statsCache by mutableStateOf<AyuDbStats?>(null)

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!AyuLightDbTransferManager.handleActivityResult(this, requestCode, resultCode, data)) {
            super.onActivityResultFragment(requestCode, resultCode, data)
        }
    }

    private fun loadStats() {
        val account = currentAccount
        val weakSelf = WeakReference(this)
        Utilities.globalQueue.postRunnable {
            val stats = runCatching { AyuLightDatabase.getInstance(account).getStatsSync() }.getOrNull()
            AndroidUtilities.runOnUIThread {
                val frag = weakSelf.get() ?: return@runOnUIThread
                if (frag.isFinishing || frag.isFinished || frag.parentActivity == null || frag.fragmentView == null) return@runOnUIThread
                if (stats != null) frag.statsCache = stats
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        var uiTick by remember { mutableIntStateOf(0) }
        var showTimerDialog by remember { mutableStateOf(false) }
        var showFoldersDialog by remember { mutableStateOf(false) }
        var showChatsDialog by remember { mutableStateOf(false) }
        var showRetentionDialog by remember { mutableStateOf(false) }
        var showMaxSizeDialog by remember { mutableStateOf(false) }
        var showDeletedMarkDialog by remember { mutableStateOf(false) }
        var showClearConfirm by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            loadStats()
        }

        DisposableEffect(Unit) {
            val weakSelf = WeakReference(this@AyuLightPreferencesActivity)
            val delegate = NotificationCenter.NotificationCenterDelegate { id, _, _ ->
                if (id == AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED) {
                    val self = weakSelf.get() ?: return@NotificationCenterDelegate
                    if (!self.isFinishing && !self.isFinished && self.fragmentView != null) {
                        uiTick++
                    }
                }
            }
            NotificationCenter.getGlobalInstance().addObserver(delegate, AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED)
            onDispose {
                NotificationCenter.getGlobalInstance().removeObserver(delegate, AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED)
            }
        }

        DisposableEffect(currentAccount) {
            val weakSelf = WeakReference(this@AyuLightPreferencesActivity)
            val delegate = NotificationCenter.NotificationCenterDelegate { id, _, _ ->
                if (id == AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED) {
                    val self = weakSelf.get() ?: return@NotificationCenterDelegate
                    if (!self.isFinishing && !self.isFinished && self.fragmentView != null) {
                        self.loadStats()
                        uiTick++
                    }
                }
            }
            val nc = NotificationCenter.getInstance(currentAccount)
            nc.addObserver(delegate, AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED)
            onDispose {
                nc.removeObserver(delegate, AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED)
            }
        }

        @Suppress("UNUSED_VARIABLE")
        val tick = uiTick
        val ghostActive = AyuLightConfig.isGhostModeActive()
        val timerRemain = AyuLightConfig.getGhostTimerRemainingLabel()
        val exemptChatsCount = AyuLightConfig.getGhostExemptDialogs().size
        val exemptFoldersCount = AyuLightConfig.getGhostExemptFolders().size
        val stats = statsCache

        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val surfaceTokens = MaterialTheme.exteraSurface
        val scheme = MaterialTheme.colorScheme

        val openFoldersDialog = {
            val filters = MessagesController.getInstance(currentAccount).dialogFilters.filter { it != null && !it.isDefault() }
            if (filters.isEmpty()) {
                showInfoBulletin("У вас пока нет созданных папок")
            } else {
                showFoldersDialog = true
            }
        }
        val openChatsDialog = {
            val dialogs = MessagesController.getInstance(currentAccount).getAllDialogs()
            val selected = AyuLightConfig.getGhostExemptDialogs()
            if (dialogs.isEmpty() && selected.isEmpty()) {
                showInfoBulletin("Список чатов пока не загружен")
            } else {
                showChatsDialog = true
            }
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = surfaceTokens.screenBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                LargeFlexibleTopAppBar(
                    title = {
                        Text(
                            text = "AyuLight",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = if (ghostActive) "Режим призрака активен" else "Приватность и история сообщений",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { navigateBack() }) {
                            Icon(
                                imageVector = ExteraIcons.ArrowBack,
                                contentDescription = LocaleController.getString(R.string.Back),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = surfaceTokens.topBarContainer,
                        scrolledContainerColor = surfaceTokens.topBarScrolledContainer,
                    ),
                    windowInsets = rememberExteraTopBarWindowInsets(),
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { innerPadding ->
            val contentPad = rememberExteraContentPadding(
                extraTop = innerPadding.calculateTopPadding() + 8.dp,
                extraBottom = 24.dp,
                horizontal = 16.dp,
            )
            LazyColumn(
                contentPadding = contentPad,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "hero") {
                    AyuHeroCard(
                        ghostOn = ghostActive,
                        timerRemain = timerRemain,
                        stats = stats,
                        onToggleGhost = {
                            AyuLightConfig.toggleGhostMode()
                            uiTick++
                        },
                        onPickTimer = { minutes ->
                            if (minutes < 0) AyuLightConfig.clearGhostTimer()
                            else AyuLightConfig.enableGhostModeForMinutes(minutes)
                            uiTick++
                        },
                    )
                }

                item(key = "quick_strip") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AyuQuickTile(
                            icon = ExteraIcons.VisibilityOff,
                            label = if (ghostActive) "Призрак" else "Обычный",
                            highlighted = ghostActive,
                            onClick = {
                                AyuLightConfig.toggleGhostMode()
                                uiTick++
                            },
                            modifier = Modifier.weight(1f),
                        )
                        AyuQuickTile(
                            icon = ExteraIcons.Timer,
                            label = timerRemain ?: "Таймер",
                            highlighted = timerRemain != null,
                            onClick = { showTimerDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                        AyuQuickTile(
                            icon = ExteraIcons.Folder,
                            label = "Исключения",
                            highlighted = exemptChatsCount > 0 || exemptFoldersCount > 0,
                            onClick = openFoldersDialog,
                            modifier = Modifier.weight(1f),
                        )
                        AyuQuickTile(
                            icon = ExteraIcons.DeleteSweep,
                            label = "Очистить",
                            highlighted = false,
                            onClick = { showClearConfirm = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                item(key = "divider") {
                    ExteraWavySectionDivider(active = ghostActive)
                }

                item(key = "ghost_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Режим призрака",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        ExteraExpandableToggleGrid(
                            items = listOf(
                                ExteraToggleChipSpec(
                                    id = "dont_read_msg",
                                    icon = ExteraIcons.ChatBubbleOutline,
                                    label = "Не читать чаты",
                                    checked = AyuLightConfig.ghostDontReadMessages,
                                    info = "Сообщения помечаются прочитанными только локально — собеседник не увидит две галочки.",
                                    onClick = {
                                        AyuLightConfig.ghostDontReadMessages = !AyuLightConfig.ghostDontReadMessages
                                        uiTick++
                                    },
                                ),
                                ExteraToggleChipSpec(
                                    id = "dont_read_stories",
                                    icon = ExteraIcons.Visibility,
                                    label = "Не читать истории",
                                    checked = AyuLightConfig.ghostDontReadStories,
                                    info = "Анонимный просмотр историй: ваш аккаунт не появится в списке просмотров автора.",
                                    onClick = {
                                        AyuLightConfig.ghostDontReadStories = !AyuLightConfig.ghostDontReadStories
                                        uiTick++
                                    },
                                ),
                                ExteraToggleChipSpec(
                                    id = "hide_online",
                                    icon = ExteraIcons.PublicOff,
                                    label = "Скрыть онлайн",
                                    checked = AyuLightConfig.ghostDontSendOnline,
                                    info = "Не отправляет статус «в сети» на сервер Telegram — вы остаётесь в статусе «был(а) недавно».",
                                    onClick = {
                                        AyuLightConfig.ghostDontSendOnline = !AyuLightConfig.ghostDontSendOnline
                                        uiTick++
                                    },
                                ),
                                ExteraToggleChipSpec(
                                    id = "hide_typing",
                                    icon = ExteraIcons.Keyboard,
                                    label = "Скрыть набор",
                                    checked = AyuLightConfig.ghostDontSendTyping,
                                    info = "Скрывает индикаторы «печатает...», записи голосовых сообщений и кружков.",
                                    onClick = {
                                        AyuLightConfig.ghostDontSendTyping = !AyuLightConfig.ghostDontSendTyping
                                        uiTick++
                                    },
                                ),
                            ),
                        )
                    }
                }

                item(key = "ghost_rows") {
                    ExteraSegmentedSection {
                        ExteraSegmentedSwitchRow(
                            title = "Читать при ответе",
                            icon = ExteraIcons.MarkChatRead,
                            checked = AyuLightConfig.ghostMarkReadAfterSend,
                            onCheckedChange = {
                                AyuLightConfig.ghostMarkReadAfterSend = it
                                uiTick++
                            },
                            index = 0,
                            count = 3,
                        )
                        ExteraSegmentedRow(
                            title = "Исключения: чаты",
                            icon = ExteraIcons.Forum,
                            trailingText = if (exemptChatsCount > 0) "$exemptChatsCount" else "Нет",
                            trailingAccent = exemptChatsCount > 0,
                            showChevron = true,
                            index = 1,
                            count = 3,
                            onClick = openChatsDialog,
                        )
                        ExteraSegmentedRow(
                            title = "Исключения: папки",
                            icon = ExteraIcons.Folder,
                            trailingText = if (exemptFoldersCount > 0) "$exemptFoldersCount" else "Нет",
                            trailingAccent = exemptFoldersCount > 0,
                            showChevron = true,
                            index = 2,
                            count = 3,
                            onClick = openFoldersDialog,
                        )
                    }
                }

                item(key = "history_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Сохранение и защита",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        ExteraExpandableToggleGrid(
                            items = listOf(
                                ExteraToggleChipSpec(
                                    id = "save_deleted",
                                    icon = ExteraIcons.Delete,
                                    label = "Удалённые",
                                    checked = AyuLightConfig.saveDeletedMessages,
                                    info = "Сохраняет сообщения, удалённые собеседником, в локальной базе — они останутся видимыми в чате.",
                                    onClick = {
                                        AyuLightConfig.saveDeletedMessages = !AyuLightConfig.saveDeletedMessages
                                        uiTick++
                                    },
                                ),
                                ExteraToggleChipSpec(
                                    id = "save_ttl",
                                    icon = ExteraIcons.PhotoLibrary,
                                    label = "TTL медиа",
                                    checked = AyuLightConfig.saveTtlMedia,
                                    info = "Не удаляет самоуничтожающиеся фото и видео с таймером после просмотра.",
                                    onClick = {
                                        AyuLightConfig.saveTtlMedia = !AyuLightConfig.saveTtlMedia
                                        uiTick++
                                    },
                                ),
                                ExteraToggleChipSpec(
                                    id = "save_edits",
                                    icon = ExteraIcons.History,
                                    label = "Правки",
                                    checked = AyuLightConfig.saveEditHistory,
                                    info = "Записывает прошлые версии отредактированных сообщений и показывает подробный diff изменений.",
                                    onClick = {
                                        AyuLightConfig.saveEditHistory = !AyuLightConfig.saveEditHistory
                                        uiTick++
                                    },
                                ),
                                ExteraToggleChipSpec(
                                    id = "allow_protected",
                                    icon = ExteraIcons.ContentCopy,
                                    label = "Снять запреты",
                                    checked = AyuLightConfig.allowSaveProtected,
                                    info = "Разрешает копирование текста, сохранение медиа и пересылку в каналах и чатах с защитой контента.",
                                    onClick = {
                                        AyuLightConfig.allowSaveProtected = !AyuLightConfig.allowSaveProtected
                                        uiTick++
                                    },
                                ),
                            ),
                        )
                    }
                }

                item(key = "display_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Отображение и база",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        ExteraExpandableToggleGrid(
                            items = listOf(
                                ExteraToggleChipSpec(
                                    id = "show_mark",
                                    icon = ExteraIcons.Info,
                                    label = "Метка",
                                    checked = AyuLightConfig.showDeletedMark,
                                    info = "Добавляет аккуратную подпись рядом со временем у сообщений, которые собеседник удалил.",
                                    onClick = {
                                        AyuLightConfig.showDeletedMark = !AyuLightConfig.showDeletedMark
                                        uiTick++
                                    },
                                ),
                                ExteraToggleChipSpec(
                                    id = "translucent",
                                    icon = ExteraIcons.VisibilityOff,
                                    label = "Приглушать",
                                    checked = AyuLightConfig.translucentDeletedMessages,
                                    info = "Делает сохранённые удалённые сообщения слегка полупрозрачными, чтобы визуально отличать их в ленте.",
                                    onClick = {
                                        AyuLightConfig.translucentDeletedMessages = !AyuLightConfig.translucentDeletedMessages
                                        uiTick++
                                    },
                                ),
                            ),
                        )
                    }
                }

                item(key = "history_rows") {
                    val retDays = AyuLightConfig.historyRetentionDays
                    val maxMb = AyuLightConfig.historyMaxSizeMb
                    data class HRow(
                        val icon: ImageVector,
                        val title: String,
                        val value: String,
                        val subtitle: String? = null,
                        val onClick: () -> Unit,
                    )
                    val rows = buildList {
                        if (AyuLightConfig.showDeletedMark) {
                            add(HRow(ExteraIcons.Edit, "Текст метки", AyuLightConfig.deletedMarkText) { showDeletedMarkDialog = true })
                        }
                        add(
                            HRow(
                                ExteraIcons.AutoDelete,
                                "Хранить историю",
                                if (retDays > 0) "$retDays дн." else "Всегда",
                            ) { showRetentionDialog = true },
                        )
                        add(
                            HRow(
                                ExteraIcons.Storage,
                                "Лимит базы",
                                if (maxMb > 0) "$maxMb МБ" else "Без лимита",
                            ) { showMaxSizeDialog = true },
                        )
                        add(
                            HRow(
                                icon = ExteraIcons.Backup,
                                title = "Экспорт и импорт базы",
                                value = stats?.let { "${it.deletedCount + it.editHistoryCount}" } ?: ".db",
                                subtitle = "Форматы AyuGram и AyuLight",
                            ) {
                                AyuLightDbTransferManager.showSheet(this@AyuLightPreferencesActivity)
                            },
                        )
                    }
                    ExteraSegmentedSection {
                        rows.forEachIndexed { idx, row ->
                            ExteraSegmentedRow(
                                title = row.title,
                                subtitle = row.subtitle,
                                icon = row.icon,
                                trailingText = row.value,
                                showChevron = true,
                                index = idx,
                                count = rows.size,
                                onClick = row.onClick,
                            )
                        }
                    }
                }

                item(key = "privacy_extra") {
                    val privacyLabel = BotPrivacyRouter.getPrivacyAccountLabel()
                    val botPrivacyUserId = AyuLightConfig.botPrivacyUserId
                    val botPrivacyAlwaysAsk = AyuLightConfig.botPrivacyAlwaysAsk
                    val showOwnLastSeen = AyuLightConfig.showOwnLastSeen
                    val hasPrivacyAccount = botPrivacyUserId != 0L
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = scheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            BotPrivacyAndLastSeenPreview(
                                botPrivacyActive = botPrivacyUserId != 0L || botPrivacyAlwaysAsk,
                                privacyLabel = privacyLabel,
                                ghostActive = ghostActive,
                                showOwnLastSeen = showOwnLastSeen,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        ExteraSegmentedSection(title = "Боты и статус") {
                            ExteraSegmentedRow(
                                title = "Приватный аккаунт для ботов",
                                subtitle = "Новые боты и Mini Apps будут открываться в выбранном аккаунте",
                                icon = ExteraIcons.Security,
                                trailingText = privacyLabel,
                                trailingAccent = hasPrivacyAccount,
                                showChevron = true,
                                index = 0,
                                count = 3,
                                onClick = {
                                    val weakSelf = WeakReference(this@AyuLightPreferencesActivity)
                                    PrivacyAccountPickerSheet(
                                        hostFragment = this@AyuLightPreferencesActivity,
                                        currentAccount = currentAccount,
                                        onPicked = { selectedUserId ->
                                            AyuLightConfig.botPrivacyUserId = selectedUserId
                                            AndroidUtilities.runOnUIThread {
                                                val frag = weakSelf.get() ?: return@runOnUIThread
                                                if (frag.isFinishing || frag.isFinished || frag.parentActivity == null || frag.fragmentView == null) return@runOnUIThread
                                                uiTick++
                                            }
                                        },
                                    ).show()
                                },
                            )
                            ExteraSegmentedSwitchRow(
                                title = "Всегда спрашивать аккаунт",
                                subtitle = "Для новых ботов и Mini Apps",
                                icon = ExteraIcons.Devices,
                                checked = botPrivacyAlwaysAsk,
                                onCheckedChange = {
                                    AyuLightConfig.botPrivacyAlwaysAsk = it
                                    uiTick++
                                },
                                index = 1,
                                count = 3,
                            )
                            ExteraSegmentedSwitchRow(
                                title = "Показывать свой последний онлайн",
                                subtitle = "В своём профиле вместо «в сети»",
                                icon = ExteraIcons.Schedule,
                                checked = showOwnLastSeen,
                                onCheckedChange = {
                                    AyuLightConfig.showOwnLastSeen = it
                                    uiTick++
                                },
                                index = 2,
                                count = 3,
                            )
                        }
                    }
                }
            }
        }

        if (showTimerDialog) {
            AyuGhostTimerDialog(
                onDismiss = { showTimerDialog = false },
                onSelect = { minutes ->
                    if (minutes < 0) AyuLightConfig.clearGhostTimer()
                    else AyuLightConfig.enableGhostModeForMinutes(minutes)
                    uiTick++
                    showTimerDialog = false
                },
            )
        }

        if (showFoldersDialog) {
            val filters = MessagesController.getInstance(currentAccount).dialogFilters.filter { it != null && !it.isDefault() }
            if (filters.isNotEmpty()) {
                ExemptFoldersDialog(
                    filters = filters,
                    selectedIds = AyuLightConfig.getGhostExemptFolders(),
                    onToggle = { folder ->
                        val added = AyuLightConfig.toggleGhostExemptFolder(folder.id)
                        showInfoBulletin(
                            if (added) "Папка «${folder.name}» добавлена в исключения"
                            else "Папка «${folder.name}» убрана из исключений",
                        )
                        uiTick++
                    },
                    onDismiss = { showFoldersDialog = false },
                )
            }
        }

        if (showChatsDialog) {
            val selectedIds = AyuLightConfig.getGhostExemptDialogs()
            val dialogIds = (selectedIds.toList() + MessagesController.getInstance(currentAccount).getAllDialogs().take(40).map { it.id }).distinct()
            if (dialogIds.isNotEmpty()) {
                ExemptChatsDialog(
                    currentAccount = currentAccount,
                    dialogIds = dialogIds,
                    selectedIds = selectedIds,
                    onToggle = { did ->
                        val added = AyuLightConfig.toggleGhostExemptDialog(did)
                        val name = DialogObject.getName(currentAccount, did) ?: "Чат"
                        showInfoBulletin(
                            if (added) "«$name» добавлен в исключения"
                            else "«$name» убран из исключений",
                        )
                        uiTick++
                    },
                    onResetAll = {
                        AyuLightConfig.setGhostExemptDialogs(emptySet())
                        uiTick++
                    },
                    onDismiss = { showChatsDialog = false },
                )
            }
        }

        if (showRetentionDialog) {
            RetentionDaysDialog(
                current = AyuLightConfig.historyRetentionDays,
                onDismiss = { showRetentionDialog = false },
                onSelect = { days ->
                    AyuLightConfig.historyRetentionDays = days
                    AyuLightDatabase.getInstance(currentAccount).applyRetentionPolicyAsync { loadStats() }
                    uiTick++
                    showRetentionDialog = false
                },
            )
        }

        if (showMaxSizeDialog) {
            MaxSizeDialog(
                current = AyuLightConfig.historyMaxSizeMb,
                onDismiss = { showMaxSizeDialog = false },
                onSelect = { mb ->
                    AyuLightConfig.historyMaxSizeMb = mb
                    AyuLightDatabase.getInstance(currentAccount).applyRetentionPolicyAsync { loadStats() }
                    uiTick++
                    showMaxSizeDialog = false
                },
            )
        }

        if (showDeletedMarkDialog) {
            DeletedMarkDialog(
                initial = AyuLightConfig.deletedMarkText,
                onDismiss = { showDeletedMarkDialog = false },
                onSave = { text ->
                    AyuLightConfig.deletedMarkText = text.ifEmpty { "удалено" }
                    uiTick++
                    showDeletedMarkDialog = false
                },
            )
        }

        if (showClearConfirm) {
            val weakSelf = WeakReference(this)
            AlertDialog(
                onDismissRequest = { showClearConfirm = false },
                icon = { Icon(ExteraIcons.DeleteSweep, contentDescription = null) },
                title = { Text("Очистить историю AyuLight?") },
                text = { Text("Все сохранённые метки удалённых сообщений и история редактирований будут удалены.") },
                confirmButton = {
                    Button(
                        onClick = {
                            showClearConfirm = false
                            AyuLightDatabase.getInstance(currentAccount).clearAll {
                                AndroidUtilities.runOnUIThread {
                                    val frag = weakSelf.get() ?: return@runOnUIThread
                                    if (frag.isFinishing || frag.isFinished || frag.parentActivity == null || frag.fragmentView == null) return@runOnUIThread
                                    frag.loadStats()
                                    frag.showSuccessBulletin("История AyuLight очищена")
                                }
                            }
                        },
                    ) {
                        Text("Очистить")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirm = false }) {
                        Text(LocaleController.getString(R.string.Cancel))
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AyuHeroCard(
    ghostOn: Boolean,
    timerRemain: String?,
    stats: AyuDbStats?,
    onToggleGhost: () -> Unit,
    onPickTimer: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val surfaceTokens = MaterialTheme.exteraSurface
    val containerColor by animateColorAsState(
        targetValue = if (ghostOn) {
            scheme.primaryContainer.copy(alpha = 0.42f).compositeOver(surfaceTokens.screenBackground)
        } else {
            surfaceTokens.cardContainer
        },
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "ayuHeroBg",
    )
    val morphProgress by animateFloatAsState(
        targetValue = if (ghostOn) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "ayuHeroMorph",
    )
    val morph = remember { Morph(MaterialShapes.Square, MaterialShapes.Ghostish) }
    val spinDegState = if (ghostOn) {
        val infinite = rememberInfiniteTransition(label = "ayuSpin")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ayuSpinDeg",
        )
    } else {
        null
    }
    val shape = MorphPolygonShape(morph, morphProgress, 0f)
    var timerMenuOpen by remember { mutableStateOf(false) }

    Surface(
        onClick = onToggleGhost,
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (ghostOn) "Режим призрака · Активен" else "Режим призрака · Выкл",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = scheme.onSurface,
                    )
                    val sub = when {
                        ghostOn && timerRemain != null -> "Таймер: $timerRemain · локальное чтение"
                        ghostOn -> "Локальное чтение, скрытый онлайн и набор"
                        else -> "Нажмите для мгновенного включения"
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ghostOn) scheme.primary else scheme.onSurfaceVariant,
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .clickable(onClick = onToggleGhost),
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                rotationZ = spinDegState?.value ?: 0f
                            }
                            .clip(shape)
                            .background(if (ghostOn) scheme.primary else scheme.surfaceContainerHighest),
                    )
                    Icon(
                        imageVector = if (ghostOn) ExteraIcons.VisibilityOff else ExteraIcons.Visibility,
                        contentDescription = null,
                        tint = if (ghostOn) scheme.onPrimary else scheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                ExteraStatusPill(
                    text = "Удалённых: ${stats?.deletedCount ?: 0}",
                    containerColor = if (ghostOn) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                    contentColor = if (ghostOn) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                )
                ExteraStatusPill(
                    text = "Правок: ${stats?.editHistoryCount ?: 0}",
                    containerColor = if (ghostOn) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                    contentColor = if (ghostOn) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                )
                ExteraStatusPill(
                    text = if (AyuLightConfig.allowSaveProtected) "Защита: Снята" else "Защита: Обыч.",
                    containerColor = if (ghostOn) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                    contentColor = if (ghostOn) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                )
            }

            val strokePx = with(LocalDensity.current) { 2.6.dp.toPx() }
            LinearWavyProgressIndicator(
                progress = { 1f },
                color = if (ghostOn) scheme.primary else scheme.outlineVariant,
                trackColor = scheme.surfaceContainerHighest,
                stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                wavelength = 24.dp,
                amplitude = { if (ghostOn) 0.85f else 0f },
                modifier = Modifier.fillMaxWidth(),
            )

            Box {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.LeadingButton(
                            onClick = onToggleGhost,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (ghostOn) scheme.secondaryContainer else scheme.primary,
                                contentColor = if (ghostOn) scheme.onSecondaryContainer else scheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = if (ghostOn) ExteraIcons.Visibility else ExteraIcons.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (ghostOn) "Выключить призрак" else "Включить призрак")
                        }
                    },
                    trailingButton = {
                        Box {
                            SplitButtonDefaults.TrailingButton(
                                checked = timerMenuOpen,
                                onCheckedChange = { timerMenuOpen = it },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (ghostOn) scheme.secondaryContainer else scheme.primary,
                                    contentColor = if (ghostOn) scheme.onSecondaryContainer else scheme.onPrimary,
                                ),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.ExpandMore,
                                    contentDescription = "Таймер",
                                    modifier = Modifier.graphicsLayer { rotationZ = if (timerMenuOpen) 180f else 0f },
                                )
                            }
                            DropdownMenu(
                                expanded = timerMenuOpen,
                                onDismissRequest = { timerMenuOpen = false },
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(ExteraIcons.Timer, contentDescription = null) },
                                    text = { Text("На 15 минут") },
                                    onClick = { timerMenuOpen = false; onPickTimer(15) },
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(ExteraIcons.Timer, contentDescription = null) },
                                    text = { Text("На 30 минут") },
                                    onClick = { timerMenuOpen = false; onPickTimer(30) },
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(ExteraIcons.Timer, contentDescription = null) },
                                    text = { Text("На 60 минут") },
                                    onClick = { timerMenuOpen = false; onPickTimer(60) },
                                )
                                if (timerRemain != null) {
                                    DropdownMenuItem(
                                        text = { Text("Сбросить таймер") },
                                        onClick = { timerMenuOpen = false; onPickTimer(-1) },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AyuQuickTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (highlighted) scheme.primaryContainer else MaterialTheme.exteraSurface.cardContainer,
        border = BorderStroke(
            1.dp,
            if (highlighted) scheme.primary.copy(alpha = 0.4f) else scheme.outlineVariant.copy(alpha = 0.45f),
        ),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) scheme.onPrimaryContainer else scheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) scheme.onPrimaryContainer else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AyuGhostTimerDialog(
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val options = remember {
        listOf(
            15 to "Включить на 15 минут",
            30 to "Включить на 30 минут",
            60 to "Включить на 60 минут",
            0 to "Включить без таймера",
            -1 to "Сбросить таймер",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(ExteraIcons.Timer, contentDescription = null) },
        title = {
            Text(
                text = "Таймер режима призрака",
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (minutes, label) ->
                    if (minutes == -1) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    }
                    Surface(
                        onClick = { onSelect(minutes) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LocaleController.getString(R.string.Cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExemptFoldersDialog(
    filters: List<MessagesController.DialogFilter>,
    selectedIds: Set<Int>,
    onToggle: (MessagesController.DialogFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var localSelected by remember(selectedIds) { mutableStateOf(selectedIds) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Исключения: папки (не призрак)") },
        text = {
            Column {
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    filters.forEachIndexed { idx, filter ->
                        val checked = localSelected.contains(filter.id)
                        SegmentedListItem(
                            checked = checked,
                            onCheckedChange = {
                                localSelected = if (checked) localSelected - filter.id else localSelected + filter.id
                                onToggle(filter)
                            },
                            shapes = ListItemDefaults.segmentedShapes(index = idx, count = filters.size),
                            colors = ListItemDefaults.segmentedColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                            trailingContent = {
                                Checkbox(checked = checked, onCheckedChange = null)
                            },
                        ) {
                            Text(filter.name)
                        }
                    }
                }
                HorizontalDivider()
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
private fun ExemptChatsDialog(
    currentAccount: Int,
    dialogIds: List<Long>,
    selectedIds: Set<Long>,
    onToggle: (Long) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    var localSelected by remember(selectedIds) { mutableStateOf(selectedIds) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Исключения: чаты (не призрак)") },
        text = {
            Column {
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    dialogIds.forEachIndexed { idx, did ->
                        val checked = localSelected.contains(did)
                        val name = remember(did) { DialogObject.getName(currentAccount, did) ?: "Чат $did" }
                        SegmentedListItem(
                            checked = checked,
                            onCheckedChange = {
                                localSelected = if (checked) localSelected - did else localSelected + did
                                onToggle(did)
                            },
                            shapes = ListItemDefaults.segmentedShapes(index = idx, count = dialogIds.size),
                            colors = ListItemDefaults.segmentedColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                            trailingContent = {
                                Checkbox(checked = checked, onCheckedChange = null)
                            },
                        ) {
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                HorizontalDivider()
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LocaleController.getString(R.string.Close))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    localSelected = emptySet()
                    onResetAll()
                },
            ) {
                Text("Сбросить все")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RetentionDaysDialog(
    current: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val options = remember {
        listOf(
            0 to "Хранить всегда",
            7 to "7 дней",
            30 to "30 дней",
            90 to "90 дней",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Срок хранения истории AyuLight") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                options.forEachIndexed { idx, (days, label) ->
                    ExteraSegmentedRadioRow(
                        title = label,
                        selected = days == current,
                        onClick = { onSelect(days) },
                        index = idx,
                        count = options.size,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LocaleController.getString(R.string.Cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MaxSizeDialog(
    current: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val options = remember {
        listOf(
            0 to "Без лимита",
            10 to "10 МБ",
            25 to "25 МБ",
            50 to "50 МБ",
            100 to "100 МБ",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Лимит размера базы AyuLight") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                options.forEachIndexed { idx, (mb, label) ->
                    ExteraSegmentedRadioRow(
                        title = label,
                        selected = mb == current,
                        onClick = { onSelect(mb) },
                        index = idx,
                        count = options.size,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LocaleController.getString(R.string.Cancel))
            }
        },
    )
}

@Composable
private fun DeletedMarkDialog(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Текст метки удалённых") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text("Метка") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { onSave(value.trim()) }) {
                Text(LocaleController.getString(R.string.Save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(LocaleController.getString(R.string.Cancel))
            }
        },
    )
}

private class PrivacyAccountPickerSheet(
    hostFragment: com.exteragram.messenger.exteralight.compose.ExteraComposeFragment,
    private val currentAccount: Int,
    private val onPicked: (Long) -> Unit,
) : ExteraComposeBottomSheet(hostFragment) {

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun SheetContent() {
        val scheme = MaterialTheme.colorScheme
        val accounts = remember(currentAccount) { BotPrivacyRouter.getActivatedAccounts(currentAccount) }
        val selectedUserId = AyuLightConfig.botPrivacyUserId
        val totalCount = accounts.size + 1

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = ExteraIcons.Security,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "Приватный аккаунт для ботов",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Хранится Telegram ID аккаунта, поэтому выбор сохраняется при переключении слотов.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                ExteraSegmentedRadioRow(
                    title = "Отключено",
                    subtitle = "Открывать новых ботов в текущем аккаунте",
                    icon = ExteraIcons.Block,
                    selected = selectedUserId == 0L,
                    index = 0,
                    count = totalCount,
                    onClick = {
                        dismiss()
                        onPicked(0L)
                    },
                )
                accounts.forEachIndexed { idx, acc ->
                    val subtitleParts = buildList {
                        if (!acc.username.isNullOrBlank()) add("@${acc.username}")
                        if (acc.isCurrent) add("Текущий")
                    }
                    ExteraSegmentedRadioRow(
                        title = acc.displayName,
                        subtitle = subtitleParts.joinToString(" · ").takeIf { it.isNotEmpty() },
                        icon = ExteraIcons.Face,
                        selected = selectedUserId == acc.userId,
                        index = idx + 1,
                        count = totalCount,
                        onClick = {
                            dismiss()
                            onPicked(acc.userId)
                        },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { dismiss() }) {
                    Text(LocaleController.getString(R.string.Cancel))
                }
            }
        }
    }
}
