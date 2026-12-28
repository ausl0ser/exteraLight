/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.ayulight.AyuDbStats
import com.exteragram.messenger.ayulight.AyuLightConfig
import com.exteragram.messenger.ayulight.AyuLightDatabase
import com.exteragram.messenger.ayulight.AyuLightDbTransferManager
import com.exteragram.messenger.ayulight.AyuLightPreferencesActivity
import com.exteragram.messenger.exterabox.ExteraBoxController
import com.exteragram.messenger.exterabox.ServersPreferencesActivity
import com.exteragram.messenger.exteralight.badges.ExteraLightBadgesActivity
import com.exteragram.messenger.exteralight.badges.ExteraLightBadgesController
import com.exteragram.messenger.exteralight.chipfolders.ChipFoldersConfig
import com.exteragram.messenger.exteralight.chipfolders.ChipFoldersPreferencesActivity
import com.exteragram.messenger.exteralight.modularsections.ModularSectionsConfig
import com.exteragram.messenger.exteralight.modularsections.ModularSectionsPreferencesActivity
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraPressScale
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import com.exteragram.messenger.exteralight.preview.ExteraSmartChatActivity
import com.exteragram.messenger.exteralight.preview.ExteraVisualStudioActivity
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.Utilities
import java.lang.ref.WeakReference

class ExteraLightPreferencesActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "exteraLight"

    private var uiTick by mutableIntStateOf(0)
    private var ayuStats by mutableStateOf<AyuDbStats?>(null)

    private data class HubRowSpec(
        val title: String,
        val subtitle: String,
        val icon: ImageVector,
        val iconContainerColor: Color,
        val iconTint: Color,
        val trailingText: String? = null,
        val trailingAccent: Boolean = false,
        val onClick: () -> Unit,
    )

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!ExteraLightBackupManager.handleActivityResult(this, requestCode, resultCode, data) &&
            !AyuLightDbTransferManager.handleActivityResult(this, requestCode, resultCode, data)
        ) {
            super.onActivityResultFragment(requestCode, resultCode, data)
        }
    }

    override fun onResume() {
        super.onResume()
        uiTick++
        loadAyuStats()
    }

    private fun loadAyuStats() {
        val weakSelf = WeakReference(this)
        val account = currentAccount
        Utilities.globalQueue.postRunnable {
            val stats = runCatching {
                AyuLightDatabase.getInstance(account).getStatsSync()
            }.getOrNull()
            AndroidUtilities.runOnUIThread {
                val self = weakSelf.get() ?: return@runOnUIThread
                if (self.isFinishing || self.isFinished || self.fragmentView == null || self.parentActivity == null) {
                    return@runOnUIThread
                }
                self.ayuStats = stats
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        val ctx = LocalContext.current
        val boxCtrl = remember { ExteraBoxController.getInstance() }
        val account = currentAccount

        DisposableEffect(account) {
            val weakSelf = WeakReference(this@ExteraLightPreferencesActivity)
            val stateListener = object : ExteraBoxController.StateListener {
                override fun onExteraBoxStateChanged() {
                    AndroidUtilities.runOnUIThread {
                        val self = weakSelf.get() ?: return@runOnUIThread
                        if (!self.isFinishing && !self.isFinished && self.fragmentView != null && self.parentActivity != null) {
                            self.uiTick++
                        }
                    }
                }
            }
            val globalNcDelegate = NotificationCenter.NotificationCenterDelegate { _, _, _ ->
                val self = weakSelf.get() ?: return@NotificationCenterDelegate
                if (!self.isFinishing && !self.isFinished && self.fragmentView != null) {
                    self.uiTick++
                }
            }
            val accountNcDelegate = NotificationCenter.NotificationCenterDelegate { _, _, _ ->
                val self = weakSelf.get() ?: return@NotificationCenterDelegate
                if (!self.isFinishing && !self.isFinished && self.fragmentView != null) {
                    self.loadAyuStats()
                }
            }
            val badgesListener = object : ExteraLightBadgesController.StateListener {
                override fun onExtraBadgesUpdated() {
                    AndroidUtilities.runOnUIThread {
                        val self = weakSelf.get() ?: return@runOnUIThread
                        if (!self.isFinishing && !self.isFinished && self.fragmentView != null && self.parentActivity != null) {
                            self.uiTick++
                        }
                    }
                }
            }

            boxCtrl.addListener(stateListener)
            ExteraLightBadgesController.addListener(badgesListener)
            val globalNc = NotificationCenter.getGlobalInstance()
            globalNc.addObserver(globalNcDelegate, AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED)
            globalNc.addObserver(globalNcDelegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
            val accountNc = NotificationCenter.getInstance(account)
            accountNc.addObserver(accountNcDelegate, AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED)

            onDispose {
                boxCtrl.removeListener(stateListener)
                ExteraLightBadgesController.removeListener(badgesListener)
                globalNc.removeObserver(globalNcDelegate, AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED)
                globalNc.removeObserver(globalNcDelegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
                accountNc.removeObserver(accountNcDelegate, AyuLightConfig.NOTIFICATION_AYU_MESSAGES_UPDATED)
            }
        }

        val tick = uiTick
        val boxState = remember(tick) { boxCtrl.getStateSnapshot() }
        val selected = remember(tick) { boxCtrl.getSelectedNode() }
        val isRunningFast = remember(tick) { boxCtrl.isRunning() }
        val pausedByVpn = remember(tick) { boxCtrl.isPausedBySystemVpn() }
        val isBadgesAdmin = remember(currentAccount) {
            ExteraLightBadgesController.isBadgesAdmin(currentAccount)
        }
        val badgesSnap = remember(tick) { ExteraLightBadgesController.getSnapshot() }
        val ghostActive = remember(tick) { AyuLightConfig.isGhostModeActive() }
        val timerRemain = remember(tick, ghostActive) {
            if (ghostActive) AyuLightConfig.getGhostTimerRemainingLabel() else null
        }

        val chipFoldersEnabled = remember(tick) { ChipFoldersConfig.enabled }
        val modularState = remember(tick) { ModularSectionsConfig.getState() }
        val modularEnabled = modularState.applyDrawer || modularState.applyDialogs
        val activeAnimationsCount = remember(tick) {
            var count = 0
            if (ExteraLightStyleConfig.morphingFabEnabled) count++
            if (ExteraLightStyleConfig.morphingCheckboxesEnabled) count++
            if (ExteraLightStyleConfig.expressiveNavIndicatorEnabled) count++
            if (ExteraLightStyleConfig.morphingLoadersEnabled) count++
            count
        }

        val mediaGranted = remember(tick) { NowPlayingManager.isNotificationAccessGranted(ctx) }
        val syncBioEnabled = remember(tick) { NowPlayingManager.syncBioEnabled }
        val wavySeekbarEnabled = remember(tick) { ExteraLightStyleConfig.wavySeekbarEnabled }
        val customFontId = remember(tick) { ExteraLightStyleConfig.customFontId }
        val mediaGridPinchEnabled = remember(tick) { ExteraLightStyleConfig.mediaGridPinchEnabled }
        val inlineHighlightsEnabled = remember(tick) { ExteraLightStyleConfig.inlineHighlightsEnabled }
        val inlineCalculatorEnabled = remember(tick) { ExteraLightStyleConfig.inlineCalculatorEnabled }
        val nativeDocViewerEnabled = remember(tick) { ExteraLightStyleConfig.nativeDocumentViewerEnabled }
        val m3eSystemUiEnabled = remember(tick) { ExteraLightStyleConfig.m3ExpressiveSystemUiEnabled }
        val tactilePressEnabled = remember(tick) { ExteraLightStyleConfig.tactilePressEnabled }
        val smartActive = (if (mediaGridPinchEnabled) 1 else 0) +
            (if (inlineHighlightsEnabled) 1 else 0) +
            (if (inlineCalculatorEnabled) 1 else 0) +
            (if (nativeDocViewerEnabled) 1 else 0)
        val visualActiveCount = activeAnimationsCount +
            (if (m3eSystemUiEnabled) 1 else 0) +
            (if (tactilePressEnabled) 1 else 0)
        val smartSubtitle = buildList {
            if (mediaGridPinchEnabled) add("щипок сетки")
            if (inlineHighlightsEnabled) add("конвертер")
            if (inlineCalculatorEnabled) add("калькулятор")
            if (nativeDocViewerEnabled) add("документы")
        }.takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
            ?.replaceFirstChar { it.uppercase() }
            ?: "Щипок сетки, конвертер, калькулятор, документы"
        val curTrack = remember(tick, mediaGranted, syncBioEnabled) {
            if (mediaGranted && syncBioEnabled) NowPlayingManager.getCurrentTrack(false) else null
        }

        val currentAyuStats = ayuStats

        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val surfaceTokens = MaterialTheme.exteraSurface
        val scheme = MaterialTheme.colorScheme

        val networkRows = buildList {
            add(
                HubRowSpec(
                    title = "Прокси",
                    subtitle = when {
                        pausedByVpn -> "На паузе (активен системный VPN)"
                        isRunningFast -> {
                            val name = selected?.name ?: "Подключено"
                            val ping = selected?.latencyMs?.takeIf { it > 0 }?.let { " · $it мс" } ?: ""
                            name + ping
                        }
                        boxState.nodes.isNotEmpty() -> "Серверов: ${boxState.nodes.size}"
                        else -> "Добавить подписку или ключ"
                    },
                    icon = ExteraIcons.Public,
                    iconContainerColor = when {
                        pausedByVpn -> scheme.tertiaryContainer
                        isRunningFast -> scheme.primaryContainer
                        else -> scheme.secondaryContainer
                    },
                    iconTint = when {
                        pausedByVpn -> scheme.onTertiaryContainer
                        isRunningFast -> scheme.onPrimaryContainer
                        else -> scheme.onSecondaryContainer
                    },
                    trailingText = when {
                        pausedByVpn -> "Пауза"
                        isRunningFast -> "Вкл"
                        boxState.nodes.isNotEmpty() -> "Выкл"
                        else -> "Настроить"
                    },
                    trailingAccent = isRunningFast && !pausedByVpn,
                    onClick = { openFragment(ServersPreferencesActivity()) },
                ),
            )
            add(
                HubRowSpec(
                    title = "AyuLight",
                    subtitle = if (ghostActive) {
                        "Режим призрака активен" + (timerRemain?.let { " · $it" } ?: "")
                    } else {
                        "Режим призрака, удалённые сообщения, история правок"
                    },
                    icon = ExteraIcons.VisibilityOff,
                    iconContainerColor = if (ghostActive) scheme.primaryContainer else scheme.secondaryContainer,
                    iconTint = if (ghostActive) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                    trailingText = if (ghostActive) "Призрак" else null,
                    trailingAccent = ghostActive,
                    onClick = { openFragment(AyuLightPreferencesActivity()) },
                ),
            )
        }

        val personalizationRows = buildList {
            add(
                HubRowSpec(
                    title = "Внешний вид и анимации",
                    subtitle = "M3E, прожимание, морфинг, формы и цвета Monet",
                    icon = ExteraIcons.AutoAwesome,
                    iconContainerColor = scheme.secondaryContainer,
                    iconTint = scheme.onSecondaryContainer,
                    trailingText = "$visualActiveCount/6",
                    trailingAccent = visualActiveCount > 0,
                    onClick = { openFragment(ExteraLightAppearanceActivity()) },
                ),
            )
            add(
                HubRowSpec(
                    title = "Умный чат и жесты",
                    subtitle = smartSubtitle,
                    icon = ExteraIcons.ChatBubbleOutline,
                    iconContainerColor = scheme.tertiaryContainer,
                    iconTint = scheme.onTertiaryContainer,
                    trailingText = "$smartActive/4",
                    trailingAccent = smartActive > 0,
                    onClick = { openFragment(ExteraSmartChatActivity()) },
                ),
            )
            add(
                HubRowSpec(
                    title = "Медиа и статус",
                    subtitle = if (mediaGranted && curTrack != null && syncBioEnabled) {
                        "Сейчас: ${curTrack.title}"
                    } else {
                        "Волна аудиоплеера и трек в описании профиля"
                    },
                    icon = ExteraIcons.GraphicEq,
                    iconContainerColor = scheme.tertiaryContainer,
                    iconTint = scheme.onTertiaryContainer,
                    trailingText = if (syncBioEnabled || wavySeekbarEnabled) "Вкл" else "Выкл",
                    trailingAccent = syncBioEnabled || wavySeekbarEnabled,
                    onClick = { openFragment(ExteraLightMediaActivity()) },
                ),
            )
            add(
                HubRowSpec(
                    title = "Чипсы папок",
                    subtitle = "Вкладки папок в стиле Material 3, формы, цвета и морфинг",
                    icon = ExteraIcons.Tab,
                    iconContainerColor = if (chipFoldersEnabled) scheme.primaryContainer else scheme.secondaryContainer,
                    iconTint = if (chipFoldersEnabled) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                    trailingText = if (chipFoldersEnabled) "Вкл" else "Выкл",
                    trailingAccent = chipFoldersEnabled,
                    onClick = { openFragment(ChipFoldersPreferencesActivity()) },
                ),
            )
            add(
                HubRowSpec(
                    title = "Модульные секции",
                    subtitle = "Карточки Material 3 для бокового меню и чатов",
                    icon = ExteraIcons.FolderOpen,
                    iconContainerColor = if (modularEnabled) scheme.primaryContainer else scheme.secondaryContainer,
                    iconTint = if (modularEnabled) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                    trailingText = if (modularEnabled) "Вкл" else "Выкл",
                    trailingAccent = modularEnabled,
                    onClick = { openFragment(ModularSectionsPreferencesActivity()) },
                ),
            )
            add(
                HubRowSpec(
                    title = "Каталог шрифтов",
                    subtitle = "Загрузка и выбор системного шрифта из Google Fonts",
                    icon = ExteraIcons.Edit,
                    iconContainerColor = if (customFontId.isNotBlank()) scheme.primaryContainer else scheme.secondaryContainer,
                    iconTint = if (customFontId.isNotBlank()) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                    trailingText = if (customFontId.isNotBlank()) "Выбран" else "Стандарт",
                    trailingAccent = customFontId.isNotBlank(),
                    onClick = { openFragment(ExteraFontsActivity()) },
                ),
            )
            if (isBadgesAdmin) {
                add(
                    HubRowSpec(
                        title = "Бейджи",
                        subtitle = "Пользовательские и серверные значки профилей",
                        icon = ExteraIcons.Verified,
                        iconContainerColor = scheme.primaryContainer,
                        iconTint = scheme.onPrimaryContainer,
                        trailingText = if (badgesSnap.enabled) "Вкл" else "Выкл",
                        trailingAccent = badgesSnap.enabled,
                        onClick = { openFragment(ExteraLightBadgesActivity()) },
                    ),
                )
            }
        }

        val dataRows = listOf(
            HubRowSpec(
                title = "Бэкап настроек",
                subtitle = "Экспорт и импорт настроек, прокси и бейджей",
                icon = ExteraIcons.Backup,
                iconContainerColor = scheme.surfaceContainerHighest,
                iconTint = scheme.onSurfaceVariant,
                trailingText = ".elbak",
                onClick = {
                    ExteraLightBackupManager.showBackupSheet(this@ExteraLightPreferencesActivity)
                },
            ),
            HubRowSpec(
                title = "База истории AyuLight",
                subtitle = "Экспорт и импорт локальной базы AyuGram / AyuLight",
                icon = ExteraIcons.Storage,
                iconContainerColor = scheme.surfaceContainerHighest,
                iconTint = scheme.onSurfaceVariant,
                trailingText = currentAyuStats?.let { "${it.deletedCount + it.editHistoryCount}" } ?: ".db",
                onClick = {
                    AyuLightDbTransferManager.showSheet(this@ExteraLightPreferencesActivity) {
                        loadAyuStats()
                    }
                },
            ),
        )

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
                            text = "exteraLight",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = "${ExteraLightVersion.shortLabel()} · Настройки компонентов",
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
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "section_network") {
                    ExteraSegmentedSection(title = "Сеть и приватность") {
                        networkRows.forEachIndexed { index, row ->
                            ExteraSegmentedRow(
                                title = row.title,
                                subtitle = row.subtitle,
                                icon = row.icon,
                                iconContainerColor = row.iconContainerColor,
                                iconTint = row.iconTint,
                                trailingText = row.trailingText,
                                trailingAccent = row.trailingAccent,
                                showChevron = true,
                                index = index,
                                count = networkRows.size,
                                onClick = row.onClick,
                            )
                        }
                    }
                }

                item(key = "visual_studio_banner") {
                    val bannerInteraction = remember { MutableInteractionSource() }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = scheme.primaryContainer,
                        onClick = { openFragment(ExteraVisualStudioActivity()) },
                        interactionSource = bannerInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .exteraPressScale(bannerInteraction, pressedScale = 0.978f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedPolygonShape(MaterialShapes.Cookie7Sided))
                                    .background(scheme.primary),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.AutoAwesome,
                                    contentDescription = null,
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Визуальная студия",
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = scheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Список сцен с предпросмотром, настрой под себя весь дизайн",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = ExteraIcons.KeyboardArrowRight,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                item(key = "section_personalization") {
                    ExteraSegmentedSection(title = "Персонализация и функции") {
                        personalizationRows.forEachIndexed { index, row ->
                            ExteraSegmentedRow(
                                title = row.title,
                                subtitle = row.subtitle,
                                icon = row.icon,
                                iconContainerColor = row.iconContainerColor,
                                iconTint = row.iconTint,
                                trailingText = row.trailingText,
                                trailingAccent = row.trailingAccent,
                                showChevron = true,
                                index = index,
                                count = personalizationRows.size,
                                onClick = row.onClick,
                            )
                        }
                    }
                }

                item(key = "section_data") {
                    ExteraSegmentedSection(title = "Данные") {
                        dataRows.forEachIndexed { index, row ->
                            ExteraSegmentedRow(
                                title = row.title,
                                subtitle = row.subtitle,
                                icon = row.icon,
                                iconContainerColor = row.iconContainerColor,
                                iconTint = row.iconTint,
                                trailingText = row.trailingText,
                                trailingAccent = row.trailingAccent,
                                showChevron = true,
                                index = index,
                                count = dataRows.size,
                                onClick = row.onClick,
                            )
                        }
                    }
                }

                item(key = "about_card") {
                    AboutExteraLightCard()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutExteraLightCard() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.exteraSurface.cardContainer,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedPolygonShape(MaterialShapes.SoftBurst))
                        .background(scheme.primaryContainer),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_foreground_solid),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(scheme.onPrimaryContainer),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = "exteraLight",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                ExteraStatusPill(
                    text = ExteraLightVersion.pillLabel(),
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                )
            }
            Text(
                text = "exteraLight — это форк exteraGram (https://github.com/exteraSquad/exteraGram) на базе его исходного кода, с защищёнными авторскими правами компонентами. Не воспринимайте приложение как отдельный форк Telegram, не распространяйте как своё и соблюдайте все правила использования exteraGram.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}
