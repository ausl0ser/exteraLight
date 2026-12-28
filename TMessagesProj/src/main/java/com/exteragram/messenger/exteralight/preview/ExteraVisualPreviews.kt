/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.preview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraMetricTextStyles
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.MorphPolygonShape
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraPressScale
import com.exteragram.messenger.exteralight.compose.exteraStatus
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.inline.ExteraMathEvaluator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExteraFeaturePreviewCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    footerContent: (@Composable () -> Unit)? = null,
    previewContent: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val iconContainerColor by animateColorAsState(
        targetValue = if (checked) scheme.primaryContainer else scheme.surfaceContainerHighest,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "previewCardIconBg",
    )
    val iconTintColor by animateColorAsState(
        targetValue = if (checked) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "previewCardIconTint",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 24.dp,
                topEnd = 24.dp,
                bottomStart = 6.dp,
                bottomEnd = 6.dp,
            ),
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 136.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!hint.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        ExteraStatusPill(
                            text = hint,
                            containerColor = scheme.surfaceContainerHighest.copy(alpha = 0.92f),
                            contentColor = scheme.onSurfaceVariant,
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    previewContent()
                }
            }
        }

        Surface(
            onClick = { onCheckedChange(!checked) },
            interactionSource = interactionSource,
            shape = RoundedCornerShape(
                topStart = 6.dp,
                topEnd = 6.dp,
                bottomStart = 24.dp,
                bottomEnd = 24.dp,
            ),
            color = MaterialTheme.exteraSurface.cardContainer,
            modifier = Modifier
                .fillMaxWidth()
                .exteraPressScale(interactionSource, pressedScale = 0.98f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedPolygonShape(MaterialShapes.Square))
                            .background(iconContainerColor),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTintColor,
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
                            maxLines = 1,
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

                if (footerContent != null) {
                    footerContent()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun M3eSystemUiPreview(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var demoOn by remember { mutableStateOf(true) }

    val dialogRadius by animateDpAsState(
        targetValue = if (enabled) 20.dp else 6.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "m3eDialogRadius",
    )
    val dialogColor by animateColorAsState(
        targetValue = if (enabled) scheme.surfaceContainerHighest else scheme.surface,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 450f),
        label = "m3eDialogColor",
    )
    val okBgColor by animateColorAsState(
        targetValue = if (enabled) scheme.primaryContainer else Color.Transparent,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 450f),
        label = "m3eOkBg",
    )
    val okFgColor by animateColorAsState(
        targetValue = if (enabled) scheme.onPrimaryContainer else scheme.primary,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 450f),
        label = "m3eOkFg",
    )
    val okRadius by animateDpAsState(
        targetValue = if (enabled) 14.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
        label = "m3eOkRadius",
    )
    val switchTrackColor by animateColorAsState(
        targetValue = when {
            demoOn && enabled -> scheme.primary
            demoOn -> scheme.primary.copy(alpha = 0.5f)
            enabled -> scheme.surfaceContainerHighest
            else -> scheme.outlineVariant.copy(alpha = 0.65f)
        },
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "m3eSwitchTrack",
    )
    val switchThumbColor by animateColorAsState(
        targetValue = when {
            demoOn && enabled -> scheme.onPrimary
            demoOn -> scheme.primary
            enabled -> scheme.outline
            else -> scheme.surface
        },
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "m3eSwitchThumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (demoOn) 18.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "m3eSwitchThumbOffset",
    )
    val thumbSize by animateDpAsState(
        targetValue = when {
            enabled && demoOn -> 20.dp
            enabled -> 14.dp
            else -> 18.dp
        },
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "m3eSwitchThumbSize",
    )
    val pillBg by animateColorAsState(
        targetValue = if (enabled) scheme.primaryContainer else scheme.surfaceContainerHighest,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 450f),
        label = "m3ePillBg",
    )
    val pillFg by animateColorAsState(
        targetValue = if (enabled) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 450f),
        label = "m3ePillFg",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { demoOn = !demoOn },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ExteraStatusPill(
            text = if (enabled) "M3 Expressive" else "Классика",
            containerColor = pillBg,
            contentColor = pillFg,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(dialogRadius),
                color = dialogColor,
                border = BorderStroke(
                    width = 1.dp,
                    color = scheme.outlineVariant.copy(alpha = if (enabled) 0.35f else 0.6f),
                ),
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Диалог",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = if (enabled) "Мягкий контейнер и pill-кнопка" else "Плоский стиль без скруглений",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(okRadius))
                                .background(okBgColor)
                                .padding(horizontal = if (enabled) 12.dp else 6.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "ОК",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = okFgColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .width(46.dp)
                        .height(28.dp)
                        .clip(CircleShape)
                        .background(switchTrackColor)
                        .then(
                            if (enabled && !demoOn) {
                                Modifier.border(1.5.dp, scheme.outline, CircleShape)
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 4.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                            .size(thumbSize)
                            .clip(CircleShape)
                            .background(switchThumbColor),
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = enabled && demoOn,
                            enter = fadeIn(spring(stiffness = 700f)),
                            exit = fadeOut(spring(stiffness = 700f)),
                        ) {
                            Icon(
                                imageVector = ExteraIcons.Check,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
                Text(
                    text = if (demoOn) "Вкл" else "Выкл",
                    style = ExteraMetricTextStyles.metricLabel,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun TactilePressPreview(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val cardInteraction = remember { MutableInteractionSource() }
    val btn1Interaction = remember { MutableInteractionSource() }
    val btn2Interaction = remember { MutableInteractionSource() }

    val cardPressed by cardInteraction.collectIsPressedAsState()
    val btn1Pressed by btn1Interaction.collectIsPressedAsState()
    val btn2Pressed by btn2Interaction.collectIsPressedAsState()
    val anyPressed = cardPressed || btn1Pressed || btn2Pressed

    val pressSpring = remember { spring<Float>(dampingRatio = 0.58f, stiffness = 750f) }
    val cardScale = animateFloatAsState(
        targetValue = if (cardPressed && enabled) 0.955f else 1f,
        animationSpec = pressSpring,
        label = "tactileCardScale",
    )
    val btn1Scale = animateFloatAsState(
        targetValue = if (btn1Pressed && enabled) 0.955f else 1f,
        animationSpec = pressSpring,
        label = "tactileBtn1Scale",
    )
    val btn2Scale = animateFloatAsState(
        targetValue = if (btn2Pressed && enabled) 0.955f else 1f,
        animationSpec = pressSpring,
        label = "tactileBtn2Scale",
    )

    val badgeText = when {
        !enabled -> "Сжатие выкл."
        anyPressed -> "Нажато · 96%"
        else -> "Нажми и подержи"
    }
    val badgeBg by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.surfaceContainerHighest
            anyPressed -> scheme.primaryContainer
            else -> scheme.secondaryContainer
        },
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "tactileBadgeBg",
    )
    val badgeFg by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.onSurfaceVariant
            anyPressed -> scheme.onPrimaryContainer
            else -> scheme.onSecondaryContainer
        },
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "tactileBadgeFg",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = badgeBg,
        ) {
            Text(
                text = badgeText,
                style = ExteraMetricTextStyles.metricLabel,
                color = badgeFg,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }

        Surface(
            onClick = {},
            interactionSource = cardInteraction,
            shape = RoundedCornerShape(16.dp),
            color = scheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val s = cardScale.value
                    scaleX = s
                    scaleY = s
                },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                ) {
                    Icon(
                        imageVector = ExteraIcons.Bolt,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = "Карточка с откликом",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                onClick = {},
                interactionSource = btn1Interaction,
                shape = RoundedCornerShape(14.dp),
                color = scheme.primaryContainer,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val s = btn1Scale.value
                        scaleX = s
                        scaleY = s
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    Text(
                        text = "Кнопка 1",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onPrimaryContainer,
                        maxLines = 1,
                    )
                }
            }
            Surface(
                onClick = {},
                interactionSource = btn2Interaction,
                shape = RoundedCornerShape(14.dp),
                color = scheme.secondaryContainer,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val s = btn2Scale.value
                        scaleX = s
                        scaleY = s
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    Text(
                        text = "Кнопка 2",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSecondaryContainer,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MorphingElementsPreview(
    morphFab: Boolean,
    morphCheckboxes: Boolean,
    expressiveTabs: Boolean,
    morphLoaders: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme

    // 1. FAB: Square -> Cookie7Sided -> Clover4Leaf -> Pill
    val fabPolygons = remember {
        listOf(
            MaterialShapes.Square,
            MaterialShapes.Cookie7Sided,
            MaterialShapes.Clover4Leaf,
            MaterialShapes.Pill,
        )
    }

    // 2. Чекбоксы: Circle -> Burst
    val checkboxMorph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Burst) }
    var selectedChecks by remember { mutableStateOf(setOf(0, 2)) }

    // 3. Вкладки: ChatBubbleOutline, Folder, Settings
    val tabIcons = remember {
        listOf(
            ExteraIcons.ChatBubbleOutline,
            ExteraIcons.Folder,
            ExteraIcons.Settings,
        )
    }
    var activeTab by remember { mutableIntStateOf(0) }
    var prevTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MorphingFabSample(
                    morphFab = morphFab,
                    fabPolygons = fabPolygons,
                )
                Text(
                    text = "FAB",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(46.dp),
                ) {
                    for (i in 0 until 3) {
                        val isChecked = i in selectedChecks
                        MorphingCheckSample(
                            index = i,
                            isChecked = isChecked,
                            morphCheckboxes = morphCheckboxes,
                            checkboxMorph = checkboxMorph,
                            onToggle = {
                                selectedChecks = if (isChecked) selectedChecks - i else selectedChecks + i
                            },
                        )
                    }
                }
                Text(
                    text = "Чекбоксы",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(46.dp),
                ) {
                    if (morphLoaders) {
                        LoadingIndicator(
                            color = scheme.primary,
                            modifier = Modifier.size(36.dp),
                        )
                    } else {
                        CircularProgressIndicator(
                            color = scheme.primary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Text(
                    text = "Лоадер",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = scheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .padding(3.dp),
                ) {
                    val slotWidth = maxWidth / tabIcons.size
                    val movingRight = activeTab >= prevTab
                    val startTarget = slotWidth * activeTab
                    val endTarget = slotWidth * (activeTab + 1)

                    val startEdgeState = animateDpAsState(
                        targetValue = startTarget,
                        animationSpec = if (expressiveTabs) {
                            spring(
                                dampingRatio = 0.62f,
                                stiffness = if (movingRight) 340f else 680f,
                            )
                        } else {
                            spring(dampingRatio = 1f, stiffness = 1600f)
                        },
                        label = "tabStartEdge",
                    )
                    val endEdgeState = animateDpAsState(
                        targetValue = endTarget,
                        animationSpec = if (expressiveTabs) {
                            spring(
                                dampingRatio = 0.62f,
                                stiffness = if (movingRight) 680f else 340f,
                            )
                        } else {
                            spring(dampingRatio = 1f, stiffness = 1600f)
                        },
                        label = "tabEndEdge",
                    )
                    val pillColor by animateColorAsState(
                        targetValue = if (expressiveTabs) scheme.primaryContainer else scheme.surfaceContainerLowest,
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
                        label = "tabPillColor",
                    )
                    val pillRadius by animateDpAsState(
                        targetValue = if (expressiveTabs) 15.dp else 8.dp,
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 480f),
                        label = "tabPillRadius",
                    )

                    Box(
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val minWidthPx = 18.dp.roundToPx().coerceAtMost(constraints.maxWidth)
                                val rawStartPx = startEdgeState.value.roundToPx()
                                val rawEndPx = endEdgeState.value.roundToPx()
                                val clampedStart = rawStartPx.coerceIn(0, (constraints.maxWidth - minWidthPx).coerceAtLeast(0))
                                val clampedEnd = rawEndPx.coerceIn(clampedStart + minWidthPx, constraints.maxWidth)
                                val pillConstraints = Constraints.fixed(
                                    width = (clampedEnd - clampedStart).coerceAtLeast(minWidthPx),
                                    height = constraints.maxHeight,
                                )
                                val placeable = measurable.measure(pillConstraints)
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.placeRelative(clampedStart, 0)
                                }
                            }
                            .clip(RoundedCornerShape(pillRadius))
                            .background(pillColor),
                    )

                    Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                        tabIcons.forEachIndexed { index, icon ->
                            val isSelected = index == activeTab
                            val iconTint by animateColorAsState(
                                targetValue = when {
                                    isSelected && expressiveTabs -> scheme.onPrimaryContainer
                                    isSelected -> scheme.primary
                                    else -> scheme.onSurfaceVariant
                                },
                                animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
                                label = "tabIconTint$index",
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        if (index != activeTab) {
                                            prevTab = activeTab
                                            activeTab = index
                                        }
                                    },
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = if (expressiveTabs) "Вкладки · упругая pill-подложка" else "Вкладки · классика",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MorphingFabSample(
    morphFab: Boolean,
    fabPolygons: List<androidx.graphics.shapes.RoundedPolygon>,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var prevFabIndex by remember { mutableIntStateOf(0) }
    var fabIndex by remember { mutableIntStateOf(0) }
    val fabMorphAnim = remember { Animatable(1f) }
    val fabMorph = remember(prevFabIndex, fabIndex, fabPolygons) {
        Morph(fabPolygons[prevFabIndex], fabPolygons[fabIndex])
    }
    LaunchedEffect(morphFab) {
        if (!morphFab) {
            fabMorphAnim.snapTo(1f)
        }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(46.dp)
            .graphicsLayer {
                shape = if (morphFab) {
                    MorphPolygonShape(morph = fabMorph, progress = fabMorphAnim.value)
                } else {
                    CircleShape
                }
                clip = true
            }
            .background(scheme.primaryContainer)
            .clickable {
                val next = (fabIndex + 1) % fabPolygons.size
                if (!fabMorphAnim.isRunning) {
                    prevFabIndex = fabIndex
                    fabIndex = next
                    if (morphFab) {
                        scope.launch {
                            fabMorphAnim.snapTo(0f)
                            fabMorphAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.58f, stiffness = 400f),
                            )
                        }
                    }
                } else {
                    fabIndex = next
                    if (morphFab) {
                        scope.launch {
                            fabMorphAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.58f, stiffness = 400f),
                            )
                        }
                    }
                }
            },
    ) {
        Icon(
            imageVector = ExteraIcons.Add,
            contentDescription = null,
            tint = scheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun MorphingCheckSample(
    index: Int,
    isChecked: Boolean,
    morphCheckboxes: Boolean,
    checkboxMorph: Morph,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val morphProgressState = animateFloatAsState(
        targetValue = if (isChecked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "checkMorph$index",
    )
    val checkBg by animateColorAsState(
        targetValue = if (isChecked) scheme.primary else Color.Transparent,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "checkBg$index",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(28.dp)
            .graphicsLayer {
                shape = if (morphCheckboxes) {
                    MorphPolygonShape(morph = checkboxMorph, progress = morphProgressState.value)
                } else {
                    CircleShape
                }
                clip = true
            }
            .background(checkBg)
            .then(
                if (isChecked) {
                    Modifier
                } else {
                    Modifier.border(1.5.dp, scheme.outline, CircleShape)
                },
            )
            .clickable(onClick = onToggle),
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visible = isChecked,
            enter = fadeIn(spring(stiffness = 700f)),
            exit = fadeOut(spring(stiffness = 700f)),
        ) {
            Icon(
                imageVector = ExteraIcons.Check,
                contentDescription = null,
                tint = scheme.onPrimary,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
fun MediaGridPinchPreview(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val columnSteps = remember { listOf(3, 5, 7) }
    var stepIndex by remember { mutableIntStateOf(1) }
    val columns = if (enabled) columnSteps[stepIndex] else 5

    val tileIcons = remember {
        listOf(
            ExteraIcons.Star,
            ExteraIcons.Face,
            ExteraIcons.Bolt,
            ExteraIcons.Palette,
            ExteraIcons.MusicNote,
            ExteraIcons.AutoAwesome,
            ExteraIcons.Verified,
            ExteraIcons.Public,
        )
    }
    val tileCount = 12
    val rows = remember(columns) { (0 until tileCount).chunked(columns) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (enabled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val canShrink = stepIndex > 0
                    val canGrow = stepIndex < columnSteps.lastIndex
                    Surface(
                        onClick = { if (canShrink) stepIndex-- },
                        enabled = canShrink,
                        shape = CircleShape,
                        color = if (canShrink) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                        modifier = Modifier.size(26.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .width(10.dp)
                                    .height(2.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canShrink) scheme.onSecondaryContainer
                                        else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    ),
                            )
                        }
                    }
                    Text(
                        text = "$columns кол.",
                        style = ExteraMetricTextStyles.metricLabel,
                        color = scheme.onSurface,
                        maxLines = 1,
                    )
                    Surface(
                        onClick = { if (canGrow) stepIndex++ },
                        enabled = canGrow,
                        shape = CircleShape,
                        color = if (canGrow) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                        modifier = Modifier.size(26.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = ExteraIcons.Add,
                                contentDescription = null,
                                tint = if (canGrow) scheme.onSecondaryContainer
                                else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            } else {
                ExteraStatusPill(
                    text = "Зафиксировано",
                    containerColor = scheme.surfaceContainerHighest,
                    contentColor = scheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceContainerLowest)
                .clickable(enabled = enabled) {
                    stepIndex = (stepIndex + 1) % columnSteps.size
                }
                .padding(8.dp)
                .animateContentSize(animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f)),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val tileHeight = when (columns) {
                3 -> 30.dp
                5 -> 26.dp
                else -> 22.dp
            }
            val iconSize = when (columns) {
                3 -> 16.dp
                5 -> 14.dp
                else -> 12.dp
            }
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    rowItems.forEach { index ->
                        val bg = when (index % 4) {
                            0 -> scheme.primaryContainer
                            1 -> scheme.secondaryContainer
                            2 -> scheme.tertiaryContainer
                            else -> scheme.surfaceContainerHighest
                        }
                        val fg = when (index % 4) {
                            0 -> scheme.onPrimaryContainer
                            1 -> scheme.onSecondaryContainer
                            2 -> scheme.onTertiaryContainer
                            else -> scheme.onSurfaceVariant
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(tileHeight)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg),
                        ) {
                            Icon(
                                imageVector = tileIcons[index % tileIcons.size],
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(iconSize),
                            )
                        }
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private data class HighlightTokenSpec(
    val id: String,
    val label: String,
    val detail: String,
)

@Composable
fun InlineHighlightsPreview(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val tokens = remember {
        listOf(
            HighlightTokenSpec("cur", "49 €", "49 € ≈ 5 240 ₽ · \$53.1"),
            HighlightTokenSpec("tz", "19:30 МСК", "19:30 МСК → местное время"),
            HighlightTokenSpec("len", "12 км", "12 км = 7.46 mi"),
        )
    }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var lastToken by remember { mutableStateOf(tokens.first()) }
    val activeToken = if (enabled) tokens.firstOrNull { it.id == selectedId } else null

    val onTokenClick: (HighlightTokenSpec) -> Unit = { token ->
        if (selectedId == token.id) {
            selectedId = null
        } else {
            lastToken = token
            selectedId = token.id
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled) selectedId = null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = 18.dp,
                bottomEnd = 6.dp,
            ),
            color = scheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(0.94f),
        ) {
            if (!enabled) {
                Text(
                    text = "Ужин 49 € в 19:30 МСК, 12 км",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            } else {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Ужин",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                    InlineTokenPill(
                        token = tokens[0],
                        selected = selectedId == tokens[0].id,
                        onClick = { onTokenClick(tokens[0]) },
                    )
                    Text(
                        text = "в",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                    InlineTokenPill(
                        token = tokens[1],
                        selected = selectedId == tokens[1].id,
                        onClick = { onTokenClick(tokens[1]) },
                    )
                    Text(
                        text = ",",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                    InlineTokenPill(
                        token = tokens[2],
                        selected = selectedId == tokens[2].id,
                        onClick = { onTokenClick(tokens[2]) },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = activeToken != null,
            enter = expandVertically(spring(dampingRatio = 0.72f, stiffness = 460f)) +
                fadeIn(spring(stiffness = 600f)),
            exit = shrinkVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) +
                fadeOut(spring(stiffness = 600f)),
        ) {
            val token = lastToken
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = scheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = ExteraIcons.AutoAwesome,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = token.detail,
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineTokenPill(
    token: HighlightTokenSpec,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.primaryContainer,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "tokenBg_${token.id}",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) scheme.onPrimary else scheme.onPrimaryContainer,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "tokenFg_${token.id}",
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = bg,
    ) {
        Text(
            text = token.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun InlineCalculatorPreview(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val samples = remember {
        listOf(
            "= 1500 * 1.2",
            "= 10 km to mi",
            "= 100 f to c",
        )
    }
    var selectedSample by remember { mutableStateOf(samples.first()) }
    val evalResult = remember(selectedSample) { ExteraMathEvaluator.evaluate(selectedSample) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AnimatedVisibility(
            visible = enabled && evalResult != null,
            enter = expandVertically(spring(dampingRatio = 0.72f, stiffness = 460f)) +
                fadeIn(spring(stiffness = 600f)),
            exit = shrinkVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) +
                fadeOut(spring(stiffness = 600f)),
        ) {
            evalResult?.let { result ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = scheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = result.expression,
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = result.formattedLine,
                            style = ExteraMetricTextStyles.ping,
                            color = scheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = selectedSample,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(16.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            samples.forEach { sample ->
                val isSelected = sample == selectedSample
                val chipBg by animateColorAsState(
                    targetValue = if (isSelected) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
                    label = "calcChipBg",
                )
                val chipFg by animateColorAsState(
                    targetValue = if (isSelected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
                    label = "calcChipFg",
                )
                Surface(
                    onClick = { selectedSample = sample },
                    shape = RoundedCornerShape(10.dp),
                    color = chipBg,
                ) {
                    Text(
                        text = sample,
                        style = ExteraMetricTextStyles.metricLabel,
                        color = chipFg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun BotPrivacyAndLastSeenPreview(
    botPrivacyActive: Boolean,
    privacyLabel: String,
    ghostActive: Boolean,
    showOwnLastSeen: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val statusColors = MaterialTheme.exteraStatus

    val botBadgeBg by animateColorAsState(
        targetValue = if (botPrivacyActive) scheme.primaryContainer else scheme.surfaceContainerHighest,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "botBadgeBg",
    )
    val botBadgeFg by animateColorAsState(
        targetValue = if (botPrivacyActive) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "botBadgeFg",
    )

    val statusText = when {
        ghostActive -> "Режим призрака · был(а) 5 мин"
        showOwnLastSeen -> "был(а) недавно"
        else -> "в сети"
    }
    val statusDotColor by animateColorAsState(
        targetValue = when {
            ghostActive -> statusColors.warn
            showOwnLastSeen -> scheme.outline
            else -> statusColors.good
        },
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "ownStatusDot",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = scheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier.padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (botPrivacyActive) ExteraIcons.Security else ExteraIcons.Extension,
                        contentDescription = null,
                        tint = if (botPrivacyActive) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Новый бот",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = ExteraIcons.KeyboardArrowRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    ExteraStatusPill(
                        text = if (botPrivacyActive) privacyLabel else "Основной",
                        containerColor = botBadgeBg,
                        contentColor = botBadgeFg,
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = scheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier.padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (ghostActive) statusColors.warnContainer else scheme.primaryContainer),
                    ) {
                        Icon(
                            imageVector = if (ghostActive) ExteraIcons.VisibilityOff else ExteraIcons.Visibility,
                            contentDescription = null,
                            tint = if (ghostActive) statusColors.onWarnContainer else scheme.onPrimaryContainer,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = "Ты",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurface,
                        maxLines = 1,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusDotColor),
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun DocumentViewerPreview(
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val surface = MaterialTheme.exteraSurface
    val accentBg by animateColorAsState(
        targetValue = if (enabled) scheme.primaryContainer else scheme.surfaceContainerHighest,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "docPreviewBadgeBg",
    )
    val accentFg by animateColorAsState(
        targetValue = if (enabled) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "docPreviewBadgeFg",
    )
    val highlightBg by animateColorAsState(
        targetValue = if (enabled) scheme.primary else scheme.surfaceContainerHighest,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "docPreviewHlBg",
    )
    val highlightFg by animateColorAsState(
        targetValue = if (enabled) scheme.onPrimary else scheme.onSurfaceVariant,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "docPreviewHlFg",
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = surface.cardContainer,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = ExteraIcons.Description,
                    contentDescription = null,
                    tint = if (enabled) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "server.log",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ExteraStatusPill(
                    text = "UTF-8",
                    containerColor = accentBg,
                    contentColor = accentFg,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PreviewDocLine(
                    number = "12",
                    content = "[INFO] Connected to gateway",
                    highlight = null,
                    highlightBg = highlightBg,
                    highlightFg = highlightFg,
                    enabled = enabled,
                )
                PreviewDocLine(
                    number = "13",
                    content = "[WARN] Retry timeout=3000ms",
                    highlight = "timeout",
                    highlightBg = highlightBg,
                    highlightFg = highlightFg,
                    enabled = enabled,
                )
                PreviewDocLine(
                    number = "14",
                    content = "[INFO] Session ready",
                    highlight = null,
                    highlightBg = highlightBg,
                    highlightFg = highlightFg,
                    enabled = enabled,
                )
            }
        }
    }
}

@Composable
private fun PreviewDocLine(
    number: String,
    content: String,
    highlight: String?,
    highlightBg: Color,
    highlightFg: Color,
    enabled: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = number,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontFeatureSettings = "tnum",
            ),
            color = scheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.width(20.dp),
        )
        if (highlight != null && content.contains(highlight)) {
            val start = content.indexOf(highlight)
            val end = start + highlight.length
            val annotated = androidx.compose.ui.text.buildAnnotatedString {
                append(content)
                addStyle(
                    androidx.compose.ui.text.SpanStyle(
                        background = highlightBg,
                        color = highlightFg,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    start = start,
                    end = end,
                )
            }
            Text(
                text = annotated,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                ),
                color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = content,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                ),
                color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
