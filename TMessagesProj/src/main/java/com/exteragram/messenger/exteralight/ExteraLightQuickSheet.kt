/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.ayulight.AyuLightConfig
import com.exteragram.messenger.ayulight.AyuLightPreferencesActivity
import com.exteragram.messenger.exterabox.ExteraBoxController
import com.exteragram.messenger.exterabox.ServersPreferencesActivity
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.stripFlagEmojis
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import java.lang.ref.WeakReference

class ExteraLightQuickSheet(
    private val fragment: BaseFragment,
) : ExteraComposeBottomSheet(fragment, needFocus = false) {

    private fun safePresent(target: BaseFragment) {
        if (!fragment.isFinished && fragment.parentLayout != null) {
            fragment.presentFragment(target)
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
    @Composable
    override fun SheetContent() {
        val boxCtrl = remember { ExteraBoxController.getInstance() }
        var stateTick by remember { mutableIntStateOf(0) }
        var fastestSearching by remember { mutableStateOf(false) }
        var showGhostTimerDialog by remember { mutableStateOf(false) }

        DisposableEffect(Unit) {
            val stateListener = object : ExteraBoxController.StateListener {
                override fun onExteraBoxStateChanged() {
                    AndroidUtilities.runOnUIThread { stateTick++ }
                }
            }
            val ghostObserver = NotificationCenter.NotificationCenterDelegate { id, _, _ ->
                if (id == AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED) {
                    stateTick++
                }
            }
            boxCtrl.addListener(stateListener)
            NotificationCenter.getGlobalInstance().addObserver(ghostObserver, AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED)
            onDispose {
                boxCtrl.removeListener(stateListener)
                NotificationCenter.getGlobalInstance().removeObserver(ghostObserver, AyuLightConfig.NOTIFICATION_GHOST_MODE_CHANGED)
            }
        }

        @Suppress("UNUSED_VARIABLE")
        val tick = stateTick
        val snap = boxCtrl.getStateSnapshot()
        val selected = boxCtrl.getSelectedNode()
        val running = boxCtrl.isRunning()
        val connecting = boxCtrl.isConnecting
        val pausedVpn = boxCtrl.isPausedBySystemVpn()
        val ghostOn = AyuLightConfig.isGhostModeActive()
        val remain = AyuLightConfig.getGhostTimerRemainingLabel()

        val scheme = MaterialTheme.colorScheme
        val bottomInset = LocalExteraSafeInsets.current.bottom

        val infinite = rememberInfiniteTransition(label = "quickLogo")
        val spinDeg by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 11000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "quickLogoDeg",
        )
        val logoShape = RoundedPolygonShape(MaterialShapes.Cookie9Sided, rotationDegrees = spinDeg)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp + bottomInset),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Drag handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.outlineVariant.copy(alpha = 0.7f)),
            )

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(logoShape)
                        .background(scheme.primary),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_foreground_solid),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(scheme.onPrimary),
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Меню exteraLight",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Управление прокси и приватностью",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        dismiss()
                        safePresent(ExteraLightPreferencesActivity())
                    },
                ) {
                    Icon(
                        imageVector = ExteraIcons.Settings,
                        contentDescription = "Настройки exteraLight",
                    )
                }
            }

            // Status wavy indicator
            val strokePx = with(LocalDensity.current) { 2.4.dp.toPx() }
            val activeWave = running || connecting || ghostOn
            when {
                connecting -> LinearWavyProgressIndicator(
                    color = scheme.primary,
                    trackColor = scheme.surfaceContainerHighest,
                    stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                    trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                    wavelength = 24.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                activeWave -> LinearWavyProgressIndicator(
                    progress = { 1f },
                    color = scheme.primary,
                    trackColor = scheme.surfaceContainerHighest,
                    stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                    trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                    wavelength = 24.dp,
                    amplitude = { 0.8f },
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> LinearWavyProgressIndicator(
                    progress = { 1f },
                    color = scheme.outlineVariant,
                    trackColor = scheme.surfaceContainerHighest,
                    stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                    trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                    amplitude = { 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Row 1: ExteraBox + Fastest
            val selectedCleanName = selected?.let { stripFlagEmojis(it.name) }
            val boxSubtitle = when {
                pausedVpn -> "Пауза (системный VPN)"
                connecting -> "Подключение..."
                running && selected != null -> {
                    val name = selectedCleanName ?: selected.name
                    if (selected.latencyMs > 0) "$name · ${selected.latencyMs} ms" else name
                }
                selected != null -> "Выкл · ${selectedCleanName ?: selected.name}"
                else -> "Добавить сервер"
            }
            val fastSubtitle = when {
                fastestSearching -> "Поиск..."
                selected != null && selected.latencyMs > 0 -> "Сейчас ${selected.latencyMs} ms"
                else -> "Авто-подбор"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickTileCard(
                    title = "Прокси",
                    subtitle = boxSubtitle,
                    icon = ExteraIcons.Public,
                    active = running || connecting,
                    loading = connecting,
                    onClick = {
                        val st = boxCtrl.getStateSnapshot()
                        if (!st.enabled && st.nodes.isEmpty()) {
                            dismiss()
                            safePresent(ServersPreferencesActivity())
                        } else {
                            boxCtrl.setEnabled(!st.enabled)
                            stateTick++
                        }
                    },
                    onLongClick = {
                        dismiss()
                        safePresent(ServersPreferencesActivity())
                    },
                    modifier = Modifier.weight(1f),
                )

                QuickTileCard(
                    title = "Быстрый узел",
                    subtitle = fastSubtitle,
                    icon = ExteraIcons.Bolt,
                    active = fastestSearching,
                    loading = fastestSearching,
                    onClick = {
                        val st = boxCtrl.getStateSnapshot()
                        if (st.nodes.isEmpty()) {
                            dismiss()
                            safePresent(ServersPreferencesActivity())
                        } else if (!fastestSearching) {
                            fastestSearching = true
                            val weakFrag = WeakReference(fragment)
                            boxCtrl.connectFastest { best, err ->
                                AndroidUtilities.runOnUIThread {
                                    fastestSearching = false
                                    stateTick++
                                    val frag = weakFrag.get() ?: return@runOnUIThread
                                    if (frag.isFinished || frag.fragmentView == null || frag.parentActivity == null) {
                                        return@runOnUIThread
                                    }
                                    if (best != null) {
                                        BulletinFactory.of(frag)
                                            .createSuccessBulletin("${stripFlagEmojis(best.name)} · ${best.latencyMs} ms")
                                            .show()
                                    } else if (err != null) {
                                        BulletinFactory.of(frag).createErrorBulletin(err).show()
                                    }
                                }
                            }
                        }
                    },
                    onLongClick = {
                        dismiss()
                        safePresent(ServersPreferencesActivity())
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            if (selected != null && ExteraBoxController.isBuiltinTgwsNode(selected)) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = scheme.tertiaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, scheme.tertiary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = ExteraIcons.Info,
                            contentDescription = null,
                            tint = scheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "TGWS (встроенный): только MTProto — возможна нестабильность, звонки и часть функций не поддерживаются.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Row 2: Ghost mode
            val ghostSubtitle = when {
                ghostOn && remain != null -> "Активен · $remain"
                ghostOn -> "Активен (удерж. — таймер)"
                else -> "Выкл (удерж. — таймер)"
            }
            QuickTileCard(
                title = "Режим призрака",
                subtitle = ghostSubtitle,
                icon = ExteraIcons.VisibilityOff,
                active = ghostOn,
                loading = false,
                onClick = {
                    AyuLightConfig.toggleGhostMode()
                    stateTick++
                },
                onLongClick = { showGhostTimerDialog = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (showGhostTimerDialog) {
            GhostTimerPickerDialog(
                onDismiss = { showGhostTimerDialog = false },
                onPickMinutes = { minutes ->
                    AyuLightConfig.enableGhostModeForMinutes(minutes)
                    stateTick++
                    showGhostTimerDialog = false
                },
                onOpenSettings = {
                    showGhostTimerDialog = false
                    dismiss()
                    safePresent(AyuLightPreferencesActivity())
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
private fun QuickTileCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    active: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (active) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "quickTileBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) scheme.onSecondaryContainer else scheme.onSurface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "quickTileFg",
    )
    val borderColor = if (active) {
        scheme.primary.copy(alpha = 0.35f)
    } else {
        scheme.outlineVariant.copy(alpha = 0.38f)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (loading) {
                    LoadingIndicator(
                        color = if (active) scheme.primary else contentColor,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) scheme.primary else contentColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (active) contentColor.copy(alpha = 0.82f) else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GhostTimerPickerDialog(
    onDismiss: () -> Unit,
    onPickMinutes: (Int) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val options = listOf(
        15 to "Включить на 15 минут",
        30 to "Включить на 30 минут",
        60 to "Включить на 60 минут",
        0 to "Включить без таймера",
    )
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
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { (minutes, label) ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        onClick = { onPickMinutes(minutes) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Transparent,
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Открыть настройки AyuLight",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        },
    )
}
