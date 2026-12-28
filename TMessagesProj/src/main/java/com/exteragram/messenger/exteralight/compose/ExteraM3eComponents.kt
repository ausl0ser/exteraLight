/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import com.exteragram.messenger.exterabox.ExteraBoxController
import com.exteragram.messenger.exterabox.ExteraBoxState
import com.exteragram.messenger.exterabox.NodeMetaExtractor
import com.exteragram.messenger.exterabox.ServerNode
import com.exteragram.messenger.exterabox.TrafficFormatter
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import org.telegram.messenger.AndroidUtilities

@Composable
fun Modifier.exteraPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.975f,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || !ExteraLightStyleConfig.tactilePressEnabled) return this
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 850f),
        label = "pressScale",
    )
    return this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraSegmentedSection(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraSegmentedRow(
    title: String,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    iconContainerColor: Color? = null,
    containerColor: Color = MaterialTheme.exteraSurface.cardContainer,
    trailingText: String? = null,
    trailingAccent: Boolean = false,
    showChevron: Boolean = false,
    enabled: Boolean = true,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    val colors = ListItemDefaults.segmentedColors(containerColor = containerColor)
    val leading: (@Composable () -> Unit)? = icon?.let {
        {
            if (iconContainerColor != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedPolygonShape(MaterialShapes.Square))
                        .background(
                            if (enabled) iconContainerColor else iconContainerColor.copy(alpha = 0.45f),
                        ),
                ) {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = if (enabled) iconTint else iconTint.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
    val supporting: (@Composable () -> Unit)? = if (!subtitle.isNullOrBlank()) {
        {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else null

    val resolvedTrailing: (@Composable () -> Unit)? = when {
        trailingContent != null -> trailingContent
        !trailingText.isNullOrBlank() || showChevron -> {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!trailingText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (trailingAccent) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                        ) {
                            Text(
                                text = trailingText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (trailingAccent) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (showChevron) {
                        Icon(
                            imageVector = ExteraIcons.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        else -> null
    }

    val headline: @Composable () -> Unit = {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }

    if (onClick != null) {
        if (enabled) {
            val interactionSource = remember { MutableInteractionSource() }
            SegmentedListItem(
                onClick = onClick,
                enabled = true,
                shapes = shapes,
                colors = colors,
                interactionSource = interactionSource,
                leadingContent = leading,
                supportingContent = supporting,
                trailingContent = resolvedTrailing,
                modifier = modifier
                    .fillMaxWidth()
                    .exteraPressScale(interactionSource, pressedScale = 0.978f),
                content = headline,
            )
        } else {
            SegmentedListItem(
                onClick = onClick,
                enabled = false,
                shapes = shapes,
                colors = colors,
                leadingContent = leading,
                supportingContent = supporting,
                trailingContent = resolvedTrailing,
                modifier = modifier.fillMaxWidth(),
                content = headline,
            )
        }
    } else {
        SegmentedListItem(
            enabled = enabled,
            shapes = shapes,
            colors = colors,
            leadingContent = leading,
            supportingContent = supporting,
            trailingContent = resolvedTrailing,
            modifier = modifier.fillMaxWidth(),
            content = headline,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraSegmentedSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    val colors = ListItemDefaults.segmentedColors(
        containerColor = MaterialTheme.exteraSurface.cardContainer,
    )
    val leading: (@Composable () -> Unit)? = icon?.let {
        {
            Icon(
                imageVector = it,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
    val supporting: (@Composable () -> Unit)? = if (!subtitle.isNullOrBlank()) {
        {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    } else null

    val interactionSource = remember { MutableInteractionSource() }

    SegmentedListItem(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = shapes,
        colors = colors,
        enabled = enabled,
        interactionSource = interactionSource,
        leadingContent = leading,
        supportingContent = supporting,
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent = if (checked) {
                    {
                        Icon(
                            imageVector = ExteraIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else null,
            )
        },
        modifier = modifier
            .fillMaxWidth()
            .exteraPressScale(interactionSource, pressedScale = 0.978f, enabled = enabled),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraSegmentedRadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
) {
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    val colors = ListItemDefaults.segmentedColors(
        containerColor = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.exteraSurface.cardContainer
        },
    )
    val interactionSource = remember { MutableInteractionSource() }
    SegmentedListItem(
        selected = selected,
        onClick = onClick,
        shapes = shapes,
        colors = colors,
        interactionSource = interactionSource,
        leadingContent = icon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        },
        supportingContent = if (!subtitle.isNullOrBlank()) {
            {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else null,
        trailingContent = {
            RadioButton(selected = selected, onClick = null)
        },
        modifier = modifier
            .fillMaxWidth()
            .exteraPressScale(interactionSource, pressedScale = 0.978f),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

data class ExteraToggleChipSpec(
    val id: String,
    val icon: ImageVector,
    val label: String,
    val checked: Boolean,
    val subtitle: String? = null,
    val info: String? = null,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraExpandableToggleGrid(
    items: List<ExteraToggleChipSpec>,
    modifier: Modifier = Modifier,
) {
    var expandedId by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = when {
            maxWidth >= 720.dp -> 4
            maxWidth >= 520.dp -> 3
            else -> 2
        }
        val rows = remember(items, columns) { items.chunked(columns) }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { spec ->
                        val isExpanded = expandedId == spec.id && !spec.info.isNullOrBlank()
                        ExteraToggleChipCell(
                            spec = spec,
                            isInfoExpanded = isExpanded,
                            onToggleInfo = {
                                expandedId = if (isExpanded) null else spec.id
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                val activeInfoSpec = rowItems.firstOrNull { it.id == expandedId && !it.info.isNullOrBlank() }
                AnimatedVisibility(
                    visible = activeInfoSpec != null,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                        fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                    exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                        fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                ) {
                    activeInfoSpec?.let { spec ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = spec.icon,
                                        contentDescription = null,
                                        tint = if (spec.checked) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = spec.label,
                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (spec.checked) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                    ) {
                                        Text(
                                            text = if (spec.checked) "Вкл" else "Выкл",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (spec.checked) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = spec.info.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExteraToggleChipCell(
    spec: ExteraToggleChipSpec,
    isInfoExpanded: Boolean,
    onToggleInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chevronRot by animateFloatAsState(
        targetValue = if (isInfoExpanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "chipChevron",
    )

    val chipInteractionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ToggleButton(
            checked = spec.checked,
            onCheckedChange = { spec.onClick() },
            shapes = ToggleButtonShapes(
                shape = RoundedCornerShape(16.dp),
                pressedShape = RoundedCornerShape(22.dp),
                checkedShape = RoundedCornerShape(20.dp),
            ),
            colors = ToggleButtonDefaults.colors(
                containerColor = MaterialTheme.exteraSurface.cardContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            border = if (spec.checked) null else BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            ),
            interactionSource = chipInteractionSource,
            contentPadding = PaddingValues(start = 10.dp, top = 10.dp, end = 6.dp, bottom = 10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .exteraPressScale(chipInteractionSource, pressedScale = 0.96f),
        ) {
            Icon(
                imageVector = spec.icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = spec.label,
                    style = MaterialTheme.typography.labelMedium,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!spec.subtitle.isNullOrBlank()) {
                    Text(
                        text = spec.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!spec.info.isNullOrBlank()) {
                val infoInteractionSource = remember { MutableInteractionSource() }
                Spacer(modifier = Modifier.width(3.dp))
                FilledTonalIconButton(
                    onClick = onToggleInfo,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (spec.checked) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ),
                    interactionSource = infoInteractionSource,
                    modifier = Modifier
                        .size(24.dp)
                        .exteraPressScale(infoInteractionSource, pressedScale = 0.96f),
                ) {
                    Icon(
                        imageVector = ExteraIcons.ExpandMore,
                        contentDescription = "Подробнее",
                        modifier = Modifier
                            .size(15.dp)
                            .rotate(chevronRot),
                    )
                }
            }
        }
    }
}

@Composable
fun ExteraStatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = ExteraMetricTextStyles.badge,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraPingPill(
    latencyMs: Int,
    modifier: Modifier = Modifier,
) {
    val status = MaterialTheme.exteraStatus
    val scheme = MaterialTheme.colorScheme
    if (latencyMs == ServerNode.LATENCY_TESTING) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = scheme.secondaryContainer,
            modifier = modifier,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                LoadingIndicator(
                    color = scheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        return
    }
    val errorLabel = ServerNode.pingErrorLabel(latencyMs)
    val (label, bg, fg) = when {
        errorLabel != null -> Triple(errorLabel, status.badContainer, status.onBadContainer)
        latencyMs <= 0 -> Triple("—", scheme.surfaceContainerHigh, scheme.onSurfaceVariant)
        latencyMs < 150 -> Triple("${latencyMs} ms", status.goodContainer, status.onGoodContainer)
        latencyMs < 350 -> Triple("${latencyMs} ms", status.warnContainer, status.onWarnContainer)
        else -> Triple("${latencyMs} ms", status.badContainer, status.onBadContainer)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = ExteraMetricTextStyles.ping,
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraWavySectionDivider(
    active: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val color = MaterialTheme.colorScheme.primary.copy(alpha = if (active) 0.48f else 0.2f)
    val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    if (active) {
        LinearWavyProgressIndicator(
            progress = { 1f },
            color = color,
            trackColor = track,
            wavelength = 22.dp,
            amplitude = { 0.45f },
            modifier = modifier
                .fillMaxWidth()
                .height(8.dp),
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(track),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroProxyActionButton(
    activeOn: Boolean,
    runningNow: Boolean,
    isConnecting: Boolean,
    onToggleClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val morphTarget = when {
        isConnecting -> 0.5f
        runningNow -> 1f
        else -> 0f
    }
    val morphProgress by animateFloatAsState(
        targetValue = morphTarget,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "heroShapeMorph",
    )
    val idleToConnecting = remember { Morph(MaterialShapes.Square, MaterialShapes.SoftBurst) }
    val connectingToConnected = remember { Morph(MaterialShapes.SoftBurst, MaterialShapes.Cookie9Sided) }

    val spinDeg = if (activeOn) {
        val infinite = rememberInfiniteTransition(label = "heroSpin")
        val deg by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isConnecting) 3200 else 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "heroSpinDeg",
        )
        deg
    } else {
        0f
    }
    val activeShape = if (morphProgress <= 0.5f) {
        MorphPolygonShape(idleToConnecting, morphProgress * 2f, spinDeg)
    } else {
        MorphPolygonShape(connectingToConnected, (morphProgress - 0.5f) * 2f, spinDeg)
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(58.dp)
            .exteraPressScale(interactionSource, pressedScale = 0.96f)
            .clip(activeShape)
            .background(
                if (activeOn) scheme.primary else scheme.surfaceContainerHighest,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onToggleClick,
            ),
    ) {
        if (isConnecting) {
            ContainedLoadingIndicator(
                modifier = Modifier.size(34.dp),
                containerColor = Color.Transparent,
                indicatorColor = scheme.onPrimary,
            )
        } else {
            Icon(
                imageVector = if (activeOn) ExteraIcons.Pause else ExteraIcons.PlayArrow,
                contentDescription = if (activeOn) "Остановить прокси" else "Запустить прокси",
                tint = if (activeOn) scheme.onPrimary else scheme.onSurface,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun HeroTrafficRow(
    runningNow: Boolean,
    initialNodeTotal: Long,
    externalRxSpeedBps: Long,
    externalTxSpeedBps: Long,
) {
    val useInternal = externalRxSpeedBps < 0L || externalTxSpeedBps < 0L
    var rxSpeed by remember {
        mutableLongStateOf(
            if (useInternal) ExteraBoxController.getInstance().currentRxSpeedBps else externalRxSpeedBps
        )
    }
    var txSpeed by remember {
        mutableLongStateOf(
            if (useInternal) ExteraBoxController.getInstance().currentTxSpeedBps else externalTxSpeedBps
        )
    }
    var liveTotal by remember(initialNodeTotal) { mutableLongStateOf(initialNodeTotal) }

    if (useInternal) {
        DisposableEffect(Unit) {
            val ctrl = ExteraBoxController.getInstance()
            val listener = object : ExteraBoxController.TrafficListener {
                override fun onExteraBoxTrafficUpdated(
                    rxSpeedBps: Long,
                    txSpeedBps: Long,
                    nodeRxTotal: Long,
                    nodeTxTotal: Long,
                ) {
                    AndroidUtilities.runOnUIThread {
                        rxSpeed = rxSpeedBps
                        txSpeed = txSpeedBps
                        liveTotal = nodeRxTotal + nodeTxTotal
                    }
                }
            }
            ctrl.addTrafficListener(listener)
            onDispose { ctrl.removeTrafficListener(listener) }
        }
    }

    val shownRx = if (useInternal) rxSpeed else externalRxSpeedBps
    val shownTx = if (useInternal) txSpeed else externalTxSpeedBps
    val shownTotal = if (useInternal) liveTotal else initialNodeTotal

    if (runningNow || shownTotal > 0L) {
        val scheme = MaterialTheme.colorScheme
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            if (runningNow) {
                ExteraStatusPill(
                    text = "↓ ${TrafficFormatter.formatSpeed(shownRx)}",
                    containerColor = scheme.primary.copy(alpha = 0.14f),
                    contentColor = scheme.primary,
                )
                ExteraStatusPill(
                    text = "↑ ${TrafficFormatter.formatSpeed(shownTx)}",
                    containerColor = scheme.surfaceContainerHigh,
                    contentColor = scheme.onSurfaceVariant,
                )
            }
            ExteraStatusPill(
                text = "Σ ${TrafficFormatter.formatBytes(shownTotal)}",
                containerColor = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExteraProxyHeroCard(
    state: ExteraBoxState,
    selected: ServerNode?,
    isRunning: Boolean,
    isConnecting: Boolean,
    activePort: Int,
    rxSpeedBps: Long = -1L,
    txSpeedBps: Long = -1L,
    lastError: String?,
    onCardClick: () -> Unit,
    onToggleClick: () -> Unit,
    onFastestClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val activeOn = state.enabled && (isRunning || isConnecting)
    val runningNow = state.enabled && isRunning
    val scheme = MaterialTheme.colorScheme
    val status = MaterialTheme.exteraStatus

    val containerColor = MaterialTheme.exteraSurface.cardContainer

    val techInfo = remember(selected?.id, selected?.rawJson, selected?.protocol) {
        selected?.let { NodeMetaExtractor.getTechInfo(it) }
    }
    val country = remember(selected?.countryCode, selected?.name) {
        selected?.countryCode?.trim().orEmpty().ifEmpty {
            selected?.name?.let(::extractCountryCodeFromFlagEmoji).orEmpty()
        }
    }
    val dcId = remember(activeOn, selected?.id) { getCurrentTelegramDcId() }
    val routeSummary = remember(activeOn, country, selected?.name, dcId) {
        formatRouteSummary(country, selected?.name, dcId)
    }
    val nodeTotal = (selected?.rxBytes ?: 0L) + (selected?.txBytes ?: 0L)

    val mapHeight by animateDpAsState(
        targetValue = if (activeOn) 178.dp else 148.dp,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "heroMapHeight",
    )

    Surface(
        onClick = onCardClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor,
        border = if (activeOn) BorderStroke(1.dp, scheme.primary.copy(alpha = 0.28f)) else null,
        shadowElevation = if (activeOn) 2.dp else 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(mapHeight)
                    .clipToBounds(),
            ) {
                ExteraProxyRouteMapBackdrop(
                    activeOn = activeOn,
                    runningNow = runningNow,
                    isConnecting = isConnecting,
                    proxyCountryCode = country,
                    proxyName = selected?.name,
                    dcId = dcId,
                    containerColor = containerColor,
                    modifier = Modifier.matchParentSize(),
                )

                Surface(
                    shape = CircleShape,
                    color = scheme.surfaceContainerHigh.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 14.dp, top = 12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        runningNow -> status.good
                                        isConnecting -> scheme.primary
                                        else -> scheme.outline
                                    },
                                ),
                        )
                        Text(
                            text = if (activeOn) routeSummary else "Карта маршрута",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (country.isNotEmpty()) {
                                VectorFlagIcon(
                                    countryCode = country,
                                    modifier = Modifier.size(width = 24.dp, height = 16.dp),
                                )
                            }
                            Text(
                                text = selected?.let {
                                    if (country.isNotEmpty()) stripFlagEmojis(it.name) else it.name
                                } ?: "Прокси",
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!lastError.isNullOrBlank() && !state.enabled) {
                                ExteraStatusPill("ERR", status.badContainer, status.onBadContainer)
                            }
                            techInfo?.let { info ->
                                if (info.protocol.isNotBlank()) {
                                    ExteraStatusPill(info.protocol, scheme.primaryContainer, scheme.onPrimaryContainer)
                                }
                                if (!info.transport.isNullOrBlank()) {
                                    ExteraStatusPill(info.transport, scheme.secondaryContainer, scheme.onSecondaryContainer)
                                }
                                if (!info.mask.isNullOrBlank()) {
                                    ExteraStatusPill(info.mask, scheme.tertiaryContainer, scheme.onTertiaryContainer)
                                }
                            }
                            if (selected != null && selected.latencyMs != 0) {
                                ExteraPingPill(latencyMs = selected.latencyMs)
                            }
                            if (country.isNotEmpty()) {
                                val loc = if (!selected?.resolvedIp.isNullOrBlank()) "$country · ${selected?.resolvedIp}" else country
                                ExteraStatusPill(loc, scheme.surfaceContainerHighest, scheme.onSurface)
                            }
                            if (runningNow && activePort > 0) {
                                ExteraStatusPill(":$activePort", scheme.surfaceContainerHigh, scheme.onSurfaceVariant)
                            }
                        }
                        if (!lastError.isNullOrBlank() && !state.enabled) {
                            Text(
                                text = lastError,
                                style = MaterialTheme.typography.bodySmall,
                                color = status.bad,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    HeroProxyActionButton(
                        activeOn = activeOn,
                        runningNow = runningNow,
                        isConnecting = isConnecting,
                        onToggleClick = onToggleClick,
                    )
                }

                if (runningNow || nodeTotal > 0L || onFastestClick != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            HeroTrafficRow(
                                runningNow = runningNow,
                                initialNodeTotal = nodeTotal,
                                externalRxSpeedBps = rxSpeedBps,
                                externalTxSpeedBps = txSpeedBps,
                            )
                        }
                        if (onFastestClick != null) {
                            val fastestInteractionSource = remember { MutableInteractionSource() }
                            Surface(
                                onClick = onFastestClick,
                                shape = CircleShape,
                                color = scheme.secondaryContainer,
                                interactionSource = fastestInteractionSource,
                                modifier = Modifier.exteraPressScale(fastestInteractionSource, pressedScale = 0.96f),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Icon(
                                        imageVector = ExteraIcons.Bolt,
                                        contentDescription = "Быстрый сервер",
                                        tint = scheme.onSecondaryContainer,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Авто",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }

                val strokeWidthPx = with(LocalDensity.current) { 2.5.dp.toPx() }
                when {
                    isConnecting -> LinearWavyProgressIndicator(
                        color = scheme.primary,
                        trackColor = scheme.surfaceContainerHighest,
                        stroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
                        trackStroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
                        wavelength = 24.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    runningNow -> LinearWavyProgressIndicator(
                        progress = { 1f },
                        color = scheme.primary,
                        trackColor = scheme.surfaceContainerHighest,
                        stroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
                        trackStroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
                        wavelength = 24.dp,
                        amplitude = { 0.85f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    else -> LinearWavyProgressIndicator(
                        progress = { 1f },
                        color = if (!lastError.isNullOrBlank()) status.bad else scheme.outlineVariant,
                        trackColor = scheme.surfaceContainerHighest,
                        stroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
                        trackStroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
                        amplitude = { 0f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
