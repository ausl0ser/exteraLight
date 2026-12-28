/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.preview

import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.exteragram.messenger.GlassOutlineStyle
import com.exteragram.messenger.HeaderBlurStyle
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import com.exteragram.messenger.exteralight.chipfolders.ChipFoldersConfig
import com.exteragram.messenger.exteralight.chipfolders.ChipFoldersState
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraMaterialShapes
import com.exteragram.messenger.exteralight.compose.ExteraMetricTextStyles
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.MorphPolygonShape
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraPressScale
import kotlinx.coroutines.launch

/**
 * 1. Превью форм аватарок: мини-список из 3 чатов с изолированным морфингом каждой фигуры.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AvatarShapesPreview(
    selectedMode: Int,
    onCycleShape: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val shapeLabel = remember(selectedMode) { ExteraLightStyleConfig.avatarShapeLabel(selectedMode) }

    Surface(
        onClick = onCycleShape,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .exteraPressScale(interactionSource, pressedScale = 0.98f),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Нажмите, чтобы сменить форму",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                ExteraStatusPill(
                    text = shapeLabel,
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MorphingAvatarBadge(
                    mode = selectedMode,
                    letter = "Ж",
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                    size = 42.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Жемине",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Алло вайбкодинг? Да-да, сброс лимитов",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "12:48",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MorphingAvatarBadge(
                    mode = selectedMode,
                    letter = "И",
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                    size = 34.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = "Избранное",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "принять душ",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "11:15",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MorphingAvatarBadge(
                    mode = selectedMode,
                    letter = "Н",
                    containerColor = scheme.tertiaryContainer,
                    contentColor = scheme.onTertiaryContainer,
                    size = 34.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = "Новости exteraLight",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "exteraLight Scorch",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "09:40",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MorphingAvatarBadge(
    mode: Int,
    letter: String,
    containerColor: Color,
    contentColor: Color,
    size: Dp,
) {
    var prevMode by remember { mutableIntStateOf(mode) }
    var targetMode by remember { mutableIntStateOf(mode) }
    val morphProgress = remember { Animatable(1f) }
    val morphSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    LaunchedEffect(mode) {
        if (targetMode != mode) {
            if (!morphProgress.isRunning) {
                prevMode = targetMode
                targetMode = mode
                morphProgress.snapTo(0f)
            } else {
                targetMode = mode
            }
            morphProgress.animateTo(1f, animationSpec = morphSpec)
        }
    }

    val morph = remember(prevMode, targetMode) {
        Morph(
            ExteraMaterialShapes.fromAvatarMode(prevMode),
            ExteraMaterialShapes.fromAvatarMode(targetMode),
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                shape = MorphPolygonShape(morph, morphProgress.value)
                clip = true
            }
            .background(containerColor),
    ) {
        Text(
            text = letter,
            style = if (size >= 40.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = contentColor,
        )
    }
}

/**
 * 2. Превью чипсов папок (чистый Compose, без AndroidView).
 */
private data class PreviewFolderSpec(
    val title: String,
    val badge: String? = null,
)

@Composable
fun ChipFoldersPreview(
    state: ChipFoldersState,
    modifier: Modifier = Modifier,
) {
    val enabled = state.enabled
    val style = state.style
    val shape = state.shape
    val anim = state.anim
    val scheme = MaterialTheme.colorScheme
    val folders = remember {
        listOf(
            PreviewFolderSpec("Все", "12"),
            PreviewFolderSpec("Личные", "3"),
            PreviewFolderSpec("Каналы"),
            PreviewFolderSpec("Работа"),
        )
    }
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = scheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (!enabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    folders.forEachIndexed { index, folder ->
                        val isSelected = index == selectedTab
                        val textColor by animateColorAsState(
                            targetValue = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                            animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
                            label = "classicFolderText_$index",
                        )
                        val indicatorWidth by animateDpAsState(
                            targetValue = if (isSelected) 28.dp else 0.dp,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
                            label = "classicFolderInd_$index",
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedTab = index }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = folder.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = textColor,
                                    maxLines = 1,
                                )
                                if (folder.badge != null) {
                                    Text(
                                        text = folder.badge,
                                        style = ExteraMetricTextStyles.metricLabel,
                                        color = if (isSelected) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.75f),
                                        maxLines = 1,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .height(3.dp)
                                    .width(indicatorWidth)
                                    .clip(CircleShape)
                                    .background(scheme.primary),
                            )
                        }
                    }
                }
            } else {
                val radiusSpec = spring<Dp>(dampingRatio = 0.65f, stiffness = 460f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    folders.forEachIndexed { index, folder ->
                        val isSelected = index == selectedTab
                        val isAdjacentLeft = index == selectedTab - 1
                        val isAdjacentRight = index == selectedTab + 1
                        val isFirst = index == 0
                        val isLast = index == folders.lastIndex

                        val (tl, tr, br, bl) = resolveChipCornerTargets(
                            state = state,
                            isSelected = isSelected,
                            isAdjacentLeft = isAdjacentLeft,
                            isAdjacentRight = isAdjacentRight,
                            isFirst = isFirst,
                            isLast = isLast,
                        )
                        val animTl by animateDpAsState(tl, radiusSpec, label = "chipTl_$index")
                        val animTr by animateDpAsState(tr, radiusSpec, label = "chipTr_$index")
                        val animBr by animateDpAsState(br, radiusSpec, label = "chipBr_$index")
                        val animBl by animateDpAsState(bl, radiusSpec, label = "chipBl_$index")
                        val chipShape = RoundedCornerShape(
                            topStart = animTl,
                            topEnd = animTr,
                            bottomEnd = animBr,
                            bottomStart = animBl,
                        )

                        PreviewFolderChipItem(
                            folder = folder,
                            isSelected = isSelected,
                            style = style,
                            anim = anim,
                            chipShape = chipShape,
                            onClick = { selectedTab = index },
                        )
                    }
                }
            }
        }

        val statusLabel = if (enabled) {
            "Нажмите на папку · ${ChipFoldersConfig.styleLabel(style)} · ${ChipFoldersConfig.shapeLabel(shape)}"
        } else {
            "Классические вкладки Telegram"
        }
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

private data class CornerQuad(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomEnd: Dp,
    val bottomStart: Dp,
)

private fun resolveChipCornerTargets(
    state: ChipFoldersState,
    isSelected: Boolean,
    isAdjacentLeft: Boolean,
    isAdjacentRight: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
): CornerQuad = when (state.shape) {
    ChipFoldersConfig.SHAPE_CAPSULE -> CornerQuad(20.dp, 20.dp, 20.dp, 20.dp)
    ChipFoldersConfig.SHAPE_ROUNDED -> CornerQuad(14.dp, 14.dp, 14.dp, 14.dp)
    ChipFoldersConfig.SHAPE_SOFT -> CornerQuad(10.dp, 10.dp, 10.dp, 10.dp)
    ChipFoldersConfig.SHAPE_SQUARE -> CornerQuad(6.dp, 6.dp, 6.dp, 6.dp)
    ChipFoldersConfig.SHAPE_DYNAMIC -> {
        val r = if (isSelected) 11.dp else 20.dp
        CornerQuad(r, r, r, r)
    }
    ChipFoldersConfig.SHAPE_EXPRESSIVE -> {
        if (isSelected) {
            val r = state.radiusActive.coerceIn(0, 20).dp
            CornerQuad(r, r, r, r)
        } else {
            val rOut = state.radiusOuter.coerceIn(0, 20).dp
            val rIn = state.radiusInner.coerceIn(0, 20).dp
            val leftR = if (isFirst) rOut else rIn
            val rightR = if (isLast) rOut else rIn
            CornerQuad(leftR, rightR, rightR, leftR)
        }
    }
    ChipFoldersConfig.SHAPE_ALTERNATIVE -> {
        if (isSelected) {
            val r = state.radiusAltActive.coerceIn(0, 20).dp
            CornerQuad(r, r, r, r)
        } else {
            val rOut = state.radiusAltOuter.coerceIn(0, 20).dp
            val leftJoin = !isFirst && !isAdjacentRight
            val rightJoin = !isLast && !isAdjacentLeft
            val leftR = if (leftJoin) 0.dp else rOut
            val rightR = if (rightJoin) 0.dp else rOut
            CornerQuad(leftR, rightR, rightR, leftR)
        }
    }
    ChipFoldersConfig.SHAPE_CUSTOM -> {
        val r = (if (isSelected) state.radiusCustomActive else state.radiusInactive).coerceIn(0, 20).dp
        CornerQuad(r, r, r, r)
    }
    else -> CornerQuad(12.dp, 12.dp, 12.dp, 12.dp)
}

@Composable
private fun PreviewFolderChipItem(
    folder: PreviewFolderSpec,
    isSelected: Boolean,
    style: Int,
    anim: Int,
    chipShape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val pulseScale = remember { Animatable(1f) }
    val pulseScaleX = remember { Animatable(1f) }

    val bgTarget = when (style) {
        ChipFoldersConfig.STYLE_OUTLINED -> {
            if (isSelected) scheme.primaryContainer.copy(alpha = 0.25f) else Color.Transparent
        }
        ChipFoldersConfig.STYLE_GHOST -> {
            if (isSelected) scheme.primaryContainer.copy(alpha = 0.7f) else Color.Transparent
        }
        else -> {
            if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHighest
        }
    }
    val fgTarget = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    val bgColor by animateColorAsState(bgTarget, spring(dampingRatio = 0.8f, stiffness = 500f), label = "chipBg")
    val fgColor by animateColorAsState(fgTarget, spring(dampingRatio = 0.8f, stiffness = 500f), label = "chipFg")

    val border = if (style == ChipFoldersConfig.STYLE_OUTLINED) {
        BorderStroke(
            width = 1.2.dp,
            color = if (isSelected) scheme.primary else scheme.outlineVariant,
        )
    } else {
        null
    }

    Surface(
        onClick = {
            onClick()
            when (anim) {
                ChipFoldersConfig.ANIM_JELLY -> {
                    scope.launch {
                        pulseScaleX.snapTo(1.12f)
                        pulseScale.snapTo(0.88f)
                        launch { pulseScaleX.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f)) }
                        pulseScale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
                    }
                }
                ChipFoldersConfig.ANIM_SQUEEZE -> {
                    scope.launch {
                        pulseScaleX.snapTo(0.88f)
                        pulseScale.snapTo(1.06f)
                        launch { pulseScaleX.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 520f)) }
                        pulseScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 520f))
                    }
                }
                ChipFoldersConfig.ANIM_PRESS -> {
                    scope.launch {
                        pulseScale.snapTo(0.9f)
                        pulseScale.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 560f))
                    }
                }
                ChipFoldersConfig.ANIM_SPRING -> {
                    scope.launch {
                        pulseScale.snapTo(1.08f)
                        pulseScale.animateTo(1f, spring(dampingRatio = 0.48f, stiffness = 400f))
                    }
                }
            }
        },
        shape = chipShape,
        color = bgColor,
        border = border,
        modifier = Modifier.graphicsLayer {
            val s = pulseScale.value
            val sx = pulseScaleX.value
            scaleX = s * sx
            scaleY = s
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = folder.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = fgColor,
                maxLines = 1,
            )
            if (folder.badge != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) scheme.primary else scheme.outline.copy(alpha = 0.2f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = folder.badge,
                        style = ExteraMetricTextStyles.metricLabel,
                        color = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 3. Превью модульных секций (боковое меню / список чатов / настройки Telegram).
 */
@Composable
fun ModularSectionsPreview(
    applyDrawer: Boolean,
    applyDialogs: Boolean,
    telegramSegments: Boolean,
    separatePinned: Boolean,
    outerRadiusDp: Dp,
    modifier: Modifier = Modifier,
) {
    var previewTab by remember { mutableIntStateOf(0) }
    val clampedOuter = outerRadiusDp.coerceIn(0.dp, 24.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val tabs = remember { listOf("Меню", "Чаты", "Настройки") }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = previewTab == idx,
                    onClick = { previewTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                ) {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        AnimatedContent(
            targetState = previewTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "studioModularTab",
        ) { tab ->
            when (tab) {
                0 -> StudioDrawerMockup(enabled = applyDrawer, outerRadius = clampedOuter)
                1 -> StudioDialogsMockup(
                    enabled = applyDialogs,
                    separatePinned = separatePinned,
                    outerRadius = clampedOuter,
                )
                else -> StudioSettingsMockup(segmented = telegramSegments, outerRadius = clampedOuter)
            }
        }
    }
}

@Composable
private fun StudioDrawerMockup(enabled: Boolean, outerRadius: Dp) {
    val scheme = MaterialTheme.colorScheme
    val r by animateDpAsState(if (enabled) outerRadius else 0.dp, spring(dampingRatio = 0.72f, stiffness = 460f), label = "drawerOuter")
    val sidePad by animateDpAsState(if (enabled) 10.dp else 0.dp, spring(dampingRatio = 0.75f, stiffness = 480f), label = "drawerPad")
    val innerR = if (enabled) 4.dp else 0.dp
    val bgColor = if (enabled) scheme.surfaceContainerLowest else scheme.surface
    val cardColor = if (enabled) scheme.surfaceContainerLow else scheme.surface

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
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                ) {
                    Text(
                        text = "a",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimaryContainer,
                    )
                }
                Text(
                    text = "ausl0ser",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(if (enabled) 2.dp else 6.dp)) {
                Box(
                    modifier = Modifier
                        .height(22.dp)
                        .width(28.dp)
                        .clip(if (enabled) RoundedCornerShape(11.dp, 4.dp, 4.dp, 11.dp) else CircleShape)
                        .background(scheme.onSurface.copy(alpha = 0.08f)),
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(if (enabled) RoundedCornerShape(4.dp, 11.dp, 11.dp, 4.dp) else CircleShape)
                        .background(scheme.onSurface.copy(alpha = 0.08f)),
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        StudioMiniRow("Новая группа", cardColor, sidePad, RoundedCornerShape(r, r, innerR, innerR))
        StudioMiniRow("Контакты", cardColor, sidePad, RoundedCornerShape(innerR, innerR, r, r))
        if (enabled) {
            Spacer(modifier = Modifier.height(5.dp))
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .height(1.dp)
                    .background(scheme.outlineVariant.copy(alpha = 0.45f)),
            )
        }
        StudioMiniRow("Настройки", cardColor, sidePad, RoundedCornerShape(r))
    }
}

@Composable
private fun StudioDialogsMockup(
    enabled: Boolean,
    separatePinned: Boolean,
    outerRadius: Dp,
) {
    val scheme = MaterialTheme.colorScheme
    val r by animateDpAsState(if (enabled) outerRadius else 0.dp, spring(dampingRatio = 0.72f, stiffness = 460f), label = "dialogsOuter")
    val sidePad by animateDpAsState(if (enabled) 8.dp else 0.dp, spring(dampingRatio = 0.75f, stiffness = 480f), label = "dialogsPad")
    val innerR = if (enabled) 4.dp else 0.dp
    val bgColor = if (enabled) scheme.surfaceContainerLowest else scheme.surface
    val cardColor = if (enabled) scheme.surfaceContainerLow else scheme.surface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (enabled) 2.dp else 0.dp),
    ) {
        StudioMiniChatRow("Архив", "24 чата", true, cardColor, sidePad, RoundedCornerShape(r))
        if (enabled) Spacer(modifier = Modifier.height(4.dp))
        StudioMiniChatRow(
            "Избранное",
            "Закреплён",
            false,
            cardColor,
            sidePad,
            if (enabled && separatePinned) {
                RoundedCornerShape(r)
            } else {
                RoundedCornerShape(r, r, innerR, innerR)
            },
        )
        if (enabled && separatePinned) Spacer(modifier = Modifier.height(4.dp))
        StudioMiniChatRow(
            "Жемине",
            "Макет обновлён",
            false,
            cardColor,
            sidePad,
            if (enabled && separatePinned) {
                RoundedCornerShape(r, r, innerR, innerR)
            } else {
                RoundedCornerShape(innerR)
            },
        )
        StudioMiniChatRow(
            "Разработка",
            "Сборка зелёная",
            false,
            cardColor,
            sidePad,
            RoundedCornerShape(innerR, innerR, r, r),
        )
    }
}

@Composable
private fun StudioSettingsMockup(segmented: Boolean, outerRadius: Dp) {
    val scheme = MaterialTheme.colorScheme
    val r by animateDpAsState(if (segmented) outerRadius else 0.dp, spring(dampingRatio = 0.72f, stiffness = 460f), label = "settingsOuter")
    val sidePad by animateDpAsState(if (segmented) 8.dp else 0.dp, spring(dampingRatio = 0.75f, stiffness = 480f), label = "settingsPad")
    val innerR = if (segmented) 4.dp else 0.dp
    val bgColor = if (segmented) scheme.surfaceContainerLowest else scheme.surface
    val cardColor = if (segmented) scheme.surfaceContainerLow else scheme.surface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (segmented) 2.dp else 0.dp),
    ) {
        StudioMiniRow("Уведомления и звуки", cardColor, sidePad, RoundedCornerShape(r, r, innerR, innerR))
        if (!segmented) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(scheme.outlineVariant.copy(alpha = 0.45f)))
        }
        StudioMiniRow("Конфиденциальность", cardColor, sidePad, RoundedCornerShape(innerR, innerR, r, r))
        if (segmented) {
            Spacer(modifier = Modifier.height(6.dp))
        } else {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(scheme.outlineVariant.copy(alpha = 0.45f)))
        }
        StudioMiniRow("Данные и память", cardColor, sidePad, RoundedCornerShape(r))
    }
}

@Composable
private fun StudioMiniRow(
    title: String,
    cardColor: Color,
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
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(scheme.primary.copy(alpha = 0.35f)),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StudioMiniChatRow(
    title: String,
    subtitle: String,
    isArchive: Boolean,
    cardColor: Color,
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
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (isArchive) scheme.secondaryContainer else scheme.primaryContainer),
        ) {
            Text(
                text = title.take(1),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isArchive) scheme.onSecondaryContainer else scheme.onPrimaryContainer,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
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

/**
 * 4. Превью стекла и размытия шапки чата.
 */
@Composable
fun GlassAndBlurPreview(
    outlineStyle: GlassOutlineStyle,
    glassMenuEnabled: Boolean,
    headerBlurStyle: HeaderBlurStyle,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val menuItems = remember { listOf("Ответить", "Скопировать", "Переслать") }
    var activeItem by remember { mutableIntStateOf(0) }

    val bgBrush = remember(scheme.primaryContainer, scheme.tertiaryContainer, scheme.secondaryContainer) {
        Brush.linearGradient(
            colors = listOf(
                scheme.primaryContainer.copy(alpha = 0.85f),
                scheme.tertiaryContainer.copy(alpha = 0.72f),
                scheme.secondaryContainer.copy(alpha = 0.9f),
            ),
        )
    }

    val headerBrush = remember(headerBlurStyle, scheme.surface) {
        when (headerBlurStyle) {
            HeaderBlurStyle.DEFAULT -> Brush.verticalGradient(
                listOf(scheme.surface.copy(alpha = 0.88f), scheme.surface.copy(alpha = 0.88f)),
            )
            HeaderBlurStyle.PROGRESSIVE -> Brush.verticalGradient(
                listOf(
                    scheme.surface.copy(alpha = 0.94f),
                    scheme.surface.copy(alpha = 0.68f),
                    scheme.surface.copy(alpha = 0.15f),
                ),
            )
            HeaderBlurStyle.FADE -> Brush.verticalGradient(
                listOf(
                    scheme.surface.copy(alpha = 0.96f),
                    Color.Transparent,
                ),
            )
        }
    }

    val menuBorder = if (!glassMenuEnabled) {
        BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f))
    } else {
        when (outlineStyle) {
            GlassOutlineStyle.GLARE -> BorderStroke(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.65f),
                        Color.Transparent,
                        scheme.primary.copy(alpha = 0.45f),
                        Color.White.copy(alpha = 0.35f),
                    ),
                ),
            )
            GlassOutlineStyle.SOLID -> BorderStroke(
                width = 1.dp,
                color = scheme.outlineVariant.copy(alpha = 0.85f),
            )
            GlassOutlineStyle.HIDDEN -> null
        }
    }

    val outlineName = when (outlineStyle) {
        GlassOutlineStyle.GLARE -> "Блик"
        GlassOutlineStyle.SOLID -> "Сплошной"
        GlassOutlineStyle.HIDDEN -> "Без рамки"
    }
    val blurName = when (headerBlurStyle) {
        HeaderBlurStyle.DEFAULT -> "Обычный"
        HeaderBlurStyle.PROGRESSIVE -> "Прогрессивный"
        HeaderBlurStyle.FADE -> "Затухание"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(bgBrush),
        ) {
            // Декоративные круги для контрастности стеклянного эффекта
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 18.dp, bottom = 14.dp)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(scheme.primary.copy(alpha = 0.28f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 26.dp, top = 8.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(scheme.tertiary.copy(alpha = 0.3f)),
            )

            // Мини-шапка чата
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(headerBrush),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(scheme.primaryContainer),
                    ) {
                        Text(
                            text = "a",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onPrimaryContainer,
                        )
                    }
                    Column {
                        Text(
                            text = "ausl0ser",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "в сети",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.primary,
                        )
                    }
                }
                if (headerBlurStyle == HeaderBlurStyle.DEFAULT) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(scheme.outlineVariant.copy(alpha = 0.7f)),
                    )
                }
            }

            // Исходящее сообщение
            Surface(
                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                color = scheme.primaryContainer,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 56.dp, end = 12.dp),
            ) {
                Text(
                    text = "пацаны вы че тут",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            // Контекстное меню
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (glassMenuEnabled) {
                    scheme.surfaceContainerHigh.copy(alpha = 0.72f)
                } else {
                    scheme.surfaceContainerHigh
                },
                border = menuBorder,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 12.dp)
                    .width(168.dp),
            ) {
                Column(modifier = Modifier.padding(4.dp)) {
                    menuItems.forEachIndexed { idx, label ->
                        val isSelected = idx == activeItem
                        val rowBg by animateColorAsState(
                            targetValue = if (isSelected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                            animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
                            label = "glassMenuRow_$idx",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(rowBg)
                                .clickable { activeItem = idx }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) scheme.primary else scheme.onSurface,
                                maxLines = 1,
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = ExteraIcons.Check,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            ExteraStatusPill(
                text = if (glassMenuEnabled) {
                    "Стекло · $outlineName · $blurName"
                } else {
                    "Плотный · $blurName"
                },
                containerColor = scheme.surfaceContainerHighest,
                contentColor = scheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 5. Превью волны аудиоплеера (в покое / off-screen волна статична).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WavyAudioPreview(
    wavyEnabled: Boolean,
    isActive: Boolean = true,
    defaultPlaying: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var isPlaying by remember { mutableStateOf(defaultPlaying) }
    var progress by remember { mutableFloatStateOf(0.62f) }
    val animateWave = wavyEnabled && isPlaying && isActive
    val playInteraction = remember { MutableInteractionSource() }
    val strokePx = with(LocalDensity.current) { 3.dp.toPx() }
    val waveStroke = remember(strokePx) { Stroke(width = strokePx, cap = StrokeCap.Round) }
    val timeLabel = remember(progress) {
        when {
            progress < 0.45f -> "01:17 / 03:40"
            progress < 0.72f -> "02:16 / 03:40"
            else -> "03:05 / 03:40"
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    onClick = { isPlaying = !isPlaying },
                    interactionSource = playInteraction,
                    shape = CircleShape,
                    color = if (isPlaying) scheme.primary else scheme.secondaryContainer,
                    modifier = Modifier
                        .size(40.dp)
                        .exteraPressScale(playInteraction, pressedScale = 0.92f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) ExteraIcons.Pause else ExteraIcons.PlayArrow,
                            contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                            tint = if (isPlaying) scheme.onPrimary else scheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Hit the floor",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Linkin Park · $timeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                ExteraStatusPill(
                    text = if (animateWave) "Волна" else if (!wavyEnabled) "Линия" else "Пауза",
                    containerColor = if (animateWave) scheme.primaryContainer else scheme.surfaceContainerHighest,
                    contentColor = if (animateWave) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .semantics { contentDescription = "Перемотать демо-трек" }
                    .clickable(role = Role.Button) {
                        progress = when {
                            progress < 0.45f -> 0.62f
                            progress < 0.72f -> 0.84f
                            else -> 0.35f
                        }
                    }
                    .padding(vertical = 8.dp),
            ) {
                LinearWavyProgressIndicator(
                    progress = { progress },
                    color = scheme.primary,
                    trackColor = scheme.surfaceContainerHighest,
                    stroke = waveStroke,
                    trackStroke = waveStroke,
                    wavelength = 22.dp,
                    amplitude = { if (animateWave) 0.85f else 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Text(
                text = "Нажмите Вкл/Выкл или на дорожку прогресса",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

/**
 * 6. Превью шрифтов и типографики.
 */
@Composable
fun TypographyFontPreview(
    activeFontId: String,
    activeFontName: String,
    previewTypeface: Typeface?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val fontFamily = remember(previewTypeface) {
        previewTypeface?.let { FontFamily(it) } ?: FontFamily.Default
    }
    var sampleTab by remember { mutableIntStateOf(0) }
    val samples = remember { listOf("Чат", "Цифры", "Заголовки") }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    samples.forEachIndexed { idx, label ->
                        val selected = idx == sampleTab
                        val bg by animateColorAsState(
                            targetValue = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                            animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
                            label = "fontSampleBg_$idx",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                            animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
                            label = "fontSampleFg_$idx",
                        )
                        Surface(
                            onClick = { sampleTab = idx },
                            shape = CircleShape,
                            color = bg,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = fg,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                ExteraStatusPill(
                    text = activeFontName.ifBlank { if (activeFontId.isBlank()) "Системный" else activeFontId },
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                )
            }

            AnimatedContent(
                targetState = sampleTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "fontSampleContent",
            ) { tab ->
                when (tab) {
                    0 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.align(Alignment.Start),
                        ) {
                            Text(
                                text = "Google Sans лучший шрифт",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily),
                                color = scheme.onSurface,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp),
                            color = scheme.primaryContainer,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(
                                text = "Согласен полностью",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily),
                                color = scheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            )
                        }
                    }
                    1 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "2 490 ₽ · 14.05.2026 · Ping 18 ms",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = fontFamily),
                            color = scheme.onSurface,
                        )
                        Text(
                            text = "Aa Bb Cc Аа Бб Вв 0123456789",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily),
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    else -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Заголовок экрана",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = fontFamily),
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Основной текст сообщений и описаний",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "ПОДПИСЬ · ВРЕМЯ · СТАТУС",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                            color = scheme.primary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 7. Превью палитры Monet / активной темы.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MonetPalettePreview(
    isMonetTheme: Boolean,
    isNight: Boolean,
    customConfigured: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PaletteSwatchItem("Primary", MaterialShapes.Cookie7Sided, scheme.primary, scheme.onPrimary)
            PaletteSwatchItem("Secondary", MaterialShapes.Clover4Leaf, scheme.secondary, scheme.onSecondary)
            PaletteSwatchItem("Tertiary", MaterialShapes.SoftBurst, scheme.tertiary, scheme.onTertiary)
            PaletteSwatchItem("Surface", MaterialShapes.Square, scheme.surfaceContainerHighest, scheme.onSurface)
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = scheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(end = 36.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp, 12.dp, 12.dp, 4.dp),
                        color = scheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "Цвет подстраивается под обои",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp, 12.dp, 4.dp, 12.dp),
                        color = scheme.primaryContainer,
                    ) {
                        Text(
                            text = "Единая палитра во всём клиенте",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(28.dp)
                        .clip(RoundedPolygonShape(MaterialShapes.Cookie7Sided))
                        .background(scheme.primary),
                ) {
                    Icon(
                        imageVector = ExteraIcons.Add,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val statusText = if (isMonetTheme) {
                "Monet · ${if (customConfigured) "Своя палитра" else "Системная"}"
            } else {
                "Стандартная тема"
            }
            ExteraStatusPill(
                text = statusText,
                containerColor = if (isMonetTheme) scheme.primaryContainer else scheme.surfaceContainerHighest,
                contentColor = if (isMonetTheme) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            )
            ExteraStatusPill(
                text = if (isNight) "Тёмная" else "Светлая",
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun PaletteSwatchItem(
    label: String,
    polygon: RoundedPolygon,
    containerColor: Color,
    contentColor: Color,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedPolygonShape(polygon))
                .background(containerColor),
        ) {
            Text(
                text = label.take(1),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
