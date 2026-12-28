/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.exteraStatus
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.R
import java.lang.ref.WeakReference
import java.util.Locale

class ExteraFontsActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "Каталог шрифтов"

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        var uiTick by remember { mutableIntStateOf(0) }
        var cyrillicOnly by rememberSaveable { mutableStateOf(false) }
        var searchExpanded by rememberSaveable { mutableStateOf(false) }
        var searchQuery by rememberSaveable { mutableStateOf("") }
        var showClearDialog by rememberSaveable { mutableStateOf(false) }

        val fragRef = remember(this) { WeakReference(this) }
        DisposableEffect(Unit) {
            val listener = object : ExteraFontManager.Listener {
                override fun onFontsStateChanged() {
                    AndroidUtilities.runOnUIThread {
                        val f = fragRef.get() ?: return@runOnUIThread
                        if (!f.isFinished && f.fragmentView != null) {
                            uiTick++
                        }
                    }
                }
            }
            ExteraFontManager.addListener(listener)
            onDispose { ExteraFontManager.removeListener(listener) }
        }

        @Suppress("UNUSED_VARIABLE")
        val tick = uiTick
        val activeFontId = ExteraFontManager.getActiveFontId()
        val catalog = remember { ExteraFontManager.getCatalog() }
        val filteredFonts = remember(catalog, cyrillicOnly, searchQuery) {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            catalog.filter { entry ->
                if (cyrillicOnly && !entry.supportsCyrillic) return@filter false
                if (q.isNotEmpty()) {
                    entry.displayName.lowercase(Locale.ROOT).contains(q) ||
                        entry.category.lowercase(Locale.ROOT).contains(q) ||
                        entry.sampleNote.lowercase(Locale.ROOT).contains(q)
                } else {
                    true
                }
            }
        }

        val activeEntry = remember(activeFontId, catalog) {
            catalog.firstOrNull { it.id == activeFontId }
        }
        val activeFontFamily = remember(activeFontId, tick) {
            if (activeFontId.isEmpty()) {
                FontFamily.Default
            } else {
                ExteraFontManager.getPreviewTypeface(activeFontId)?.let { FontFamily(it) } ?: FontFamily.Default
            }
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
                            text = "Каталог шрифтов",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = activeEntry?.let { "Активен: ${it.displayName}" } ?: "Системный шрифт",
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
                        IconButton(
                            onClick = {
                                searchExpanded = !searchExpanded
                                if (!searchExpanded) searchQuery = ""
                            },
                        ) {
                            Icon(
                                imageVector = if (searchExpanded) ExteraIcons.Close else ExteraIcons.Search,
                                contentDescription = "Поиск",
                            )
                        }
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(
                                imageVector = ExteraIcons.Delete,
                                contentDescription = "Очистить кэш шрифтов",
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
            ) {
                AnimatedVisibility(
                    visible = searchExpanded,
                    enter = expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()) +
                        fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                    exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) +
                        fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text("Поиск по названию или категории") },
                        leadingIcon = {
                            Icon(
                                imageVector = ExteraIcons.Search,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = ExteraIcons.Close,
                                        contentDescription = "Очистить",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else null,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                val contentPad = rememberExteraContentPadding(
                    extraTop = 8.dp,
                    extraBottom = 24.dp,
                    horizontal = 16.dp,
                )

                LazyColumn(
                    contentPadding = contentPad,
                    verticalArrangement = Arrangement.Top,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "preview") {
                        FontLivePreviewCard(
                            fontTitle = activeEntry?.displayName ?: "Системный / стандартный",
                            fontFamily = activeFontFamily,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }

                    item(key = "system_row") {
                        SystemFontResetRow(
                            selected = activeFontId.isEmpty(),
                            onClick = {
                                if (activeFontId.isNotEmpty()) {
                                    ExteraFontManager.resetToSystem(parentLayout)
                                    showSuccessBulletin("Возвращён системный шрифт")
                                }
                            },
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }

                    item(key = "filters") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Google Fonts · ${filteredFonts.size}",
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = scheme.primary,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                            FilterChip(
                                selected = cyrillicOnly,
                                onClick = { cyrillicOnly = !cyrillicOnly },
                                label = { Text("С кириллицей", maxLines = 1) },
                                leadingIcon = if (cyrillicOnly) {
                                    {
                                        Icon(
                                            imageVector = ExteraIcons.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    }
                                } else null,
                            )
                        }
                    }

                    if (filteredFonts.isEmpty()) {
                        item(key = "empty") {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = surfaceTokens.cardContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Ничего не найдено",
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        color = scheme.onSurface,
                                    )
                                    Text(
                                        text = "Попробуйте изменить запрос или снять фильтр «С кириллицей».",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = filteredFonts,
                            key = { _, item -> item.id },
                        ) { index, entry ->
                            val downloaded = ExteraFontManager.isDownloaded(entry.id)
                            val downloading = ExteraFontManager.isDownloading(entry.id)
                            val progress = ExteraFontManager.getDownloadProgress(entry.id)
                            val isActive = activeFontId == entry.id
                            val sizeBytes = if (downloaded) ExteraFontManager.getDownloadedSizeBytes(entry.id) else 0L
                            val entryPreviewFamily = remember(entry.id, downloaded, tick) {
                                if (downloaded) {
                                    ExteraFontManager.getPreviewTypeface(entry.id)?.let { FontFamily(it) }
                                } else {
                                    null
                                }
                            }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                FontCatalogItemRow(
                                    entry = entry,
                                    index = index,
                                    count = filteredFonts.size,
                                    isActive = isActive,
                                    isDownloaded = downloaded,
                                    isDownloading = downloading,
                                    progress = progress,
                                    sizeBytes = sizeBytes,
                                    previewFontFamily = entryPreviewFamily,
                                    onSelect = {
                                        if (downloaded) {
                                            if (!isActive) {
                                                val ok = ExteraFontManager.applyFont(entry.id, parentLayout)
                                                if (ok) {
                                                    showSuccessBulletin("Шрифт ${entry.displayName} применён")
                                                } else {
                                                    showErrorBulletin("Не удалось применить ${entry.displayName}")
                                                }
                                            }
                                        } else if (!downloading) {
                                            startDownload(entry)
                                        }
                                    },
                                    onDownload = { startDownload(entry) },
                                    onDelete = {
                                        ExteraFontManager.deleteFont(entry.id, parentLayout)
                                        showInfoBulletin("Шрифт ${entry.displayName} удалён")
                                    },
                                )
                                if (index < filteredFonts.lastIndex) {
                                    Spacer(modifier = Modifier.height(ListItemDefaults.SegmentedGap))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showClearDialog) {
            AlertDialog(
                onDismissRequest = { showClearDialog = false },
                title = { Text("Очистить кэш шрифтов?") },
                text = { Text("Все загруженные файлы шрифтов будут удалены с устройства, а оформление вернётся к системному шрифту.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showClearDialog = false
                            ExteraFontManager.clearCache(parentLayout)
                            showInfoBulletin("Кэш шрифтов очищен")
                        },
                    ) {
                        Text("Очистить", color = scheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearDialog = false }) {
                        Text("Отмена")
                    }
                },
            )
        }
    }

    private fun startDownload(entry: ExteraFontEntry) {
        val fragRef = WeakReference(this)
        ExteraFontManager.downloadFont(
            id = entry.id,
            onProgress = null,
            onDone = { result ->
                val f = fragRef.get() ?: return@downloadFont
                if (f.isFinished || f.fragmentView == null) return@downloadFont
                result.onSuccess {
                    f.showSuccessBulletin("Шрифт ${entry.displayName} загружен")
                }.onFailure { err ->
                    val reason = err.message ?: "Ошибка сети"
                    f.showErrorBulletin("Не удалось загрузить ${entry.displayName}: $reason")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FontLivePreviewCard(
    fontTitle: String,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val surfaceTokens = MaterialTheme.exteraSurface

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = surfaceTokens.cardContainer,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.32f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Предпросмотр",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                )
                ExteraStatusPill(
                    text = fontTitle,
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                )
            }

            Surface(
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(0.88f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = "Привет, а ты какой шрифт выбрал?",
                        fontFamily = fontFamily,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = scheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Съешь же ещё этих мягких французских булок, да выпей чаю • 0123456789",
                        fontFamily = fontFamily,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Surface(
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp),
                    color = scheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(0.76f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Google Sans One love!",
                            fontFamily = fontFamily,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "12:48",
                            fontFamily = fontFamily,
                            fontSize = 11.sp,
                            color = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SystemFontResetRow(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val surfaceTokens = MaterialTheme.exteraSurface

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) scheme.primaryContainer.copy(alpha = 0.55f) else surfaceTokens.cardContainer,
        border = if (selected) BorderStroke(1.dp, scheme.primary.copy(alpha = 0.45f)) else null,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (selected) scheme.primary else scheme.surfaceContainerHighest),
            ) {
                Icon(
                    imageVector = if (selected) ExteraIcons.Check else ExteraIcons.Refresh,
                    contentDescription = null,
                    tint = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Системный / стандартный",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Вернуться к шрифту устройства или exteraGram",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            if (selected) {
                ExteraStatusPill(
                    text = "Активен",
                    containerColor = MaterialTheme.exteraStatus.goodContainer,
                    contentColor = MaterialTheme.exteraStatus.onGoodContainer,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FontCatalogItemRow(
    entry: ExteraFontEntry,
    index: Int,
    count: Int,
    isActive: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    progress: Float,
    sizeBytes: Long,
    previewFontFamily: FontFamily?,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val surfaceTokens = MaterialTheme.exteraSurface
    val statusColors = MaterialTheme.exteraStatus
    val rowShape = ListItemDefaults.segmentedShapes(index = index, count = count).shape

    Surface(
        shape = rowShape,
        color = if (isActive) scheme.primaryContainer.copy(alpha = 0.45f) else surfaceTokens.cardContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .clickable(enabled = !isDownloading, onClick = onSelect),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = entry.displayName,
                            fontFamily = previewFontFamily ?: FontFamily.Default,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (entry.supportsCyrillic) {
                            ExteraStatusPill(
                                text = "RU",
                                containerColor = scheme.secondaryContainer,
                                contentColor = scheme.onSecondaryContainer,
                            )
                        }
                    }

                    Text(
                        text = buildString {
                            append(entry.category)
                            append(" · ")
                            append(entry.sampleNote)
                        },
                        fontFamily = previewFontFamily ?: FontFamily.Default,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        when {
                            isActive -> {
                                ExteraStatusPill(
                                    text = "Активен",
                                    containerColor = statusColors.goodContainer,
                                    contentColor = statusColors.onGoodContainer,
                                )
                            }
                            isDownloaded -> {
                                ExteraStatusPill(
                                    text = "Установлен",
                                    containerColor = scheme.primaryContainer,
                                    contentColor = scheme.onPrimaryContainer,
                                )
                            }
                            isDownloading -> {
                                ExteraStatusPill(
                                    text = "${(progress * 100).toInt()}%",
                                    containerColor = scheme.secondaryContainer,
                                    contentColor = scheme.onSecondaryContainer,
                                )
                            }
                        }
                        if (sizeBytes > 0L) {
                            Text(
                                text = formatFontSize(sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                when {
                    isDownloading -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = ExteraIcons.CloudDownload,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    isDownloaded -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (isActive) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(scheme.primary),
                                ) {
                                    Icon(
                                        imageVector = ExteraIcons.Check,
                                        contentDescription = "Активен",
                                        tint = scheme.onPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.Delete,
                                    contentDescription = "Удалить",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    else -> {
                        FilledTonalIconButton(
                            onClick = onDownload,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = scheme.secondaryContainer,
                                contentColor = scheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = ExteraIcons.CloudDownload,
                                contentDescription = "Скачать ${entry.displayName}",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (isDownloading) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    drawStopIndicator = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}

private fun formatFontSize(bytes: Long): String {
    return if (bytes >= 1024 * 1024) {
        String.format(Locale.US, "%.1f МБ", bytes / (1024f * 1024f))
    } else {
        "${(bytes / 1024L).coerceAtLeast(1L)} КБ"
    }
}
