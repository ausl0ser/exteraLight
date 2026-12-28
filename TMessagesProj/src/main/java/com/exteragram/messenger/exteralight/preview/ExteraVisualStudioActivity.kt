/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.preview

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.exteragram.messenger.DividerStyle
import com.exteragram.messenger.GlassOutlineStyle
import com.exteragram.messenger.HeaderBlurStyle
import com.exteragram.messenger.dividerStyle as exteraDividerStyle
import com.exteragram.messenger.glassMessageMenu as exteraGlassMessageMenu
import com.exteragram.messenger.glassOutlineStyle as exteraGlassOutlineStyle
import com.exteragram.messenger.headerBlurStyle as exteraHeaderBlurStyle
import com.exteragram.messenger.sectionsSeparatedHeaders as exteraSectionsSeparatedHeaders
import com.exteragram.messenger.exteralight.AvatarShapeSheet
import com.exteragram.messenger.exteralight.ExteraFontManager
import com.exteragram.messenger.exteralight.ExteraFontsActivity
import com.exteragram.messenger.exteralight.ExteraLightMediaActivity
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import com.exteragram.messenger.exteralight.chipfolders.ChipFoldersConfig
import com.exteragram.messenger.exteralight.chipfolders.ChipFoldersPreferencesActivity
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraMetricTextStyles
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraPressScale
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import com.exteragram.messenger.exteralight.m3e.ExteraM3Palette
import com.exteragram.messenger.exteralight.modularsections.ModularSectionsConfig
import com.exteragram.messenger.exteralight.modularsections.ModularSectionsPreferencesActivity
import com.exteragram.messenger.preferences.appearance.MonetPaletteSheet
import com.exteragram.messenger.utils.ui.MonetUtils
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ThemeActivity
import java.lang.ref.WeakReference

class ExteraVisualStudioActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "Визуальная студия"

    private var uiTick by mutableIntStateOf(0)
    private var fontsTick by mutableIntStateOf(0)
    private var savedPage: Int = 0
    private var lastNonSegmentsDividerStyle: DividerStyle = DividerStyle.LINE

    private enum class StudioSlide(val shortTitle: String, val icon: ImageVector) {
        M3E("M3E", ExteraIcons.Palette),
        TACTILE("Прожатие", ExteraIcons.Bolt),
        MORPH("Морфинг", ExteraIcons.AutoAwesome),
        AVATARS("Аватары", ExteraIcons.Face),
        CHIP_FOLDERS("Чипсы", ExteraIcons.Tab),
        MODULAR_SECTIONS("Секции", ExteraIcons.FolderOpen),
        GLASS("Стекло", ExteraIcons.Visibility),
        WAVY_AUDIO("Волна", ExteraIcons.GraphicEq),
        FONTS("Шрифты", ExteraIcons.Edit),
        MONET("Monet", ExteraIcons.ColorLens),
        MEDIA_PINCH("Сетка", ExteraIcons.PhotoLibrary),
        CONVERTER("Конвертер", ExteraIcons.Sync),
        CALCULATOR("Калькулятор", ExteraIcons.Speed),
    }

    private companion object {
        val QUICK_AVATAR_MODES = listOf(
            ExteraLightStyleConfig.AVATAR_SHAPE_DEFAULT,
            ExteraLightStyleConfig.AVATAR_SHAPE_SQUIRCLE,
            ExteraLightStyleConfig.AVATAR_SHAPE_COOKIE,
            ExteraLightStyleConfig.AVATAR_SHAPE_CLOVER,
            ExteraLightStyleConfig.AVATAR_SHAPE_SUNNY,
            ExteraLightStyleConfig.AVATAR_SHAPE_ARCH,
            ExteraLightStyleConfig.AVATAR_SHAPE_HEART,
        )
    }

    override fun onResume() {
        super.onResume()
        uiTick++
        fontsTick++
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

        DisposableEffect(Unit) {
            val weakSelf = WeakReference(this@ExteraVisualStudioActivity)
            val delegate = NotificationCenter.NotificationCenterDelegate { _, _, _ ->
                weakSelf.get()?.let { self ->
                    if (!self.isFinishing && !self.isFinished && self.fragmentView != null) {
                        self.uiTick++
                    }
                }
            }
            val fontListener = object : ExteraFontManager.Listener {
                override fun onFontsStateChanged() {
                    AndroidUtilities.runOnUIThread {
                        val self = weakSelf.get() ?: return@runOnUIThread
                        if (!self.isFinishing && !self.isFinished && self.fragmentView != null) {
                            self.fontsTick++
                            self.uiTick++
                        }
                    }
                }
            }
            val globalNc = NotificationCenter.getGlobalInstance()
            globalNc.addObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
            globalNc.addObserver(delegate, NotificationCenter.didSetNewTheme)
            globalNc.addObserver(delegate, NotificationCenter.themeAccentListUpdated)
            ExteraFontManager.addListener(fontListener)
            onDispose {
                globalNc.removeObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
                globalNc.removeObserver(delegate, NotificationCenter.didSetNewTheme)
                globalNc.removeObserver(delegate, NotificationCenter.themeAccentListUpdated)
                ExteraFontManager.removeListener(fontListener)
            }
        }

        val slides = remember { StudioSlide.entries }
        val tick = uiTick

        val m3eSystemUiEnabled = remember(tick) { ExteraLightStyleConfig.m3ExpressiveSystemUiEnabled }
        val tactilePressEnabled = remember(tick) { ExteraLightStyleConfig.tactilePressEnabled }
        val morphFab = remember(tick) { ExteraLightStyleConfig.morphingFabEnabled }
        val morphCheckboxes = remember(tick) { ExteraLightStyleConfig.morphingCheckboxesEnabled }
        val expressiveTabs = remember(tick) { ExteraLightStyleConfig.expressiveNavIndicatorEnabled }
        val morphLoaders = remember(tick) { ExteraLightStyleConfig.morphingLoadersEnabled }
        val mediaGridPinchEnabled = remember(tick) { ExteraLightStyleConfig.mediaGridPinchEnabled }
        val inlineHighlightsEnabled = remember(tick) { ExteraLightStyleConfig.inlineHighlightsEnabled }
        val inlineCalculatorEnabled = remember(tick) { ExteraLightStyleConfig.inlineCalculatorEnabled }
        val avatarShapeMode = remember(tick) { ExteraLightStyleConfig.avatarShapeMode }
        val wavySeekbarEnabled = remember(tick) { ExteraLightStyleConfig.wavySeekbarEnabled }
        val customFontId = remember(tick) { ExteraLightStyleConfig.customFontId }

        val chipState = remember(tick) { ChipFoldersConfig.getState() }
        val modularState = remember(tick) { ModularSectionsConfig.getState() }
        val sectionRadiusDp = remember(tick) { ModularSectionsConfig.getSectionRadiusDp() }
        val telegramSegmentsEnabled = remember(tick) { exteraDividerStyle == DividerStyle.SEGMENTS }

        val currentGlassOutline = remember(tick) { exteraGlassOutlineStyle }
        val currentGlassMenu = remember(tick) { exteraGlassMessageMenu }
        val currentHeaderBlur = remember(tick) {
            val raw = exteraHeaderBlurStyle
            when {
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> HeaderBlurStyle.DEFAULT
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && raw == HeaderBlurStyle.PROGRESSIVE -> HeaderBlurStyle.DEFAULT
                else -> raw
            }
        }

        val catalog = remember { ExteraFontManager.getCatalog() }
        val currentFontsTick = fontsTick
        val activeFontEntry = remember(customFontId, catalog) {
            if (customFontId.isBlank()) null else catalog.firstOrNull { it.id == customFontId }
        }
        val activeFontTypeface = remember(customFontId, currentFontsTick) {
            if (customFontId.isBlank()) null else ExteraFontManager.getPreviewTypeface(customFontId)
        }
        val downloadedFonts = remember(currentFontsTick, catalog) {
            catalog.filter { ExteraFontManager.isDownloaded(it.id) }
        }

        val activeTheme = remember(tick) { Theme.getActiveTheme() }
        val monetSupported = remember { MonetUtils.isSupported() }
        val isMonetTheme = activeTheme != null && activeTheme.isMonet()
        val isNight = remember(tick) { Theme.isCurrentThemeNight() }
        val customMonetPalette = remember(tick, activeTheme) {
            if (activeTheme != null) MonetUtils.getCustomPalette(activeTheme.getKey()) else null
        }

        val pagerState = rememberPagerState(
            initialPage = savedPage.coerceIn(0, slides.lastIndex),
            pageCount = { slides.size },
        )
        val chipRowState = rememberLazyListState()
        LaunchedEffect(pagerState.currentPage) {
            savedPage = pagerState.currentPage
            chipRowState.animateScrollToItem((pagerState.currentPage - 1).coerceAtLeast(0))
        }

        val scope = rememberCoroutineScope()
        val scheme = MaterialTheme.colorScheme
        val surfaceTokens = MaterialTheme.exteraSurface
        val safe = LocalExteraSafeInsets.current
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val bottomInset = maxOf(safe.bottom, navBottom)

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = surfaceTokens.screenBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Визуальная студия",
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
                    actions = {
                        Surface(
                            shape = CircleShape,
                            color = scheme.secondaryContainer,
                            modifier = Modifier.padding(end = 12.dp),
                        ) {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${slides.size}",
                                style = ExteraMetricTextStyles.metricLabel,
                                color = scheme.onSecondaryContainer,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = surfaceTokens.topBarContainer,
                        scrolledContainerColor = surfaceTokens.topBarScrolledContainer,
                    ),
                    windowInsets = rememberExteraTopBarWindowInsets(),
                )
            },
            bottomBar = {
                Surface(
                    color = surfaceTokens.topBarContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(
                                start = 16.dp + safe.left,
                                end = 16.dp + safe.right,
                                bottom = (bottomInset - navBottom).coerceAtLeast(0.dp) + 12.dp,
                            ),
                    ) {
                        HorizontalDivider(
                            color = scheme.outlineVariant.copy(alpha = 0.4f),
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        val progress by animateFloatAsState(
                            targetValue = (pagerState.currentPage + 1f) / slides.size.toFloat(),
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                            label = "studioProgress",
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = scheme.primary,
                            trackColor = scheme.surfaceContainerHighest,
                            drawStopIndicator = {},
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape),
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        val isFirst = pagerState.currentPage == 0
                        val isLast = pagerState.currentPage == pagerState.pageCount - 1
                        val backInteraction = remember { MutableInteractionSource() }
                        val nextInteraction = remember { MutableInteractionSource() }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (!isFirst) {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                        }
                                    }
                                },
                                enabled = !isFirst,
                                interactionSource = backInteraction,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .exteraPressScale(backInteraction, pressedScale = 0.96f),
                            ) {
                                Text(
                                    text = "Назад",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Button(
                                onClick = {
                                    if (isLast) {
                                        navigateBack()
                                    } else {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    }
                                },
                                interactionSource = nextInteraction,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .exteraPressScale(nextInteraction, pressedScale = 0.96f),
                            ) {
                                Text(
                                    text = if (isLast) "Готово" else "Далее",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!isLast) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = ExteraIcons.KeyboardArrowRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding(),
                        start = safe.left,
                        end = safe.right,
                    ),
            ) {
                Surface(
                    color = surfaceTokens.topBarContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LazyRow(
                            state = chipRowState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            itemsIndexed(slides, key = { _, slide -> slide.name }) { index, slide ->
                                val selected = pagerState.currentPage == index
                                val chipInteraction = remember { MutableInteractionSource() }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(index) }
                                    },
                                    interactionSource = chipInteraction,
                                    shape = CircleShape,
                                    label = {
                                        Text(
                                            text = slide.shortTitle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = slide.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = scheme.primaryContainer,
                                        selectedLabelColor = scheme.onPrimaryContainer,
                                        selectedLeadingIconColor = scheme.onPrimaryContainer,
                                    ),
                                    modifier = Modifier.exteraPressScale(chipInteraction, pressedScale = 0.95f),
                                )
                            }
                        }
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) { page ->
                    when (slides[page]) {
                        StudioSlide.M3E -> StudioSwitchSlide(
                            title = "Material 3 Expressive",
                            description = "Обновляет диалоги, шторки, всплывающие меню и системные переключатели до единого выразительного стиля M3E с мягкими скруглениями и палитрой Monet.",
                            switchTitle = "Стиль M3E для системного UI",
                            switchSubtitle = if (m3eSystemUiEnabled) "Включено · обновляет открытые экраны" else "Выключено · классический стиль",
                            icon = ExteraIcons.Palette,
                            checked = m3eSystemUiEnabled,
                            onCheckedChange = { enabled ->
                                ExteraLightStyleConfig.m3ExpressiveSystemUiEnabled = enabled
                                ExteraM3Palette.invalidate()
                                Theme.applyCommonTheme()
                                uiTick++
                                parentLayout?.rebuildFragments(0)
                            },
                            previewContent = {
                                M3eSystemUiPreview(enabled = m3eSystemUiEnabled)
                            },
                        )

                        StudioSlide.TACTILE -> StudioSwitchSlide(
                            title = "Прожимаемый интерфейс",
                            description = "Добавляет лёгкое пружинное сжатие карточек, кнопок и строк списков при удержании. Зажмите элементы в сцене выше, чтобы почувствовать тактильный отклик.",
                            switchTitle = "Пружинное сжатие при нажатии",
                            switchSubtitle = if (tactilePressEnabled) "Включено · отклик ~96%" else "Выключено · без масштабирования",
                            icon = ExteraIcons.Bolt,
                            checked = tactilePressEnabled,
                            onCheckedChange = { enabled ->
                                ExteraLightStyleConfig.tactilePressEnabled = enabled
                                uiTick++
                                parentLayout?.rebuildFragments(0)
                            },
                            previewContent = {
                                TactilePressPreview(enabled = tactilePressEnabled)
                            },
                        )

                        StudioSlide.MORPH -> {
                            val activeCount = listOf(
                                morphFab,
                                morphCheckboxes,
                                expressiveTabs,
                                morphLoaders,
                            ).count { it }
                            StudioMorphSlide(
                                title = "Морфинг и анимации",
                                description = "Нажмите на FAB, чекбоксы и вкладки в сцене, чтобы проверить физику пружин. Каждый эффект можно включить или отключить отдельно прямо здесь.",
                                activeCount = activeCount,
                                morphFab = morphFab,
                                morphCheckboxes = morphCheckboxes,
                                expressiveTabs = expressiveTabs,
                                morphLoaders = morphLoaders,
                                onToggleFab = {
                                    ExteraLightStyleConfig.morphingFabEnabled = !morphFab
                                    uiTick++
                                },
                                onToggleCheckboxes = {
                                    ExteraLightStyleConfig.morphingCheckboxesEnabled = !morphCheckboxes
                                    uiTick++
                                },
                                onToggleTabs = {
                                    ExteraLightStyleConfig.expressiveNavIndicatorEnabled = !expressiveTabs
                                    uiTick++
                                },
                                onToggleLoaders = {
                                    ExteraLightStyleConfig.morphingLoadersEnabled = !morphLoaders
                                    uiTick++
                                },
                            )
                        }

                        StudioSlide.AVATARS -> StudioCustomSlide(
                            title = "Формы аватарок",
                            description = "Смена фигур аватарок на любые из Material Design 3",
                            previewContent = {
                                AvatarShapesPreview(
                                    selectedMode = avatarShapeMode,
                                    onCycleShape = {
                                        val nextIdx = (QUICK_AVATAR_MODES.indexOf(avatarShapeMode) + 1) % QUICK_AVATAR_MODES.size
                                        ExteraLightStyleConfig.avatarShapeMode = QUICK_AVATAR_MODES[nextIdx]
                                        uiTick++
                                        parentLayout?.rebuildFragments(0)
                                    },
                                )
                            },
                            controlsContent = {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = surfaceTokens.cardContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = "Быстрый выбор фигуры",
                                                style = MaterialTheme.typography.titleMediumEmphasized,
                                                color = scheme.onSurface,
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = scheme.primaryContainer,
                                            ) {
                                                Text(
                                                    text = ExteraLightStyleConfig.avatarShapeLabel(avatarShapeMode),
                                                    style = ExteraMetricTextStyles.metricLabel,
                                                    color = scheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            QUICK_AVATAR_MODES.forEach { mode ->
                                                StudioChoiceChip(
                                                    label = ExteraLightStyleConfig.avatarShapeLabel(mode),
                                                    selected = avatarShapeMode == mode,
                                                    onClick = {
                                                        ExteraLightStyleConfig.avatarShapeMode = mode
                                                        uiTick++
                                                        parentLayout?.rebuildFragments(0)
                                                    },
                                                )
                                            }
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                if (parentActivity != null && !isFinishing && !isFinished) {
                                                    showSheet(AvatarShapeSheet(this@ExteraVisualStudioActivity))
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(text = "Все 22 формы", maxLines = 1)
                                        }
                                    }
                                }
                            },
                        )

                        StudioSlide.CHIP_FOLDERS -> StudioCustomSlide(
                            title = "Чипсы папок",
                            description = "Превращает классическую строку вкладок Telegram в выразительные M3-чипсы с заливкой, контуром, морфингом углов и тактильной анимацией нажатия.",
                            previewContent = {
                                ChipFoldersPreview(state = chipState)
                            },
                            controlsContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StudioToggleCard(
                                        title = "Стиль чипсов для папок",
                                        subtitle = if (chipState.enabled) {
                                            "${ChipFoldersConfig.styleLabel(chipState.style)} · ${ChipFoldersConfig.shapeLabel(chipState.shape)}"
                                        } else {
                                            "Выключено · классические вкладки"
                                        },
                                        icon = ExteraIcons.Tab,
                                        checked = chipState.enabled,
                                        onCheckedChange = { enabled ->
                                            ChipFoldersConfig.enabled = enabled
                                            uiTick++
                                        },
                                    )

                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = chipState.enabled,
                                        enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = 420f)) + fadeIn(),
                                        exit = shrinkVertically(spring(dampingRatio = 0.8f, stiffness = 460f)) + fadeOut(),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(24.dp),
                                            color = surfaceTokens.cardContainer,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                Text(
                                                    text = "Стиль",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = scheme.onSurface,
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    listOf(
                                                        ChipFoldersConfig.STYLE_FILLED,
                                                        ChipFoldersConfig.STYLE_OUTLINED,
                                                        ChipFoldersConfig.STYLE_GHOST,
                                                    ).forEach { st ->
                                                        StudioChoiceChip(
                                                            label = ChipFoldersConfig.styleLabel(st),
                                                            selected = chipState.style == st,
                                                            onClick = {
                                                                ChipFoldersConfig.style = st
                                                                uiTick++
                                                            },
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "Форма",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = scheme.onSurface,
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    listOf(
                                                        ChipFoldersConfig.SHAPE_EXPRESSIVE,
                                                        ChipFoldersConfig.SHAPE_CAPSULE,
                                                        ChipFoldersConfig.SHAPE_DYNAMIC,
                                                        ChipFoldersConfig.SHAPE_SQUARE,
                                                    ).forEach { sh ->
                                                        StudioChoiceChip(
                                                            label = ChipFoldersConfig.shapeLabel(sh),
                                                            selected = chipState.shape == sh,
                                                            onClick = {
                                                                ChipFoldersConfig.shape = sh
                                                                uiTick++
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    FilledTonalButton(
                                        onClick = { openFragment(ChipFoldersPreferencesActivity()) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(text = "Все настройки чипсов", maxLines = 1)
                                    }
                                }
                            },
                        )

                        StudioSlide.MODULAR_SECTIONS -> StudioCustomSlide(
                            title = "Модульные секции",
                            description = "Группирует пункты бокового меню, список чатов и экраны настроек Telegram в отдельные скруглённые карточки Material 3 с чёткими зазорами.",
                            previewContent = {
                                ModularSectionsPreview(
                                    applyDrawer = modularState.applyDrawer,
                                    applyDialogs = modularState.applyDialogs,
                                    telegramSegments = telegramSegmentsEnabled,
                                    separatePinned = modularState.separatePinned,
                                    outerRadiusDp = sectionRadiusDp.dp,
                                )
                            },
                            controlsContent = {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = surfaceTokens.cardContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            text = "Где применять карточки",
                                            style = MaterialTheme.typography.titleMediumEmphasized,
                                            color = scheme.onSurface,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            StudioChoiceChip(
                                                label = "Боковое меню",
                                                selected = modularState.applyDrawer,
                                                onClick = {
                                                    ModularSectionsConfig.applyDrawer = !modularState.applyDrawer
                                                    uiTick++
                                                },
                                            )
                                            StudioChoiceChip(
                                                label = "Список чатов",
                                                selected = modularState.applyDialogs,
                                                onClick = {
                                                    ModularSectionsConfig.applyDialogs = !modularState.applyDialogs
                                                    uiTick++
                                                },
                                            )
                                            StudioChoiceChip(
                                                label = "Настройки 126+",
                                                selected = telegramSegmentsEnabled,
                                                onClick = {
                                                    val enable = !telegramSegmentsEnabled
                                                    if (enable) {
                                                        val prev = exteraDividerStyle
                                                        if (prev != DividerStyle.SEGMENTS) {
                                                            lastNonSegmentsDividerStyle = prev
                                                        }
                                                        exteraDividerStyle = DividerStyle.SEGMENTS
                                                        exteraSectionsSeparatedHeaders = true
                                                    } else {
                                                        exteraDividerStyle = lastNonSegmentsDividerStyle
                                                    }
                                                    ExteraM3Palette.invalidate()
                                                    Theme.applyCommonTheme()
                                                    uiTick++
                                                    parentLayout?.rebuildFragments(0)
                                                },
                                            )
                                            if (modularState.applyDialogs) {
                                                StudioChoiceChip(
                                                    label = "Закрепы отдельно",
                                                    selected = modularState.separatePinned,
                                                    onClick = {
                                                        ModularSectionsConfig.separatePinned = !modularState.separatePinned
                                                        uiTick++
                                                    },
                                                )
                                            }
                                        }
                                        FilledTonalButton(
                                            onClick = { openFragment(ModularSectionsPreferencesActivity()) },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(text = "Настроить модульные секции", maxLines = 1)
                                        }
                                    }
                                }
                            },
                        )

                        StudioSlide.GLASS -> StudioCustomSlide(
                            title = "Стекло и размытие",
                            description = "Настраивает полупрозрачное контекстное меню сообщений, световой блик на контуре и стиль размытия шапки чата.",
                            previewContent = {
                                GlassAndBlurPreview(
                                    outlineStyle = currentGlassOutline,
                                    glassMenuEnabled = currentGlassMenu,
                                    headerBlurStyle = currentHeaderBlur,
                                )
                            },
                            controlsContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StudioToggleCard(
                                        title = "Стеклянное меню сообщений",
                                        subtitle = if (currentGlassMenu) "Включено · полупрозрачный слой" else "Выключено · плотная поверхность",
                                        icon = ExteraIcons.Visibility,
                                        checked = currentGlassMenu,
                                        onCheckedChange = { enabled ->
                                            exteraGlassMessageMenu = enabled
                                            uiTick++
                                        },
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = surfaceTokens.cardContainer,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Text(
                                                text = "Контур стекла",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = scheme.onSurface,
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                listOf(
                                                    GlassOutlineStyle.GLARE to "Блик",
                                                    GlassOutlineStyle.SOLID to "Сплошной",
                                                    GlassOutlineStyle.HIDDEN to "Скрыт",
                                                ).forEach { (style, label) ->
                                                    StudioChoiceChip(
                                                        label = label,
                                                        selected = currentGlassOutline == style,
                                                        onClick = {
                                                            exteraGlassOutlineStyle = style
                                                            uiTick++
                                                            parentLayout?.rebuildFragments(0)
                                                        },
                                                    )
                                                }
                                            }
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                Text(
                                                    text = "Размытие шапки",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = scheme.onSurface,
                                                )
                                                val blurOptions = buildList {
                                                    add(HeaderBlurStyle.DEFAULT to "Обычный")
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                        add(HeaderBlurStyle.PROGRESSIVE to "Прогрессивный")
                                                    }
                                                    add(HeaderBlurStyle.FADE to "Затухание")
                                                }
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    blurOptions.forEach { (style, label) ->
                                                        StudioChoiceChip(
                                                            label = label,
                                                            selected = currentHeaderBlur == style,
                                                            onClick = {
                                                                exteraHeaderBlurStyle = style
                                                                uiTick++
                                                                parentLayout?.rebuildFragments(0)
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        )

                        StudioSlide.WAVY_AUDIO -> StudioSwitchSlide(
                            title = "Волна аудиоплеера",
                            description = "Заменяет прямую полосу воспроизведения в плеере и голосовых сообщениях на живую волну Material 3 Expressive. Когда трек на паузе, линия остаётся спокойной.",
                            switchTitle = "Волнистый прогресс-бар",
                            switchSubtitle = if (wavySeekbarEnabled) "Включено · волна при воспроизведении" else "Выключено · классическая линия",
                            icon = ExteraIcons.GraphicEq,
                            checked = wavySeekbarEnabled,
                            onCheckedChange = { enabled ->
                                ExteraLightStyleConfig.wavySeekbarEnabled = enabled
                                uiTick++
                            },
                            previewContent = {
                                WavyAudioPreview(
                                    wavyEnabled = wavySeekbarEnabled,
                                    isActive = isResumed && pagerState.currentPage == page,
                                    defaultPlaying = true,
                                )
                            },
                            actionButton = {
                                FilledTonalButton(
                                    onClick = { openFragment(ExteraLightMediaActivity()) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(text = "Медиа, тексты и статус", maxLines = 1)
                                }
                            },
                        )

                        StudioSlide.FONTS -> StudioCustomSlide(
                            title = "Шрифты и типографика",
                            description = "Подменяет системный шрифт интерфейса на выбранный из каталога Google Fonts. Нажмите на переключатель в превью, чтобы оценить диалог, цифры и заголовки.",
                            previewContent = {
                                TypographyFontPreview(
                                    activeFontId = customFontId,
                                    activeFontName = activeFontEntry?.displayName ?: "Системный",
                                    previewTypeface = activeFontTypeface,
                                )
                            },
                            controlsContent = {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = surfaceTokens.cardContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            text = "Активный шрифт",
                                            style = MaterialTheme.typography.titleMediumEmphasized,
                                            color = scheme.onSurface,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            StudioChoiceChip(
                                                label = "Системный",
                                                selected = customFontId.isBlank(),
                                                onClick = {
                                                    ExteraFontManager.resetToSystem(parentLayout)
                                                    uiTick++
                                                },
                                            )
                                            downloadedFonts.forEach { entry ->
                                                StudioChoiceChip(
                                                    label = entry.displayName,
                                                    selected = customFontId == entry.id,
                                                    onClick = {
                                                        val applied = ExteraFontManager.applyFont(entry.id, parentLayout)
                                                        if (!applied) {
                                                            showErrorBulletin("Не удалось применить шрифт")
                                                            fontsTick++
                                                        }
                                                        uiTick++
                                                    },
                                                )
                                            }
                                        }
                                        FilledTonalButton(
                                            onClick = { openFragment(ExteraFontsActivity()) },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(text = "Открыть каталог (20 шрифтов)", maxLines = 1)
                                        }
                                    }
                                }
                            },
                        )

                        StudioSlide.MONET -> StudioCustomSlide(
                            title = "Палитра Monet и темы",
                            description = "Динамические акценты Material You подстраивают кнопки, пузыри сообщений, карточки и иконки под цвета ваших обоев или выбранный пресет.",
                            previewContent = {
                                MonetPalettePreview(
                                    isMonetTheme = isMonetTheme,
                                    isNight = isNight,
                                    customConfigured = customMonetPalette != null,
                                )
                            },
                            controlsContent = {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = surfaceTokens.cardContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text(
                                            text = when {
                                                !monetSupported -> "Monet недоступен на этой версии Android"
                                                isMonetTheme && customMonetPalette != null -> "Активна пользовательская палитра Monet"
                                                isMonetTheme -> "Активна системная палитра Monet"
                                                else -> "Сейчас выбрана стандартная тема"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = scheme.onSurface,
                                        )
                                        Text(
                                            text = if (isMonetTheme) {
                                                "Можно тонко настроить акценты Primary, Secondary, Tertiary и глубину AMOLED-поверхностей."
                                            } else {
                                                "Выберите тему Monet в списке тем, чтобы открыть редактор динамической палитры."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                        if (monetSupported && isMonetTheme && activeTheme != null) {
                                            Button(
                                                onClick = {
                                                    if (parentActivity != null && !isFinishing && !isFinished) {
                                                        showSheet(MonetPaletteSheet(this@ExteraVisualStudioActivity, activeTheme, isNight))
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(text = "Настроить палитру Monet", maxLines = 1)
                                            }
                                            FilledTonalButton(
                                                onClick = { openFragment(ThemeActivity(ThemeActivity.THEME_TYPE_OTHER)) },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(text = "Все темы", maxLines = 1)
                                            }
                                        } else {
                                            Button(
                                                onClick = { openFragment(ThemeActivity(ThemeActivity.THEME_TYPE_OTHER)) },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    text = "Открыть темы${if (monetSupported) " и Monet" else ""}",
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                        )

                        StudioSlide.MEDIA_PINCH -> StudioSwitchSlide(
                            title = "Щипок сетки стикеров",
                            description = "Сводите или разводите два пальца в панели эмодзи и стикеров, чтобы мгновенно менять число колонок. Попробуйте переключатель плотности в превью.",
                            switchTitle = "Щипок сетки эмодзи и стикеров",
                            switchSubtitle = if (mediaGridPinchEnabled) "Включено · масштаб двумя пальцами" else "Выключено · фиксированная сетка",
                            icon = ExteraIcons.PhotoLibrary,
                            checked = mediaGridPinchEnabled,
                            onCheckedChange = { enabled ->
                                ExteraLightStyleConfig.mediaGridPinchEnabled = enabled
                                uiTick++
                            },
                            previewContent = {
                                MediaGridPinchPreview(enabled = mediaGridPinchEnabled)
                            },
                        )

                        StudioSlide.CONVERTER -> StudioSwitchSlide(
                            title = "Умный конвертер в чатах",
                            description = "Автоматически подсвечивает цены в валютах, единицы измерения и часовые пояса в сообщениях. Нажмите на выделенный токен в превью, чтобы увидеть подсказку.",
                            switchTitle = "Подсветка и конвертер в чатах",
                            switchSubtitle = if (inlineHighlightsEnabled) "Включено · валюты, меры и время" else "Выключено · обычный текст",
                            icon = ExteraIcons.Sync,
                            checked = inlineHighlightsEnabled,
                            onCheckedChange = { enabled ->
                                ExteraLightStyleConfig.inlineHighlightsEnabled = enabled
                                uiTick++
                            },
                            previewContent = {
                                InlineHighlightsPreview(enabled = inlineHighlightsEnabled)
                            },
                        )

                        StudioSlide.CALCULATOR -> StudioSwitchSlide(
                            title = "Калькулятор по =",
                            description = "Начните ввод в чате со знака «=», чтобы мгновенно посчитать выражение или перевести единицы измерения без переключения в другое приложение.",
                            switchTitle = "Калькулятор в поле ввода",
                            switchSubtitle = if (inlineCalculatorEnabled) "Включено · расчёт прямо при вводе" else "Выключено · только обычный ввод",
                            icon = ExteraIcons.Speed,
                            checked = inlineCalculatorEnabled,
                            onCheckedChange = { enabled ->
                                ExteraLightStyleConfig.inlineCalculatorEnabled = enabled
                                uiTick++
                            },
                            previewContent = {
                                InlineCalculatorPreview(enabled = inlineCalculatorEnabled)
                            },
                        )
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun StudioCustomSlide(
        title: String,
        description: String,
        previewContent: @Composable () -> Unit,
        controlsContent: @Composable () -> Unit,
    ) {
        val scheme = MaterialTheme.colorScheme
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = scheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                ) {
                    previewContent()
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = scheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }

            controlsContent()

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun StudioToggleCard(
        title: String,
        subtitle: String,
        icon: ImageVector,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
    ) {
        val scheme = MaterialTheme.colorScheme
        val surfaceTokens = MaterialTheme.exteraSurface
        val interactionSource = remember { MutableInteractionSource() }
        val iconBg by animateColorAsState(
            targetValue = if (checked) scheme.primaryContainer else scheme.surfaceContainerHighest,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
            label = "studioSlideIconBg",
        )
        val iconFg by animateColorAsState(
            targetValue = if (checked) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
            label = "studioSlideIconFg",
        )

        Surface(
            onClick = { onCheckedChange(!checked) },
            interactionSource = interactionSource,
            shape = RoundedCornerShape(24.dp),
            color = surfaceTokens.cardContainer,
            modifier = Modifier
                .fillMaxWidth()
                .exteraPressScale(interactionSource, pressedScale = 0.98f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedPolygonShape(MaterialShapes.Square))
                        .background(iconBg),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconFg,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Switch(
                    checked = checked,
                    onCheckedChange = null,
                    thumbContent = if (checked) {
                        {
                            Icon(
                                imageVector = ExteraIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }

    @Composable
    private fun StudioSwitchSlide(
        title: String,
        description: String,
        switchTitle: String,
        switchSubtitle: String,
        icon: ImageVector,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        actionButton: (@Composable () -> Unit)? = null,
        previewContent: @Composable () -> Unit,
    ) {
        StudioCustomSlide(
            title = title,
            description = description,
            previewContent = previewContent,
            controlsContent = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StudioToggleCard(
                        title = switchTitle,
                        subtitle = switchSubtitle,
                        icon = icon,
                        checked = checked,
                        onCheckedChange = onCheckedChange,
                    )
                    actionButton?.invoke()
                }
            },
        )
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun StudioMorphSlide(
        title: String,
        description: String,
        activeCount: Int,
        morphFab: Boolean,
        morphCheckboxes: Boolean,
        expressiveTabs: Boolean,
        morphLoaders: Boolean,
        onToggleFab: () -> Unit,
        onToggleCheckboxes: () -> Unit,
        onToggleTabs: () -> Unit,
        onToggleLoaders: () -> Unit,
    ) {
        val scheme = MaterialTheme.colorScheme
        val surfaceTokens = MaterialTheme.exteraSurface

        StudioCustomSlide(
            title = title,
            description = description,
            previewContent = {
                MorphingElementsPreview(
                    morphFab = morphFab,
                    morphCheckboxes = morphCheckboxes,
                    expressiveTabs = expressiveTabs,
                    morphLoaders = morphLoaders,
                )
            },
            controlsContent = {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = surfaceTokens.cardContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Активные эффекты",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = scheme.onSurface,
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (activeCount > 0) scheme.primaryContainer else scheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = "$activeCount / 4",
                                    style = ExteraMetricTextStyles.metricLabel,
                                    color = if (activeCount > 0) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MorphToggleChip(
                                label = "FAB",
                                icon = ExteraIcons.AutoAwesome,
                                selected = morphFab,
                                onClick = onToggleFab,
                            )
                            MorphToggleChip(
                                label = "Чекбоксы",
                                icon = ExteraIcons.CheckBox,
                                selected = morphCheckboxes,
                                onClick = onToggleCheckboxes,
                            )
                            MorphToggleChip(
                                label = "Вкладки",
                                icon = ExteraIcons.Tab,
                                selected = expressiveTabs,
                                onClick = onToggleTabs,
                            )
                            MorphToggleChip(
                                label = "Лоадеры",
                                icon = ExteraIcons.Refresh,
                                selected = morphLoaders,
                                onClick = onToggleLoaders,
                            )
                        }
                    }
                }
            },
        )
    }

    @Composable
    private fun StudioChoiceChip(
        label: String,
        selected: Boolean,
        onClick: () -> Unit,
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        FilterChip(
            selected = selected,
            onClick = onClick,
            interactionSource = interactionSource,
            shape = CircleShape,
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = if (selected) {
                {
                    Icon(
                        imageVector = ExteraIcons.Check,
                        contentDescription = null,
                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                    )
                }
            } else {
                null
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            modifier = Modifier.exteraPressScale(interactionSource, pressedScale = 0.96f),
        )
    }

    @Composable
    private fun MorphToggleChip(
        label: String,
        icon: ImageVector,
        selected: Boolean,
        onClick: () -> Unit,
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        FilterChip(
            selected = selected,
            onClick = onClick,
            interactionSource = interactionSource,
            shape = CircleShape,
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (selected) ExteraIcons.Check else icon,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            modifier = Modifier.exteraPressScale(interactionSource, pressedScale = 0.96f),
        )
    }
}
