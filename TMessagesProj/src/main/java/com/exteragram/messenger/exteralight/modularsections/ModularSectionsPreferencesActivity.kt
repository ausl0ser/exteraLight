/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.modularsections

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.DividerStyle
import com.exteragram.messenger.dividerStyle
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import com.exteragram.messenger.exteralight.m3e.ExteraM3Palette
import com.exteragram.messenger.sectionsSeparatedHeaders
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSwitchRow
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import java.lang.ref.WeakReference

class ModularSectionsPreferencesActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "Модульные секции"

    private var uiTick by mutableIntStateOf(0)

    private sealed interface DialogState {
        data object None : DialogState
        data object MarginPicker : DialogState
        data object ResetConfirm : DialogState
    }

    override fun onResume() {
        super.onResume()
        uiTick++
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        var dialogState by remember { mutableStateOf<DialogState>(DialogState.None) }
        var previewTab by remember { mutableIntStateOf(0) }

        DisposableEffect(Unit) {
            val weakSelf = WeakReference(this@ModularSectionsPreferencesActivity)
            val nc = NotificationCenter.getGlobalInstance()
            val delegate = NotificationCenter.NotificationCenterDelegate { _, _, _ ->
                AndroidUtilities.runOnUIThread {
                    val self = weakSelf.get() ?: return@runOnUIThread
                    if (!self.isFinishing && !self.isFinished && self.fragmentView != null) {
                        self.uiTick++
                    }
                }
            }
            nc.addObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
            onDispose {
                nc.removeObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
            }
        }

        val tick = uiTick
        val state = remember(tick) { ModularSectionsConfig.getState() }
        val sectionRadiusDp = remember(tick) { ModularSectionsConfig.getSectionRadiusDp() }
        val telegramSegmentsEnabled = remember(tick) { dividerStyle == DividerStyle.SEGMENTS }

        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val surfaceTokens = MaterialTheme.exteraSurface
        val scheme = MaterialTheme.colorScheme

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
                            text = "Модульные секции",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = "Карточки Material 3 для меню и чатов",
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
                extraBottom = 28.dp,
                horizontal = 16.dp,
            )

            LazyColumn(
                contentPadding = contentPad,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "preview") {
                    ModularPreviewCard(
                        previewTab = previewTab,
                        onSelectTab = { previewTab = it },
                        state = state,
                        outerRadiusDp = sectionRadiusDp.dp,
                    )
                }

                item(key = "interfaces") {
                    ExteraSegmentedSection(title = "Секции интерфейса") {
                        ExteraSegmentedSwitchRow(
                            title = "Боковое меню",
                            subtitle = "Скруглённые карточки пунктов меню и split-кнопки в шапке",
                            icon = ExteraIcons.FolderOpen,
                            checked = state.applyDrawer,
                            onCheckedChange = { ModularSectionsConfig.applyDrawer = it },
                            index = 0,
                            count = 3,
                        )
                        ExteraSegmentedSwitchRow(
                            title = "Список чатов",
                            subtitle = "Группировка диалогов в карточки с зазорами и отступами",
                            icon = ExteraIcons.ChatBubbleOutline,
                            checked = state.applyDialogs,
                            onCheckedChange = { ModularSectionsConfig.applyDialogs = it },
                            index = 1,
                            count = 3,
                        )
                        ExteraSegmentedSwitchRow(
                            title = "Настройки Telegram (126+ экранов)",
                            subtitle = "Сегментированные карточки в списках и экранах настроек",
                            icon = ExteraIcons.Settings,
                            checked = telegramSegmentsEnabled,
                            onCheckedChange = { enabled ->
                                dividerStyle = if (enabled) DividerStyle.SEGMENTS else DividerStyle.LINE
                                if (enabled) {
                                    sectionsSeparatedHeaders = true
                                }
                                ExteraM3Palette.invalidate()
                                Theme.applyCommonTheme()
                                uiTick++
                                parentLayout?.rebuildFragments(0)
                            },
                            index = 2,
                            count = 3,
                        )
                    }
                }

                item(key = "dialogs_options") {
                    AnimatedVisibility(
                        visible = state.applyDialogs,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        ExteraSegmentedSection(title = "Список чатов") {
                            ExteraSegmentedRow(
                                title = "Отступы по бокам",
                                subtitle = "Горизонтальный зазор между карточками чатов и краем экрана",
                                icon = ExteraIcons.ClearAll,
                                iconContainerColor = scheme.secondaryContainer,
                                iconTint = scheme.onSecondaryContainer,
                                trailingText = ModularSectionsConfig.marginModeLabel(state.marginMode),
                                showChevron = true,
                                index = 0,
                                count = 2,
                                onClick = { dialogState = DialogState.MarginPicker },
                            )
                            ExteraSegmentedSwitchRow(
                                title = "Закрепы отдельно",
                                subtitle = "Отображать закреплённые чаты и архив отдельной секцией",
                                icon = ExteraIcons.Star,
                                checked = state.separatePinned,
                                onCheckedChange = { ModularSectionsConfig.separatePinned = it },
                                index = 1,
                                count = 2,
                            )
                        }
                    }
                }

                item(key = "info_and_reset") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = MaterialTheme.shapes.largeIncreased,
                            color = scheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.Info,
                                    contentDescription = null,
                                    tint = scheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(20.dp),
                                )
                                Text(
                                    text = "Внешний радиус секций берётся из настройки «Радиус секций» exteraGram (сейчас: $sectionRadiusDp dp). Внутренний радиус между элементами группы фиксирован — 4 dp.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSecondaryContainer,
                                )
                            }
                        }

                        ExteraSegmentedSection {
                            ExteraSegmentedRow(
                                title = "Сбросить настройки",
                                subtitle = "Вернуть стандартные параметры модульных секций",
                                icon = ExteraIcons.Refresh,
                                iconContainerColor = scheme.errorContainer,
                                iconTint = scheme.onErrorContainer,
                                index = 0,
                                count = 1,
                                onClick = { dialogState = DialogState.ResetConfirm },
                            )
                        }
                    }
                }
            }
        }

        when (dialogState) {
            DialogState.MarginPicker -> {
                AlertDialog(
                    onDismissRequest = { dialogState = DialogState.None },
                    title = { Text("Отступы по бокам") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            listOf(
                                ModularSectionsConfig.MARGIN_NONE to "Нет · 0 dp",
                                ModularSectionsConfig.MARGIN_MEDIUM to "Средние · 8 dp",
                                ModularSectionsConfig.MARGIN_LARGE to "Большие · 12 dp",
                            ).forEach { (value, label) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            ModularSectionsConfig.marginMode = value
                                            dialogState = DialogState.None
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    RadioButton(
                                        selected = state.marginMode == value,
                                        onClick = null,
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = scheme.onSurface,
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { dialogState = DialogState.None }) {
                            Text(LocaleController.getString(R.string.Close))
                        }
                    },
                )
            }

            DialogState.ResetConfirm -> {
                AlertDialog(
                    onDismissRequest = { dialogState = DialogState.None },
                    title = { Text("Сбросить настройки?") },
                    text = {
                        Text("Параметры модульных секций для бокового меню и списка чатов будут возвращены к значениям по умолчанию.")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                ModularSectionsConfig.resetDefaults()
                                dialogState = DialogState.None
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.error,
                                contentColor = scheme.onError,
                            ),
                        ) {
                            Text("Сбросить")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { dialogState = DialogState.None }) {
                            Text(LocaleController.getString(R.string.Cancel))
                        }
                    },
                )
            }

            DialogState.None -> Unit
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModularPreviewCard(
    previewTab: Int,
    onSelectTab: (Int) -> Unit,
    state: ModularSectionsState,
    outerRadiusDp: Dp,
) {
    val scheme = MaterialTheme.colorScheme
    val surfaceTokens = MaterialTheme.exteraSurface

    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = surfaceTokens.screenBackground,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val tabs = listOf("Боковое меню", "Список чатов")
                tabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = previewTab == idx,
                        onClick = { onSelectTab(idx) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                    ) {
                        Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            AnimatedContent(
                targetState = previewTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "modular_preview_tab",
            ) { tab ->
                if (tab == 0) {
                    DrawerPreviewMockup(
                        enabled = state.applyDrawer,
                        outerRadius = outerRadiusDp,
                    )
                } else {
                    DialogsPreviewMockup(
                        enabled = state.applyDialogs,
                        separatePinned = state.separatePinned,
                        sideMargin = ModularSectionsConfig.getSideMarginDp(state.marginMode).dp,
                        outerRadius = outerRadiusDp,
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerPreviewMockup(
    enabled: Boolean,
    outerRadius: Dp,
) {
    val scheme = MaterialTheme.colorScheme
    val bgColor = if (enabled) scheme.surfaceContainerLowest else scheme.surface
    val cardColor = if (enabled) scheme.surfaceContainerLow else scheme.surface
    val innerRadius = 4.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (enabled) 2.dp else 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "E",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimaryContainer,
                    )
                }
                Column {
                    Text(
                        text = "exteraLight",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "@exteralight",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(if (enabled) 2.dp else 6.dp)) {
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .width(34.dp)
                        .clip(
                            if (enabled) RoundedCornerShape(14.dp, 4.dp, 4.dp, 14.dp)
                            else CircleShape,
                        )
                        .background(scheme.onSurface.copy(alpha = 0.08f)),
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(
                            if (enabled) RoundedCornerShape(4.dp, 14.dp, 14.dp, 4.dp)
                            else CircleShape,
                        )
                        .background(scheme.onSurface.copy(alpha = 0.08f)),
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        val sidePad = if (enabled) 12.dp else 0.dp
        PreviewDrawerRow("Новая группа", cardColor, sidePad, if (enabled) RoundedCornerShape(outerRadius, outerRadius, innerRadius, innerRadius) else RoundedCornerShape(0.dp))
        PreviewDrawerRow("Контакты", cardColor, sidePad, if (enabled) RoundedCornerShape(innerRadius, innerRadius, outerRadius, outerRadius) else RoundedCornerShape(0.dp))

        if (enabled) {
            Spacer(modifier = Modifier.height(6.dp))
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .height(1.dp)
                    .background(scheme.outlineVariant.copy(alpha = 0.5f)),
            )
        }

        PreviewDrawerRow("Настройки", cardColor, sidePad, if (enabled) RoundedCornerShape(outerRadius) else RoundedCornerShape(0.dp))
    }
}

@Composable
private fun PreviewDrawerRow(
    title: String,
    cardColor: androidx.compose.ui.graphics.Color,
    sidePadding: Dp,
    shape: RoundedCornerShape,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = sidePadding)
            .clip(shape)
            .background(cardColor)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(scheme.onSurfaceVariant.copy(alpha = 0.28f)),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun DialogsPreviewMockup(
    enabled: Boolean,
    separatePinned: Boolean,
    sideMargin: Dp,
    outerRadius: Dp,
) {
    val scheme = MaterialTheme.colorScheme
    val bgColor = if (enabled) scheme.surfaceContainerLowest else scheme.surface
    val cardColor = if (enabled) scheme.surfaceContainerLow else scheme.surface
    val innerRadius = 4.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (enabled) 2.dp else 0.dp),
    ) {
        val margin = if (enabled) sideMargin else 0.dp

        if (enabled && separatePinned) {
            PreviewDialogRow("Архив", "24 чата", true, cardColor, margin, RoundedCornerShape(outerRadius))
            Spacer(modifier = Modifier.height(5.dp))
            PreviewDialogRow("Избранное", "принять душ ещё раз", false, cardColor, margin, RoundedCornerShape(outerRadius, outerRadius, innerRadius, innerRadius))
            PreviewDialogRow("Новости exteraLight", "Contain, Burn, Destroy", false, cardColor, margin, RoundedCornerShape(innerRadius, innerRadius, outerRadius, outerRadius))
            Spacer(modifier = Modifier.height(5.dp))
            PreviewDialogRow("Жемине", "Ваши лимиты успешно сброшены!", false, cardColor, margin, RoundedCornerShape(outerRadius, outerRadius, innerRadius, innerRadius))
            PreviewDialogRow("Разработка", "finished with code 1", false, cardColor, margin, RoundedCornerShape(innerRadius, innerRadius, outerRadius, outerRadius))
        } else if (enabled) {
            PreviewDialogRow("Архив", "24 чата", true, cardColor, margin, RoundedCornerShape(outerRadius))
            Spacer(modifier = Modifier.height(5.dp))
            PreviewDialogRow("Избранное", "принять душ ещё раз", false, cardColor, margin, RoundedCornerShape(outerRadius, outerRadius, innerRadius, innerRadius))
            PreviewDialogRow("Новости exteraLight", "Contain, Burn, Destroy", false, cardColor, margin, RoundedCornerShape(innerRadius))
            PreviewDialogRow("Жемине", "Ваши лимиты успешно сброшены!", false, cardColor, margin, RoundedCornerShape(innerRadius, innerRadius, outerRadius, outerRadius))
        } else {
            PreviewDialogRow("Архив", "24 чата", true, cardColor, 0.dp, RoundedCornerShape(0.dp))
            PreviewDialogRow("Избранное", "принять душ ещё раз", false, cardColor, 0.dp, RoundedCornerShape(0.dp))
            PreviewDialogRow("Новости exteraLight", "Contain, Burn, Destroy", false, cardColor, 0.dp, RoundedCornerShape(0.dp))
            PreviewDialogRow("Жемине", "Ваши лимиты успешно сброшены!", false, cardColor, 0.dp, RoundedCornerShape(0.dp))
        }
    }
}

@Composable
private fun PreviewDialogRow(
    title: String,
    subtitle: String,
    isArchive: Boolean,
    cardColor: androidx.compose.ui.graphics.Color,
    sideMargin: Dp,
    shape: RoundedCornerShape,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = sideMargin)
            .clip(shape)
            .background(cardColor)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (isArchive) scheme.secondaryContainer else scheme.primaryContainer.copy(alpha = 0.8f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title.take(1),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (isArchive) scheme.onSecondaryContainer else scheme.onPrimaryContainer,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
