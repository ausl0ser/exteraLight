/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.chipfolders

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSwitchRow
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import com.exteragram.messenger.preferences.appearance.components.FilterTabsPreviewCell
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import java.lang.ref.WeakReference
import java.util.Locale
import kotlin.math.roundToInt

class ChipFoldersPreferencesActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "Чипсы папок"

    private var uiTick by mutableIntStateOf(0)

    private sealed interface PickerDialogState {
        data object None : PickerDialogState
        data object Style : PickerDialogState
        data object Shape : PickerDialogState
        data object Anim : PickerDialogState
        data object Size : PickerDialogState
        data object Spacing : PickerDialogState
        data object ResetConfirm : PickerDialogState
        data class ColorTarget(
            val title: String,
            val currentColor: Int,
            val onApply: (Int) -> Unit,
        ) : PickerDialogState
    }

    override fun onResume() {
        super.onResume()
        uiTick++
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        var dialogState by remember { mutableStateOf<PickerDialogState>(PickerDialogState.None) }

        DisposableEffect(Unit) {
            val weakSelf = WeakReference(this@ChipFoldersPreferencesActivity)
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
        val state = remember(tick) { ChipFoldersConfig.getState() }
        val enabled = state.enabled
        val style = state.style
        val shape = state.shape
        val size = state.size
        val spacing = state.spacing
        val md3Colors = state.md3Colors
        val colorChipActive = state.colorChipActive
        val colorChipInactive = state.colorChipInactive
        val colorTextActive = state.colorTextActive
        val colorTextInactive = state.colorTextInactive
        val radiusActive = state.radiusActive
        val radiusOuter = state.radiusOuter
        val radiusInner = state.radiusInner
        val radiusAltActive = state.radiusAltActive
        val radiusAltOuter = state.radiusAltOuter
        val radiusCustomActive = state.radiusCustomActive
        val radiusInactive = state.radiusInactive
        val anim = state.anim
        val animSpeed = state.animSpeed
        val customHeight = state.customHeight
        val customSpacing = state.customSpacing
        val barBottomPadding = state.barBottomPadding
        val listTopPadding = state.listTopPadding
        val scrollDivider = state.scrollDivider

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
                            text = "Чипсы папок",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = "Стиль Material 3 и морфинг углов",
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
                    Surface(
                        shape = MaterialTheme.shapes.largeIncreased,
                        color = surfaceTokens.cardContainer,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Нажмите на папку, чтобы увидеть морфинг",
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                            )
                            AndroidView(
                                factory = { ctx ->
                                    FilterTabsPreviewCell(ctx).apply {
                                        setInteractive(true)
                                        setHideDivider(true)
                                    }
                                },
                                update = { view ->
                                    view.setInteractive(true)
                                    view.setHideDivider(true)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                item(key = "master_toggle") {
                    ExteraSegmentedSection {
                        ExteraSegmentedSwitchRow(
                            title = "Чипсы папок",
                            subtitle = "Оформление вкладок папок в стиле Material 3 вместо стандартной полосы",
                            icon = ExteraIcons.Tab,
                            checked = enabled,
                            onCheckedChange = {
                                ChipFoldersConfig.enabled = it
                            },
                            index = 0,
                            count = 1,
                        )
                    }
                }

                item(key = "chips_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExteraSegmentedSection(title = "Чипсы") {
                            ExteraSegmentedRow(
                                title = "Стиль",
                                subtitle = "Оформление активной и неактивных вкладок",
                                icon = ExteraIcons.Palette,
                                iconContainerColor = scheme.primaryContainer,
                                iconTint = scheme.onPrimaryContainer,
                                trailingText = ChipFoldersConfig.styleLabel(style),
                                showChevron = true,
                                enabled = enabled,
                                index = 0,
                                count = 4,
                                onClick = { dialogState = PickerDialogState.Style },
                            )
                            ExteraSegmentedSwitchRow(
                                title = "Цвета Material 3",
                                subtitle = "Автоматический акцент и контрастный текст из текущей темы",
                                icon = ExteraIcons.ColorLens,
                                checked = md3Colors,
                                enabled = enabled,
                                onCheckedChange = {
                                    ChipFoldersConfig.md3Colors = it
                                },
                                index = 1,
                                count = 4,
                            )
                            ExteraSegmentedRow(
                                title = "Форма",
                                subtitle = "Геометрия углов и скругление при переключении",
                                icon = ExteraIcons.AutoAwesome,
                                iconContainerColor = scheme.secondaryContainer,
                                iconTint = scheme.onSecondaryContainer,
                                trailingText = ChipFoldersConfig.shapeLabel(shape),
                                showChevron = true,
                                enabled = enabled,
                                index = 2,
                                count = 4,
                                onClick = { dialogState = PickerDialogState.Shape },
                            )
                            ExteraSegmentedRow(
                                title = "Анимация",
                                subtitle = "Эффект пружины и масштабирования при смене папки",
                                icon = ExteraIcons.Speed,
                                iconContainerColor = scheme.tertiaryContainer,
                                iconTint = scheme.onTertiaryContainer,
                                trailingText = ChipFoldersConfig.animLabel(anim),
                                showChevron = true,
                                enabled = enabled,
                                index = 3,
                                count = 4,
                                onClick = { dialogState = PickerDialogState.Anim },
                            )
                        }

                        AnimatedVisibility(
                            visible = !md3Colors,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            ExteraSegmentedSection(title = "Пользовательские цвета") {
                                ColorPickerRow(
                                    title = "Активная вкладка",
                                    color = colorChipActive,
                                    enabled = enabled,
                                    index = 0,
                                    count = 4,
                                    onClick = {
                                        dialogState = PickerDialogState.ColorTarget(
                                            title = "Активная вкладка",
                                            currentColor = colorChipActive,
                                            onApply = {
                                                ChipFoldersConfig.colorChipActive = it
                                            },
                                        )
                                    },
                                )
                                ColorPickerRow(
                                    title = "Неактивная вкладка",
                                    color = colorChipInactive,
                                    enabled = enabled,
                                    index = 1,
                                    count = 4,
                                    onClick = {
                                        dialogState = PickerDialogState.ColorTarget(
                                            title = "Неактивная вкладка",
                                            currentColor = colorChipInactive,
                                            onApply = {
                                                ChipFoldersConfig.colorChipInactive = it
                                            },
                                        )
                                    },
                                )
                                ColorPickerRow(
                                    title = "Текст активной",
                                    color = colorTextActive,
                                    enabled = enabled,
                                    index = 2,
                                    count = 4,
                                    onClick = {
                                        dialogState = PickerDialogState.ColorTarget(
                                            title = "Текст активной",
                                            currentColor = colorTextActive,
                                            onApply = {
                                                ChipFoldersConfig.colorTextActive = it
                                            },
                                        )
                                    },
                                )
                                ColorPickerRow(
                                    title = "Текст неактивной",
                                    color = colorTextInactive,
                                    enabled = enabled,
                                    index = 3,
                                    count = 4,
                                    onClick = {
                                        dialogState = PickerDialogState.ColorTarget(
                                            title = "Текст неактивной",
                                            currentColor = colorTextInactive,
                                            onApply = {
                                                ChipFoldersConfig.colorTextInactive = it
                                            },
                                        )
                                    },
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = shape == ChipFoldersConfig.SHAPE_EXPRESSIVE,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                                SliderCardRow(
                                    title = "Скругление активной",
                                    valueText = "$radiusActive dp",
                                    value = radiusActive.toFloat(),
                                    valueRange = 0f..24f,
                                    enabled = enabled,
                                    index = 0,
                                    count = 3,
                                    onValueChange = {
                                        ChipFoldersConfig.radiusActive = it.roundToInt()
                                    },
                                )
                                SliderCardRow(
                                    title = "Внешние углы",
                                    valueText = "$radiusOuter dp",
                                    value = radiusOuter.toFloat(),
                                    valueRange = 0f..24f,
                                    enabled = enabled,
                                    index = 1,
                                    count = 3,
                                    onValueChange = {
                                        ChipFoldersConfig.radiusOuter = it.roundToInt()
                                    },
                                )
                                SliderCardRow(
                                    title = "Внутренние углы",
                                    valueText = "$radiusInner dp",
                                    value = radiusInner.toFloat(),
                                    valueRange = 0f..24f,
                                    enabled = enabled,
                                    index = 2,
                                    count = 3,
                                    onValueChange = {
                                        ChipFoldersConfig.radiusInner = it.roundToInt()
                                    },
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = shape == ChipFoldersConfig.SHAPE_ALTERNATIVE,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                                SliderCardRow(
                                    title = "Скругление активной",
                                    valueText = "$radiusAltActive dp",
                                    value = radiusAltActive.toFloat(),
                                    valueRange = 0f..24f,
                                    enabled = enabled,
                                    index = 0,
                                    count = 2,
                                    onValueChange = {
                                        ChipFoldersConfig.radiusAltActive = it.roundToInt()
                                    },
                                )
                                SliderCardRow(
                                    title = "Внешние углы группы",
                                    valueText = "$radiusAltOuter dp",
                                    value = radiusAltOuter.toFloat(),
                                    valueRange = 0f..24f,
                                    enabled = enabled,
                                    index = 1,
                                    count = 2,
                                    onValueChange = {
                                        ChipFoldersConfig.radiusAltOuter = it.roundToInt()
                                    },
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = shape == ChipFoldersConfig.SHAPE_CUSTOM,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                                SliderCardRow(
                                    title = "Скругление активной",
                                    valueText = "$radiusCustomActive dp",
                                    value = radiusCustomActive.toFloat(),
                                    valueRange = 0f..24f,
                                    enabled = enabled,
                                    index = 0,
                                    count = 2,
                                    onValueChange = {
                                        ChipFoldersConfig.radiusCustomActive = it.roundToInt()
                                    },
                                )
                                SliderCardRow(
                                    title = "Скругление неактивной",
                                    valueText = "$radiusInactive dp",
                                    value = radiusInactive.toFloat(),
                                    valueRange = 0f..24f,
                                    enabled = enabled,
                                    index = 1,
                                    count = 2,
                                    onValueChange = {
                                        ChipFoldersConfig.radiusInactive = it.roundToInt()
                                    },
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = anim != ChipFoldersConfig.ANIM_NONE,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            SliderCardRow(
                                title = "Скорость анимации",
                                valueText = "$animSpeed%",
                                value = animSpeed.toFloat(),
                                valueRange = 50f..200f,
                                enabled = enabled,
                                index = 0,
                                count = 1,
                                onValueChange = {
                                    ChipFoldersConfig.animSpeed = it.roundToInt()
                                },
                            )
                        }
                    }
                }

                item(key = "panel_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExteraSegmentedSection(title = "Панель") {
                            ExteraSegmentedRow(
                                title = "Размер",
                                subtitle = "Высота чипсов и масштаб текста",
                                icon = ExteraIcons.Folder,
                                iconContainerColor = scheme.secondaryContainer,
                                iconTint = scheme.onSecondaryContainer,
                                trailingText = ChipFoldersConfig.sizeLabel(size),
                                showChevron = true,
                                enabled = enabled,
                                index = 0,
                                count = 2,
                                onClick = { dialogState = PickerDialogState.Size },
                            )
                            ExteraSegmentedRow(
                                title = "Промежутки",
                                subtitle = "Расстояние между соседними чипсами",
                                icon = ExteraIcons.ClearAll,
                                iconContainerColor = scheme.surfaceContainerHighest,
                                iconTint = scheme.onSurfaceVariant,
                                trailingText = ChipFoldersConfig.spacingLabel(spacing),
                                showChevron = true,
                                enabled = enabled,
                                index = 1,
                                count = 2,
                                onClick = { dialogState = PickerDialogState.Spacing },
                            )
                        }

                        AnimatedVisibility(
                            visible = size == ChipFoldersConfig.SIZE_CUSTOM,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            SliderCardRow(
                                title = "Высота панели",
                                valueText = "$customHeight dp",
                                value = customHeight.toFloat(),
                                valueRange = 36f..64f,
                                enabled = enabled,
                                index = 0,
                                count = 1,
                                onValueChange = {
                                    ChipFoldersConfig.customHeight = it.roundToInt()
                                },
                            )
                        }

                        AnimatedVisibility(
                            visible = spacing == ChipFoldersConfig.SPACING_CUSTOM,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            SliderCardRow(
                                title = "Промежуток между чипсами",
                                valueText = "$customSpacing dp",
                                value = customSpacing.toFloat(),
                                valueRange = 0f..24f,
                                enabled = enabled,
                                index = 0,
                                count = 1,
                                onValueChange = {
                                    ChipFoldersConfig.customSpacing = it.roundToInt()
                                },
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                            SliderCardRow(
                                title = "Отступ снизу под папками",
                                valueText = "$barBottomPadding dp",
                                value = barBottomPadding.toFloat(),
                                valueRange = 0f..24f,
                                enabled = enabled,
                                index = 0,
                                count = 2,
                                onValueChange = {
                                    ChipFoldersConfig.barBottomPadding = it.roundToInt()
                                },
                            )
                            SliderCardRow(
                                title = "Отступ списка чатов",
                                valueText = "$listTopPadding dp",
                                value = listTopPadding.toFloat(),
                                valueRange = 0f..24f,
                                enabled = enabled,
                                index = 1,
                                count = 2,
                                onValueChange = {
                                    ChipFoldersConfig.listTopPadding = it.roundToInt()
                                },
                            )
                        }
                    }
                }

                item(key = "more_section") {
                    ExteraSegmentedSection(title = "Ещё") {
                        ExteraSegmentedSwitchRow(
                            title = "Разделитель при скролле",
                            subtitle = "Показывать тень/линию под панелью папок при прокрутке чатов",
                            icon = ExteraIcons.Settings,
                            checked = scrollDivider,
                            enabled = enabled,
                            onCheckedChange = {
                                ChipFoldersConfig.scrollDivider = it
                            },
                            index = 0,
                            count = 2,
                        )
                        ExteraSegmentedRow(
                            title = "Сбросить настройки чипсов",
                            subtitle = "Вернуть стандартный стиль, форму, размеры и цвета",
                            icon = ExteraIcons.Refresh,
                            iconContainerColor = scheme.errorContainer,
                            iconTint = scheme.onErrorContainer,
                            index = 1,
                            count = 2,
                            onClick = { dialogState = PickerDialogState.ResetConfirm },
                        )
                    }
                }
            }
        }

        when (val st = dialogState) {
            PickerDialogState.Style -> {
                SingleChoiceDialog(
                    title = "Стиль чипсов",
                    options = listOf(
                        ChipFoldersConfig.STYLE_FILLED to "Заливка",
                        ChipFoldersConfig.STYLE_OUTLINED to "Контур",
                        ChipFoldersConfig.STYLE_GHOST to "Призрачный",
                    ),
                    selected = style,
                    onDismiss = { dialogState = PickerDialogState.None },
                    onSelect = {
                        ChipFoldersConfig.style = it
                        dialogState = PickerDialogState.None
                    },
                )
            }
            PickerDialogState.Shape -> {
                SingleChoiceDialog(
                    title = "Форма чипсов",
                    options = listOf(
                        ChipFoldersConfig.SHAPE_CAPSULE to "Капсула",
                        ChipFoldersConfig.SHAPE_ROUNDED to "Скруглённая",
                        ChipFoldersConfig.SHAPE_SOFT to "Мягкая",
                        ChipFoldersConfig.SHAPE_SQUARE to "Квадратная",
                        ChipFoldersConfig.SHAPE_DYNAMIC to "Динамическая",
                        ChipFoldersConfig.SHAPE_EXPRESSIVE to "Экспрессивная",
                        ChipFoldersConfig.SHAPE_ALTERNATIVE to "Альтернативная",
                        ChipFoldersConfig.SHAPE_CUSTOM to "Своя",
                    ),
                    selected = shape,
                    onDismiss = { dialogState = PickerDialogState.None },
                    onSelect = {
                        ChipFoldersConfig.shape = it
                        dialogState = PickerDialogState.None
                    },
                )
            }
            PickerDialogState.Anim -> {
                SingleChoiceDialog(
                    title = "Анимация переключения",
                    options = listOf(
                        ChipFoldersConfig.ANIM_NONE to "Нет",
                        ChipFoldersConfig.ANIM_JELLY to "Желе",
                        ChipFoldersConfig.ANIM_SQUEEZE to "Сжатие",
                        ChipFoldersConfig.ANIM_PRESS to "Прожатие",
                        ChipFoldersConfig.ANIM_SPRING to "Пружина",
                    ),
                    selected = anim,
                    onDismiss = { dialogState = PickerDialogState.None },
                    onSelect = {
                        ChipFoldersConfig.anim = it
                        dialogState = PickerDialogState.None
                    },
                )
            }
            PickerDialogState.Size -> {
                SingleChoiceDialog(
                    title = "Размер панели",
                    options = listOf(
                        ChipFoldersConfig.SIZE_COMPACT to "Компактный (44 dp)",
                        ChipFoldersConfig.SIZE_DEFAULT to "Обычный (48 dp)",
                        ChipFoldersConfig.SIZE_LARGE to "Крупный (52 dp)",
                        ChipFoldersConfig.SIZE_CUSTOM to "Свой",
                    ),
                    selected = size,
                    onDismiss = { dialogState = PickerDialogState.None },
                    onSelect = {
                        ChipFoldersConfig.size = it
                        dialogState = PickerDialogState.None
                    },
                )
            }
            PickerDialogState.Spacing -> {
                SingleChoiceDialog(
                    title = "Промежутки между чипсами",
                    options = listOf(
                        ChipFoldersConfig.SPACING_TIGHT to "Плотно (2 dp)",
                        ChipFoldersConfig.SPACING_DEFAULT to "Обычно (6 dp)",
                        ChipFoldersConfig.SPACING_WIDE to "Свободно (12 dp)",
                        ChipFoldersConfig.SPACING_CUSTOM to "Свои",
                    ),
                    selected = spacing,
                    onDismiss = { dialogState = PickerDialogState.None },
                    onSelect = {
                        ChipFoldersConfig.spacing = it
                        dialogState = PickerDialogState.None
                    },
                )
            }
            PickerDialogState.ResetConfirm -> {
                AlertDialog(
                    onDismissRequest = { dialogState = PickerDialogState.None },
                    title = { Text("Сбросить настройки?") },
                    text = {
                        Text("Все параметры чипсов папок будут возвращены к значениям по умолчанию.")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                ChipFoldersConfig.resetDefaults()
                                dialogState = PickerDialogState.None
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
                        TextButton(onClick = { dialogState = PickerDialogState.None }) {
                            Text(LocaleController.getString(R.string.Cancel))
                        }
                    },
                )
            }
            is PickerDialogState.ColorTarget -> {
                ChipColorPickerDialog(
                    title = st.title,
                    initialColor = st.currentColor,
                    onDismiss = { dialogState = PickerDialogState.None },
                    onReset = {
                        st.onApply(0)
                        dialogState = PickerDialogState.None
                    },
                    onConfirm = { picked ->
                        st.onApply(picked)
                        dialogState = PickerDialogState.None
                    },
                )
            }
            PickerDialogState.None -> Unit
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ColorPickerRow(
    title: String,
    color: Int,
    enabled: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val subtitle = if (color == 0) {
        "По умолчанию"
    } else {
        String.format(Locale.US, "#%08X", color)
    }
    ExteraSegmentedRow(
        title = title,
        subtitle = subtitle,
        index = index,
        count = count,
        enabled = enabled,
        onClick = onClick,
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (color != 0) Color(color) else scheme.surfaceContainerHighest,
                        )
                        .border(
                            width = 1.dp,
                            color = scheme.outlineVariant,
                            shape = CircleShape,
                        ),
                )
                Icon(
                    imageVector = ExteraIcons.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SliderCardRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    index: Int,
    count: Int,
    onValueChange: (Float) -> Unit,
) {
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = shapes.shape,
        color = MaterialTheme.exteraSurface.cardContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = scheme.secondaryContainer,
                ) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                valueRange = valueRange,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SingleChoiceDialog(
    title: String,
    options: List<Pair<Int, String>>,
    selected: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                options.forEach { (value, label) ->
                    val isSelected = value == selected
                    Surface(
                        onClick = { onSelect(value) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            RadioButton(selected = isSelected, onClick = null)
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipColorPickerDialog(
    title: String,
    initialColor: Int,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val startArgb = if (initialColor != 0) initialColor else 0xFF6750A4.toInt()
    var alpha by remember(title, initialColor) { mutableFloatStateOf(AndroidColor.alpha(startArgb) / 255f) }
    var red by remember(title, initialColor) { mutableFloatStateOf(AndroidColor.red(startArgb) / 255f) }
    var green by remember(title, initialColor) { mutableFloatStateOf(AndroidColor.green(startArgb) / 255f) }
    var blue by remember(title, initialColor) { mutableFloatStateOf(AndroidColor.blue(startArgb) / 255f) }
    var hexInput by remember(title, initialColor) {
        mutableStateOf(String.format(Locale.US, "%08X", startArgb))
    }
    var hexError by remember(title, initialColor) { mutableStateOf(false) }

    val currentColor = AndroidColor.argb(
        (alpha * 255f).roundToInt().coerceIn(0, 255),
        (red * 255f).roundToInt().coerceIn(0, 255),
        (green * 255f).roundToInt().coerceIn(0, 255),
        (blue * 255f).roundToInt().coerceIn(0, 255),
    )

    val presets = remember {
        listOf(
            0xFF6750A4.toInt(),
            0xFF3390EC.toInt(),
            0xFF00897B.toInt(),
            0xFF43A047.toInt(),
            0xFFFB8C00.toInt(),
            0xFFE53935.toInt(),
            0xFFD81B60.toInt(),
            0xFF5E35B1.toInt(),
            0xFF1E1E1E.toInt(),
            0xFFFFFFFF.toInt(),
            0x3D3390EC,
            0x1F888888,
        )
    }

    fun applyArgb(c: Int) {
        alpha = AndroidColor.alpha(c) / 255f
        red = AndroidColor.red(c) / 255f
        green = AndroidColor.green(c) / 255f
        blue = AndroidColor.blue(c) / 255f
        hexInput = String.format(Locale.US, "%08X", c)
        hexError = false
    }

    fun updateChannel(
        newA: Float = alpha,
        newR: Float = red,
        newG: Float = green,
        newB: Float = blue,
    ) {
        alpha = newA
        red = newR
        green = newG
        blue = newB
        hexInput = String.format(
            Locale.US,
            "%08X",
            AndroidColor.argb(
                (newA * 255f).roundToInt().coerceIn(0, 255),
                (newR * 255f).roundToInt().coerceIn(0, 255),
                (newG * 255f).roundToInt().coerceIn(0, 255),
                (newB * 255f).roundToInt().coerceIn(0, 255),
            ),
        )
        hexError = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(currentColor))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val clean = raw.uppercase(Locale.US).replace("#", "").take(8)
                            hexInput = clean
                            if (clean.length == 6 || clean.length == 8) {
                                val parsed = runCatching { AndroidColor.parseColor("#$clean") }.getOrNull()
                                if (parsed != null) {
                                    alpha = AndroidColor.alpha(parsed) / 255f
                                    red = AndroidColor.red(parsed) / 255f
                                    green = AndroidColor.green(parsed) / 255f
                                    blue = AndroidColor.blue(parsed) / 255f
                                    hexError = false
                                } else {
                                    hexError = true
                                }
                            } else {
                                hexError = true
                            }
                        },
                        label = { Text("HEX (AARRGGBB)") },
                        isError = hexError,
                        supportingText = if (hexError) {
                            { Text("Введите 6 или 8 hex-символов") }
                        } else null,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.weight(1f),
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    presets.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(preset))
                                .border(
                                    width = if (preset == currentColor) 2.dp else 1.dp,
                                    color = if (preset == currentColor) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = CircleShape,
                                )
                                .clickable { applyArgb(preset) },
                        )
                    }
                }

                CompactColorSlider("A", alpha) { updateChannel(newA = it) }
                CompactColorSlider("R", red) { updateChannel(newR = it) }
                CompactColorSlider("G", green) { updateChannel(newG = it) }
                CompactColorSlider("B", blue) { updateChannel(newB = it) }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onReset) {
                    Text("Сброс")
                }
                TextButton(onClick = onDismiss) {
                    Text(LocaleController.getString(R.string.Cancel))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !hexError,
                onClick = { onConfirm(currentColor) },
            ) {
                Text(LocaleController.getString(R.string.OK))
            }
        },
    )
}

@Composable
private fun CompactColorSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.size(width = 16.dp, height = 20.dp),
        )
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${(value * 255f).roundToInt()}",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.size(width = 30.dp, height = 20.dp),
        )
    }
}
