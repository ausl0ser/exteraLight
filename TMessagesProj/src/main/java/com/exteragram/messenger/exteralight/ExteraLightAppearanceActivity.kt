/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraMaterialShapes
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSwitchRow
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.MorphPolygonShape
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import com.exteragram.messenger.exteralight.m3e.ExteraM3Palette
import com.exteragram.messenger.exteralight.preview.ExteraFeaturePreviewCard
import com.exteragram.messenger.exteralight.preview.M3eSystemUiPreview
import com.exteragram.messenger.exteralight.preview.MorphingElementsPreview
import com.exteragram.messenger.exteralight.preview.TactilePressPreview
import com.exteragram.messenger.preferences.appearance.MonetPaletteSheet
import com.exteragram.messenger.utils.ui.MonetUtils
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import java.lang.ref.WeakReference
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ThemeActivity

class ExteraLightAppearanceActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "Внешний вид"

    private var uiTick by mutableIntStateOf(0)

    private companion object {
        val PREVIEW_SHAPES = intArrayOf(
            Md3MorphMath.SHAPE_SQUIRCLE,
            Md3MorphMath.SHAPE_COOKIE_10,
            Md3MorphMath.SHAPE_BURST_8,
            Md3MorphMath.SHAPE_CLOVER_4,
            Md3MorphMath.SHAPE_FLOWER_6,
            Md3MorphMath.SHAPE_COOKIE_4,
            Md3MorphMath.SHAPE_COOKIE_6,
            Md3MorphMath.SHAPE_COOKIE_7,
            Md3MorphMath.SHAPE_COOKIE_12,
            Md3MorphMath.SHAPE_CLOVER_8,
            Md3MorphMath.SHAPE_SUNNY,
            Md3MorphMath.SHAPE_PUFFY_DIAMOND,
            Md3MorphMath.SHAPE_GEM,
            Md3MorphMath.SHAPE_ARCH,
            Md3MorphMath.SHAPE_HEART,
        )
    }

    override fun onResume() {
        super.onResume()
        uiTick++
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        var previewShapeStep by remember { mutableIntStateOf(1) }
        var overridePreviewShape by remember { mutableStateOf<Int?>(null) }
        var showFabDialog by remember { mutableStateOf(false) }

        DisposableEffect(Unit) {
            val weakSelf = WeakReference(this@ExteraLightAppearanceActivity)
            val nc = NotificationCenter.getGlobalInstance()
            val delegate = NotificationCenter.NotificationCenterDelegate { _, _, _ ->
                val self = weakSelf.get() ?: return@NotificationCenterDelegate
                if (!self.isFinishing && !self.isFinished && self.fragmentView != null) {
                    self.uiTick++
                }
            }
            nc.addObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
            onDispose {
                nc.removeObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
            }
        }

        // Привязка к uiTick для перечитывания настроек и активной темы
        val tick = uiTick
        val morphFab = remember(tick) { ExteraLightStyleConfig.morphingFabEnabled }
        val morphCheckboxes = remember(tick) { ExteraLightStyleConfig.morphingCheckboxesEnabled }
        val expressiveTabs = remember(tick) { ExteraLightStyleConfig.expressiveNavIndicatorEnabled }
        val morphLoaders = remember(tick) { ExteraLightStyleConfig.morphingLoadersEnabled }
        val m3eSystemUiEnabled = remember(tick) { ExteraLightStyleConfig.m3ExpressiveSystemUiEnabled }
        val tactilePressEnabled = remember(tick) { ExteraLightStyleConfig.tactilePressEnabled }
        val fabMode = remember(tick) { ExteraLightStyleConfig.fabShapeMode }
        val fabLabel = remember(tick) { ExteraLightStyleConfig.fabModeLabel(fabMode) }
        val avatarLabel = remember(tick) { ExteraLightStyleConfig.avatarShapeLabel() }

        val activeTheme = remember(tick) { Theme.getActiveTheme() }
        val monetSupported = remember { MonetUtils.isSupported() }
        val isMonetTheme = activeTheme != null && activeTheme.isMonet()
        val customMonetPalette = remember(tick) {
            if (activeTheme != null) MonetUtils.getCustomPalette(activeTheme.getKey()) else null
        }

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
                            text = "Внешний вид",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = "Анимации M3E, формы и цвета",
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
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "morph_preview") {
                    val activeShapeId = overridePreviewShape
                        ?: PREVIEW_SHAPES[Math.floorMod(previewShapeStep, PREVIEW_SHAPES.size)]
                    val activeLabel = overridePreviewShape?.let {
                        fabLabel
                    } ?: ExteraLightStyleConfig.avatarShapeLabel(activeShapeId)
                    val anyMotionOn = morphFab || morphCheckboxes || expressiveTabs || morphLoaders

                    MorphShowcaseCard(
                        shapeId = activeShapeId,
                        shapeLabel = activeLabel,
                        wavyActive = anyMotionOn,
                        onClick = {
                            overridePreviewShape = null
                            previewShapeStep = (previewShapeStep + 1) % PREVIEW_SHAPES.size
                        },
                    )
                }

                item(key = "m3e_system_preview") {
                    ExteraFeaturePreviewCard(
                        title = "Material 3 Expressive",
                        subtitle = "Диалоги 28dp, шторки с handle, меню 16dp и контролы",
                        icon = ExteraIcons.Palette,
                        checked = m3eSystemUiEnabled,
                        onCheckedChange = { enabled ->
                            ExteraLightStyleConfig.m3ExpressiveSystemUiEnabled = enabled
                            ExteraM3Palette.invalidate()
                            Theme.applyCommonTheme()
                            uiTick++
                            parentLayout?.rebuildFragments(0)
                        },
                    ) {
                        M3eSystemUiPreview(enabled = m3eSystemUiEnabled)
                    }
                }

                item(key = "tactile_press_preview") {
                    ExteraFeaturePreviewCard(
                        title = "Прожимаемый интерфейс",
                        subtitle = "Лёгкое пружинное сжатие карточек, кнопок и строк",
                        icon = ExteraIcons.Bolt,
                        checked = tactilePressEnabled,
                        onCheckedChange = { enabled ->
                            ExteraLightStyleConfig.tactilePressEnabled = enabled
                            uiTick++
                            parentLayout?.rebuildFragments(0)
                        },
                    ) {
                        TactilePressPreview(enabled = tactilePressEnabled)
                    }
                }

                item(key = "animations_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = scheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            MorphingElementsPreview(
                                morphFab = morphFab,
                                morphCheckboxes = morphCheckboxes,
                                expressiveTabs = expressiveTabs,
                                morphLoaders = morphLoaders,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        ExteraSegmentedSection(title = "Анимации и эффекты") {
                            ExteraSegmentedSwitchRow(
                                title = "Морфинг FAB",
                                subtitle = "Кнопка создания чата плавно морфится на пружине при появлении и нажатии",
                                icon = ExteraIcons.AutoAwesome,
                                checked = morphFab,
                                onCheckedChange = {
                                    ExteraLightStyleConfig.morphingFabEnabled = it
                                    uiTick++
                                },
                                index = 0,
                                count = 4,
                            )
                            ExteraSegmentedSwitchRow(
                                title = "Морфинг чекбоксов",
                                subtitle = "При выделении чатов и сообщений круг превращается в мягкую восьмиконечную звезду",
                                icon = ExteraIcons.CheckBox,
                                checked = morphCheckboxes,
                                onCheckedChange = {
                                    ExteraLightStyleConfig.morphingCheckboxesEnabled = it
                                    uiTick++
                                },
                                index = 1,
                                count = 4,
                            )
                            ExteraSegmentedSwitchRow(
                                title = "Упругие вкладки",
                                subtitle = "Пружинное сжатие индикатора нижней навигации и папок при свайпах",
                                icon = ExteraIcons.Tab,
                                checked = expressiveTabs,
                                onCheckedChange = {
                                    ExteraLightStyleConfig.expressiveNavIndicatorEnabled = it
                                    uiTick++
                                },
                                index = 2,
                                count = 4,
                            )
                            ExteraSegmentedSwitchRow(
                                title = "Морфинг лоадеров",
                                subtitle = "Фигурные индикаторы загрузки в списках и чатах; плеер не затрагивается",
                                icon = ExteraIcons.Refresh,
                                checked = morphLoaders,
                                onCheckedChange = {
                                    ExteraLightStyleConfig.morphingLoadersEnabled = it
                                    uiTick++
                                },
                                index = 3,
                                count = 4,
                            )
                        }
                    }
                }

                item(key = "shapes_colors_section") {
                    data class ShapeColorRow(
                        val title: String,
                        val subtitle: String,
                        val icon: ImageVector,
                        val iconContainerColor: Color,
                        val iconTint: Color,
                        val trailingText: String,
                        val enabled: Boolean = true,
                        val onClick: (() -> Unit)?,
                    )

                    val rows = buildList {
                        add(
                            ShapeColorRow(
                                title = "Форма кнопки FAB",
                                subtitle = if (morphFab) {
                                    "Фигура кнопки создания чата"
                                } else {
                                    "Включите «Морфинг FAB» выше"
                                },
                                icon = ExteraIcons.AutoAwesome,
                                iconContainerColor = scheme.primaryContainer,
                                iconTint = scheme.onPrimaryContainer,
                                trailingText = fabLabel,
                                enabled = morphFab,
                                onClick = if (morphFab) ({ showFabDialog = true }) else null,
                            ),
                        )
                        add(
                            ShapeColorRow(
                                title = "Форма аватарок",
                                subtitle = "Форма миниатюр профилей, чатов и каналов",
                                icon = ExteraIcons.Face,
                                iconContainerColor = scheme.secondaryContainer,
                                iconTint = scheme.onSecondaryContainer,
                                trailingText = avatarLabel,
                                onClick = {
                                    if (parentActivity != null) {
                                        showSheet(AvatarShapeSheet(this@ExteraLightAppearanceActivity))
                                    }
                                },
                            ),
                        )
                        if (monetSupported) {
                            val monetVal = when {
                                isMonetTheme && customMonetPalette != null -> "Настроена"
                                isMonetTheme -> "Стандартная"
                                else -> "Выбрать тему"
                            }
                            add(
                                ShapeColorRow(
                                    title = "Палитра Monet",
                                    subtitle = if (isMonetTheme) {
                                        "Оттенки акцента и поверхностей Material You"
                                    } else {
                                        "Сначала выберите тему Monet"
                                    },
                                    icon = ExteraIcons.ColorLens,
                                    iconContainerColor = scheme.tertiaryContainer,
                                    iconTint = scheme.onTertiaryContainer,
                                    trailingText = monetVal,
                                    onClick = { openMonetPalette() },
                                ),
                            )
                        }
                    }

                    ExteraSegmentedSection(title = "Формы и цвета") {
                        rows.forEachIndexed { index, row ->
                            ExteraSegmentedRow(
                                title = row.title,
                                subtitle = row.subtitle,
                                icon = row.icon,
                                iconContainerColor = row.iconContainerColor,
                                iconTint = row.iconTint,
                                trailingText = row.trailingText,
                                showChevron = true,
                                enabled = row.enabled,
                                index = index,
                                count = rows.size,
                                onClick = row.onClick,
                            )
                        }
                    }
                }
            }
        }

        if (showFabDialog) {
            FabShapePickerDialog(
                currentMode = fabMode,
                onDismiss = { showFabDialog = false },
                onSelect = { mode ->
                    ExteraLightStyleConfig.fabShapeMode = mode
                    val mathShape = ExteraLightStyleConfig.fabModeToMathShape(mode)
                    val idx = PREVIEW_SHAPES.indexOf(mathShape)
                    if (idx >= 0) {
                        previewShapeStep = idx
                        overridePreviewShape = null
                    } else {
                        overridePreviewShape = mathShape
                    }
                    uiTick++
                    showFabDialog = false
                },
            )
        }
    }

    private fun openMonetPalette() {
        val activeTheme = Theme.getActiveTheme()
        if (activeTheme != null && activeTheme.isMonet()) {
            if (parentActivity != null) {
                showSheet(MonetPaletteSheet(this, activeTheme, Theme.isCurrentThemeNight()))
            }
        } else {
            showInfoBulletin("Выберите тему Monet, затем откройте детальную палитру")
            openFragment(ThemeActivity(ThemeActivity.THEME_TYPE_OTHER))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MorphShowcaseCard(
    shapeId: Int,
    shapeLabel: String,
    wavyActive: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var prevShapeId by remember { mutableIntStateOf(shapeId) }
    var targetShapeId by remember { mutableIntStateOf(shapeId) }
    val morphProgress = remember { Animatable(1f) }
    val morphSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    LaunchedEffect(shapeId) {
        if (targetShapeId != shapeId) {
            prevShapeId = targetShapeId
            targetShapeId = shapeId
            morphProgress.snapTo(0f)
            morphProgress.animateTo(1f, animationSpec = morphSpec)
        }
    }

    val morph = remember(prevShapeId, targetShapeId) {
        Morph(
            ExteraMaterialShapes.fromMathShape(prevShapeId),
            ExteraMaterialShapes.fromMathShape(targetShapeId),
        )
    }
    val frac = morphProgress.value

    val spinDegState = if (wavyActive) {
        val infinite = rememberInfiniteTransition(label = "showcaseSpin")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "showcaseSpinDeg",
        )
    } else {
        null
    }
    val shape = MorphPolygonShape(morph, frac, 0f)

    Surface(
        onClick = onClick,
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
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                rotationZ = spinDegState?.value ?: 0f
                            }
                            .clip(shape)
                            .background(scheme.primary),
                    )
                    Icon(
                        imageVector = ExteraIcons.Palette,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Фигуры MD3 Expressive",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        ExteraStatusPill(
                            text = shapeLabel,
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                        )
                    }
                    Text(
                        text = "Предпросмотр морфинга фигур",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            val strokePx = with(LocalDensity.current) { 2.dp.toPx() }
            LinearWavyProgressIndicator(
                progress = { 1f },
                color = scheme.primary,
                trackColor = scheme.surfaceContainerHighest,
                stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                wavelength = 26.dp,
                amplitude = { if (wavyActive) 0.75f else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FabShapePickerDialog(
    currentMode: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val modes = remember { (0..ExteraLightStyleConfig.FAB_MODE_MAX).toList() }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (currentMode - 1).coerceAtLeast(0),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Форма кнопки FAB") },
        text = {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                modifier = Modifier.height(340.dp),
            ) {
                itemsIndexed(modes, key = { _, mode -> mode }) { index, mode ->
                    val selected = mode == currentMode
                    Surface(
                        onClick = { onSelect(mode) },
                        shape = ListItemDefaults.segmentedShapes(index = index, count = modes.size).shape,
                        color = if (selected) {
                            scheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            scheme.surfaceContainerHigh
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            if (mode == 0) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(
                                            if (selected) scheme.primary else scheme.secondaryContainer,
                                        ),
                                ) {
                                    Icon(
                                        imageVector = ExteraIcons.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (selected) scheme.onPrimary else scheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                val shape = remember(mode) {
                                    RoundedPolygonShape(ExteraMaterialShapes.fromFabMode(mode))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(shape)
                                        .background(
                                            if (selected) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.5f),
                                        ),
                                )
                            }
                            Text(
                                text = ExteraLightStyleConfig.fabModeLabel(mode),
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            RadioButton(selected = selected, onClick = null)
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
