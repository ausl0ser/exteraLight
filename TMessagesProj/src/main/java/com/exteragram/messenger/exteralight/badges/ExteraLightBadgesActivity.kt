/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.badges

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.ExteraWavySectionDivider
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import java.lang.ref.WeakReference
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ExteraLightBadgesActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "Доп. бейджи"

    override fun onFragmentCreate(): Boolean {
        if (!ExteraLightBadgesController.isBadgesAdmin(currentAccount)) {
            return false
        }
        return super.onFragmentCreate()
    }

    private companion object {
        val JSON_EXAMPLE = """
{
  "badges": [
    {
      "id": 123456789,
      "documentId": 5359407509327085568,
      "emoji": "⚡",
      "text": "{name} — владелец бейджа exteraLight",
      "buttonText": "Открыть",
      "buttonUrl": "https://t.me/username"
    }
  ]
}
        """.trimIndent()
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        var uiTick by remember { mutableIntStateOf(0) }
        var showUrlDialog by remember { mutableStateOf(false) }
        var showTokenDialog by remember { mutableStateOf(false) }
        var showApiDialog by remember { mutableStateOf(false) }
        var editingRecord by remember { mutableStateOf<ExtraBadgeRecord?>(null) }
        var showNewBadgeDialog by remember { mutableStateOf(false) }

        DisposableEffect(Unit) {
            val listener = object : ExteraLightBadgesController.StateListener {
                override fun onExtraBadgesUpdated() {
                    AndroidUtilities.runOnUIThread { uiTick++ }
                }
            }
            ExteraLightBadgesController.addListener(listener)
            onDispose { ExteraLightBadgesController.removeListener(listener) }
        }

        @Suppress("UNUSED_VARIABLE")
        val tick = uiTick
        val snap = ExteraLightBadgesController.getSnapshot()
        val timeFormat = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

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
                            text = "Доп. бейджи",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = "Локальные и серверные бейджи профиля",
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
                verticalArrangement = Arrangement.Top,
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "hero") {
                    Box(modifier = Modifier.padding(bottom = 12.dp)) {
                        BadgesHeroCard(
                            snap = snap,
                            timeFormat = timeFormat,
                            onToggle = {
                                ExteraLightBadgesController.setEnabled(!snap.enabled)
                                uiTick++
                            },
                        )
                    }
                }

                item(key = "actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BadgeQuickTile(
                            icon = ExteraIcons.Verified,
                            label = if (snap.enabled) "Активны" else "Выкл",
                            highlighted = snap.enabled,
                            loading = false,
                            onClick = {
                                ExteraLightBadgesController.setEnabled(!snap.enabled)
                                uiTick++
                            },
                            modifier = Modifier.weight(1f),
                        )
                        BadgeQuickTile(
                            icon = ExteraIcons.CloudSync,
                            label = if (ExteraLightBadgesController.isSyncing) "..." else "Обновить",
                            highlighted = false,
                            loading = ExteraLightBadgesController.isSyncing,
                            onClick = {
                                if (snap.apiUrl.isBlank()) {
                                    showUrlDialog = true
                                } else {
                                    val weakSelf = WeakReference(this@ExteraLightBadgesActivity)
                                    ExteraLightBadgesController.syncFromServerAsync(silentIfUnchanged = false) { count, err ->
                                        AndroidUtilities.runOnUIThread {
                                            val self = weakSelf.get() ?: return@runOnUIThread
                                            if (err != null) self.showErrorBulletin(err)
                                            else self.showSuccessBulletin("Загружено: $count")
                                            uiTick++
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        BadgeQuickTile(
                            icon = ExteraIcons.Add,
                            label = "Выдать",
                            highlighted = false,
                            loading = false,
                            onClick = {
                                editingRecord = null
                                showNewBadgeDialog = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                        BadgeQuickTile(
                            icon = ExteraIcons.Code,
                            label = "API",
                            highlighted = false,
                            loading = false,
                            onClick = { showApiDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                item(key = "divider") {
                    ExteraWavySectionDivider(
                        active = snap.enabled,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }

                item(key = "server_section") {
                    val tokenValue = when {
                        snap.apiToken.isBlank() -> "Нет"
                        snap.apiToken.length <= 6 -> "••••••"
                        else -> "••••" + snap.apiToken.takeLast(4)
                    }
                    ExteraSegmentedSection(
                        title = "Сервер",
                        modifier = Modifier.padding(bottom = 12.dp),
                    ) {
                        ExteraSegmentedRow(
                            title = "Приоритет своих",
                            icon = ExteraIcons.Star,
                            trailingText = if (snap.overrideNative) "Вкл" else "Выкл",
                            trailingAccent = snap.overrideNative,
                            index = 0,
                            count = 3,
                            onClick = {
                                ExteraLightBadgesController.setOverrideNative(!snap.overrideNative)
                                uiTick++
                            },
                        )
                        ExteraSegmentedRow(
                            title = "Эндпоинт",
                            icon = ExteraIcons.Link,
                            trailingText = compactEndpointLabel(snap.apiUrl),
                            index = 1,
                            count = 3,
                            onClick = { showUrlDialog = true },
                        )
                        ExteraSegmentedRow(
                            title = "Токен",
                            icon = ExteraIcons.Key,
                            trailingText = tokenValue,
                            index = 2,
                            count = 3,
                            onClick = { showTokenDialog = true },
                        )
                    }
                }

                if (snap.localBadges.isNotEmpty()) {
                    item(key = "local_hdr") {
                        Text(
                            text = "Локальные · ${snap.localBadges.size}",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp),
                        )
                    }
                    itemsIndexed(
                        items = snap.localBadges,
                        key = { idx, rec -> "local_${rec.id}_$idx" },
                    ) { index, rec ->
                        var menuOpen by remember { mutableStateOf(false) }
                        val supportText = buildBadgeSupportingText(rec)
                        SegmentedListItem(
                            onClick = { editingRecord = rec },
                            onLongClick = { menuOpen = true },
                            shapes = ListItemDefaults.segmentedShapes(index = index, count = snap.localBadges.size),
                            colors = ListItemDefaults.segmentedColors(containerColor = surfaceTokens.cardContainer),
                            supportingContent = supportText?.let { txt ->
                                { Text(txt, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            },
                            trailingContent = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    ExteraStatusPill(
                                        text = "ID ${rec.id}",
                                        containerColor = scheme.secondaryContainer,
                                        contentColor = scheme.onSecondaryContainer,
                                    )
                                    Box {
                                        IconButton(
                                            onClick = { menuOpen = true },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                imageVector = ExteraIcons.Edit,
                                                contentDescription = "Действия",
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuOpen,
                                            onDismissRequest = { menuOpen = false },
                                            shape = RoundedCornerShape(16.dp),
                                        ) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(ExteraIcons.Info, contentDescription = null) },
                                                text = { Text("Проверить плашку") },
                                                onClick = {
                                                    menuOpen = false
                                                    ExteraLightBadgesController.showExtraBadgeBulletin(
                                                        this@ExteraLightBadgesActivity,
                                                        rec,
                                                        "ID ${rec.id}",
                                                    )
                                                },
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(ExteraIcons.Edit, contentDescription = null) },
                                                text = { Text("Изменить") },
                                                onClick = {
                                                    menuOpen = false
                                                    editingRecord = rec
                                                },
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(ExteraIcons.Delete, contentDescription = null) },
                                                text = { Text("Удалить") },
                                                onClick = {
                                                    menuOpen = false
                                                    ExteraLightBadgesController.removeLocalBadge(rec.id)
                                                    uiTick++
                                                },
                                            )
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    bottom = if (index < snap.localBadges.lastIndex) ListItemDefaults.SegmentedGap else 12.dp,
                                ),
                        ) {
                            Text(
                                text = buildBadgePreviewTitle(rec),
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (snap.remoteBadges.isNotEmpty()) {
                    val visibleRemote = snap.remoteBadges.take(50)
                    item(key = "remote_hdr") {
                        Text(
                            text = "Сервер · ${snap.remoteBadges.size}",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp),
                        )
                    }
                    itemsIndexed(
                        items = visibleRemote,
                        key = { idx, rec -> "remote_${rec.id}_$idx" },
                    ) { index, rec ->
                        val supportText = buildBadgeSupportingText(rec)
                        SegmentedListItem(
                            onClick = {
                                ExteraLightBadgesController.showExtraBadgeBulletin(
                                    this@ExteraLightBadgesActivity,
                                    rec,
                                    "ID ${rec.id}",
                                )
                            },
                            shapes = ListItemDefaults.segmentedShapes(index = index, count = visibleRemote.size),
                            colors = ListItemDefaults.segmentedColors(containerColor = surfaceTokens.cardContainer),
                            supportingContent = supportText?.let { txt ->
                                { Text(txt, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            },
                            trailingContent = {
                                ExteraStatusPill(
                                    text = "ID ${rec.id}",
                                    containerColor = scheme.surfaceContainerHigh,
                                    contentColor = scheme.onSurfaceVariant,
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    bottom = if (index < visibleRemote.lastIndex) ListItemDefaults.SegmentedGap else 0.dp,
                                ),
                        ) {
                            Text(
                                text = buildBadgePreviewTitle(rec),
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (showUrlDialog) {
            ServerUrlDialog(
                initialUrl = snap.apiUrl,
                onDismiss = { showUrlDialog = false },
                onSave = { url ->
                    ExteraLightBadgesController.setServerConfig(url, snap.apiToken)
                    showUrlDialog = false
                    if (url.isNotEmpty()) {
                        val weakSelf = WeakReference(this@ExteraLightBadgesActivity)
                        ExteraLightBadgesController.syncFromServerAsync { count, err ->
                            AndroidUtilities.runOnUIThread {
                                val self = weakSelf.get() ?: return@runOnUIThread
                                if (err != null) self.showErrorBulletin("Ошибка: $err")
                                else self.showSuccessBulletin("Загружено бейджей: $count")
                                uiTick++
                            }
                        }
                    }
                },
            )
        }

        if (showTokenDialog) {
            ServerTokenDialog(
                initialToken = snap.apiToken,
                onDismiss = { showTokenDialog = false },
                onSave = { token ->
                    ExteraLightBadgesController.setServerConfig(snap.apiUrl, token)
                    showTokenDialog = false
                    uiTick++
                },
            )
        }

        if (showApiDialog) {
            ApiSpecDialog(
                jsonExample = JSON_EXAMPLE,
                onDismiss = { showApiDialog = false },
                onCopy = {
                    AndroidUtilities.addToClipboard(JSON_EXAMPLE)
                    showSuccessBulletin("JSON скопирован")
                    showApiDialog = false
                },
            )
        }

        val editTarget = editingRecord
        if (showNewBadgeDialog || editTarget != null) {
            EditLocalBadgeDialog(
                existing = editTarget,
                currentAccount = currentAccount,
                onDismiss = {
                    showNewBadgeDialog = false
                    editingRecord = null
                },
                onSave = { rec ->
                    ExteraLightBadgesController.upsertLocalBadge(rec, replaceId = editTarget?.id)
                    showNewBadgeDialog = false
                    editingRecord = null
                    uiTick++
                    showSuccessBulletin("Бейдж сохранён")
                },
            )
        }
    }

    private fun compactEndpointLabel(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return "Не задан"
        val host = runCatching { URI(trimmed).host }.getOrNull()
        return host?.takeIf { it.isNotBlank() } ?: trimmed
    }

    private fun buildBadgePreviewTitle(rec: ExtraBadgeRecord): String {
        val emojiPrefix = rec.emoji?.takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty()
        val label = rec.text?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            label != null -> "$emojiPrefix$label"
            !rec.emoji.isNullOrBlank() -> rec.emoji
            rec.documentId != 0L -> "Emoji #${rec.documentId}"
            else -> "Бейдж"
        }
    }

    private fun buildBadgeSupportingText(rec: ExtraBadgeRecord): String? {
        return if (rec.documentId != 0L) "Emoji #${rec.documentId}" else null
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BadgesHeroCard(
    snap: ExtraBadgesPersistedState,
    timeFormat: SimpleDateFormat,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val active = snap.enabled
    val containerColor by animateColorAsState(
        targetValue = if (active) scheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.exteraSurface.cardContainer,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "badgesHeroBg",
    )
    val spinDeg = if (active) {
        val infinite = rememberInfiniteTransition(label = "badgesSpin")
        val deg by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "badgesSpinDeg",
        )
        deg
    } else {
        0f
    }
    val shape = RoundedPolygonShape(MaterialShapes.Cookie9Sided, spinDeg)
    val total = snap.localBadges.size + snap.remoteBadges.size

    Surface(
        onClick = onToggle,
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor,
        border = BorderStroke(
            1.dp,
            if (active) scheme.primary.copy(alpha = 0.4f) else scheme.outlineVariant.copy(alpha = 0.5f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(shape)
                        .background(if (active) scheme.primary else scheme.surfaceContainerHigh),
                ) {
                    Icon(
                        imageVector = ExteraIcons.Verified,
                        contentDescription = null,
                        tint = if (active) scheme.onPrimary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = if (active) "Доп. бейджи активны" else "Доп. бейджи выключены",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = scheme.onSurface,
                    )
                    val err = snap.lastSyncError?.takeIf { it.isNotBlank() }
                    val sub = if (err != null) {
                        "Ошибка: $err"
                    } else {
                        val syncSuffix = if (snap.lastSyncMs > 0L) " · ${timeFormat.format(Date(snap.lastSyncMs))}" else ""
                        "Локальных: ${snap.localBadges.size} · Сервер: ${snap.remoteBadges.size}$syncSuffix"
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (err != null) scheme.error else scheme.onSurfaceVariant,
                    )
                }

                ExteraStatusPill(
                    text = "$total шт.",
                    containerColor = if (active) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                    contentColor = if (active) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                )
            }

            val strokePx = with(LocalDensity.current) { 2.4.dp.toPx() }
            LinearWavyProgressIndicator(
                progress = { 1f },
                color = if (active) scheme.primary else scheme.outlineVariant,
                trackColor = scheme.surfaceContainerHighest,
                stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
                wavelength = 24.dp,
                amplitude = { if (active) 0.8f else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BadgeQuickTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    loading: Boolean,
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
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
        ) {
            if (loading) {
                LoadingIndicator(
                    color = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (highlighted) scheme.onPrimaryContainer else scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) scheme.onPrimaryContainer else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ServerUrlDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("URL сервера бейджей") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    placeholder = {
                        Text(ExteraLightBadgesController.DEFAULT_API_URL.ifBlank { "https://example.com/badges.json" })
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (ExteraLightBadgesController.DEFAULT_API_URL.isNotBlank()) {
                    TextButton(
                        onClick = { url = ExteraLightBadgesController.DEFAULT_API_URL },
                    ) {
                        Text("По умолчанию")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(url.trim()) }) {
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

@Composable
private fun ServerTokenDialog(
    initialToken: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var token by remember { mutableStateOf(initialToken) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Токен авторизации") },
        text = {
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                placeholder = { Text("Bearer-токен (пусто = без авторизации)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { onSave(token.trim()) }) {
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

@Composable
private fun ApiSpecDialog(
    jsonExample: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Формат JSON для VPS-бота") },
        text = {
            Column(
                modifier = Modifier
                    .height(300.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "GET-запрос к вашему URL должен возвращать JSON такого вида (поля documentId и emoji можно указывать вместе или одно из них):",
                    style = MaterialTheme.typography.bodySmall,
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = jsonExample,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp),
                    )
                }
                Text(
                    text = "Также поддерживаются массив [...] и map {\"123456789\": {...}}.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(LocaleController.getString(R.string.OK))
            }
        },
        dismissButton = {
            TextButton(onClick = onCopy) {
                Text("Копировать JSON")
            }
        },
    )
}

@Composable
private fun EditLocalBadgeDialog(
    existing: ExtraBadgeRecord?,
    currentAccount: Int,
    onDismiss: () -> Unit,
    onSave: (ExtraBadgeRecord) -> Unit,
) {
    var idText by remember { mutableStateOf(existing?.id?.toString().orEmpty()) }
    var docIdText by remember { mutableStateOf(existing?.documentId?.takeIf { it != 0L }?.toString().orEmpty()) }
    var emojiText by remember { mutableStateOf(existing?.emoji.orEmpty()) }
    var labelText by remember { mutableStateOf(existing?.text.orEmpty()) }
    var btnText by remember { mutableStateOf(existing?.buttonText.orEmpty()) }
    var btnUrl by remember { mutableStateOf(existing?.buttonUrl.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Выдать локальный бейдж" else "Изменить бейдж") },
        text = {
            Column(
                modifier = Modifier
                    .height(360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = idText,
                    onValueChange = { idText = it; errorMsg = null },
                    label = { Text("User/Chat ID") },
                    placeholder = { Text("например, 123456789") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = {
                        val myId = UserConfig.getInstance(currentAccount).clientUserId
                        if (myId != 0L) idText = myId.toString()
                    },
                ) {
                    Text("Подставить мой ID")
                }
                OutlinedTextField(
                    value = docIdText,
                    onValueChange = { docIdText = it; errorMsg = null },
                    label = { Text("Custom Emoji ID (documentId)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = emojiText,
                    onValueChange = { emojiText = it; errorMsg = null },
                    label = { Text("Или обычный эмодзи") },
                    placeholder = { Text("например, ⚡") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = labelText,
                    onValueChange = { labelText = it },
                    label = { Text("Текст плашки ({name})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = btnText,
                    onValueChange = { btnText = it },
                    label = { Text("Текст кнопки (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = btnUrl,
                    onValueChange = { btnUrl = it },
                    label = { Text("Ссылка кнопки https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val id = idText.trim().toLongOrNull() ?: 0L
                    val docId = docIdText.trim().toLongOrNull() ?: 0L
                    val emoji = emojiText.trim().take(16).takeIf { it.isNotEmpty() }
                    if (id == 0L) {
                        errorMsg = "Укажите корректный User/Chat ID"
                        return@Button
                    }
                    if (docId == 0L && emoji == null) {
                        errorMsg = "Укажите documentId или эмодзи"
                        return@Button
                    }
                    onSave(
                        ExtraBadgeRecord(
                            id = id,
                            documentId = docId,
                            emoji = emoji,
                            text = labelText.trim().takeIf { it.isNotEmpty() },
                            buttonText = btnText.trim().takeIf { it.isNotEmpty() },
                            buttonUrl = btnUrl.trim().takeIf { it.isNotEmpty() },
                        ),
                    )
                },
            ) {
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
