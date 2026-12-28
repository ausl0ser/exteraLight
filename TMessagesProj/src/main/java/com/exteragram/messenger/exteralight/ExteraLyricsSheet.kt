/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.lyricsOnline as exteraLyricsOnline
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraMetricTextStyles
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.player.TrackQuery
import com.exteragram.messenger.player.lyrics.Lyrics
import com.exteragram.messenger.player.lyrics.LyricsRepository
import kotlinx.coroutines.delay
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import java.lang.ref.WeakReference
import java.util.Locale

class ExteraLyricsSheet(
    private val fragment: BaseFragment,
    private val title: String,
    private val artist: String,
    private val durationMs: Long = 0L,
    private val album: String = "",
    initialPositionMs: Long? = null,
) : ExteraComposeBottomSheet(fragment, needFocus = false) {

    private var isLoading by mutableStateOf(true)
    private var lyricsState by mutableStateOf<Lyrics?>(null)
    private var statusCode by mutableIntStateOf(LyricsRepository.STATUS_OK)
    private var currentPositionMs by mutableLongStateOf(initialPositionMs ?: 0L)
    private var closed = false
    private var requestGeneration = 0

    override fun onStart() {
        super.onStart()
        if (lyricsState == null && isLoading) {
            fetchLyrics()
        }
    }

    override fun onStop() {
        closed = true
        super.onStop()
    }

    private fun fetchLyrics() {
        if (closed || fragment.isFinished) return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            isLoading = false
            lyricsState = null
            statusCode = LyricsRepository.STATUS_NOT_FOUND
            return
        }
        val gen = ++requestGeneration
        isLoading = true
        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt().coerceAtLeast(1) else 0
        val query = TrackQuery(
            artist.trim().ifEmpty { null },
            cleanTitle,
            album.trim().ifEmpty { null },
            durationSec,
        )
        val selfRef = WeakReference(this)
        LyricsRepository.fetch(query) { result, status ->
            AndroidUtilities.runOnUIThread {
                val sheet = selfRef.get() ?: return@runOnUIThread
                if (sheet.closed || sheet.fragment.isFinished || sheet.requestGeneration != gen) {
                    return@runOnUIThread
                }
                sheet.isLoading = false
                sheet.lyricsState = result
                sheet.statusCode = status
            }
        }
    }

    private fun copyLyrics(lyrics: Lyrics) {
        val text = buildString {
            lyrics.lines.forEachIndexed { idx, line ->
                if (idx > 0) append('\n')
                append(line.text)
            }
        }.trim()
        if (text.isEmpty()) return
        AndroidUtilities.addToClipboard(text)
        if (!fragment.isFinished && fragment.fragmentView != null) {
            BulletinFactory.of(fragment).createSimpleBulletin(
                org.telegram.messenger.R.raw.copy,
                "Текст скопирован",
            ).show()
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun SheetContent() {
        val scheme = MaterialTheme.colorScheme
        val bottomInset = LocalExteraSafeInsets.current.bottom
        val lyrics = lyricsState
        val listState = rememberLazyListState()

        LaunchedEffect(lyrics?.synced, lyrics?.timedWords, closed) {
            if (closed || lyrics == null || !lyrics.synced) return@LaunchedEffect
            while (!closed) {
                currentPositionMs = NowPlayingManager.getCurrentPositionMs()
                delay(if (lyrics.timedWords) 120L else 400L)
            }
        }

        val activeIndex = if (lyrics != null && lyrics.synced) {
            lyrics.indexAt(currentPositionMs)
        } else {
            -1
        }

        LaunchedEffect(activeIndex) {
            if (activeIndex >= 0 && lyrics != null && activeIndex < lyrics.lines.size) {
                try {
                    val target = (activeIndex - 2).coerceAtLeast(0)
                    listState.animateScrollToItem(target)
                } catch (_: Throwable) {
                }
            }
        }

        val syncBadgeText = when {
            lyrics == null -> null
            lyrics.instrumental -> "Инструментал"
            lyrics.timedWords -> "Word-Sync"
            lyrics.synced -> "Synced"
            else -> "Plain"
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = bottomInset + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(scheme.outlineVariant.copy(alpha = 0.7f)),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedPolygonShape(MaterialShapes.Square))
                        .background(scheme.primaryContainer),
                ) {
                    Icon(
                        imageVector = ExteraIcons.MusicNote,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "Текст песни" },
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitleParts = buildList {
                        if (artist.isNotBlank()) add(artist)
                        val credit = lyrics?.creditName ?: lyrics?.provider
                        if (!credit.isNullOrBlank()) add(credit)
                    }
                    Text(
                        text = subtitleParts.joinToString(" · ").ifBlank { "Текущий трек" },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (syncBadgeText != null) {
                    ExteraStatusPill(
                        text = syncBadgeText,
                        containerColor = if (lyrics?.timedWords == true) {
                            scheme.primaryContainer
                        } else {
                            scheme.secondaryContainer
                        },
                        contentColor = if (lyrics?.timedWords == true) {
                            scheme.onPrimaryContainer
                        } else {
                            scheme.onSecondaryContainer
                        },
                    )
                }
                IconButton(onClick = { dismiss() }) {
                    Icon(
                        imageVector = ExteraIcons.Close,
                        contentDescription = "Закрыть",
                    )
                }
            }

            if (durationMs > 0L) {
                val progress = (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatDuration(currentPositionMs),
                            style = ExteraMetricTextStyles.metricLabel,
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatDuration(durationMs),
                            style = ExteraMetricTextStyles.metricLabel,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.largeIncreased,
                color = scheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                when {
                    isLoading -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LoadingIndicator(color = scheme.primary)
                                Text(
                                    text = "Поиск текста…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    lyrics == null -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 40.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.Info,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp),
                                )
                                val errorTitle = when {
                                    statusCode == LyricsRepository.STATUS_ERROR -> "Не удалось загрузить текст"
                                    !exteraLyricsOnline -> "Онлайн-тексты выключены"
                                    else -> "Текст не найден"
                                }
                                val errorDesc = when {
                                    statusCode == LyricsRepository.STATUS_ERROR -> "Проверьте соединение или выбранные провайдеры и попробуйте снова."
                                    !exteraLyricsOnline -> "Включите «Онлайн-тексты» на экране «Медиа и статус»."
                                    else -> "Ни один из активных провайдеров не вернул текст для этого трека."
                                }
                                Text(
                                    text = errorTitle,
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    text = errorDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    lyrics.instrumental -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.MusicNote,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(32.dp),
                                )
                                Text(
                                    text = "Инструментальная композиция",
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = scheme.onSurface,
                                )
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            itemsIndexed(
                                items = lyrics.lines,
                                key = { index, line -> "${index}_${line.time}" },
                            ) { index, line ->
                                if (line.isBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                } else {
                                    val isActive = lyrics.synced && index == activeIndex
                                    val isPast = lyrics.synced && activeIndex > index
                                    LyricsLineItem(
                                        line = line,
                                        isActive = isActive,
                                        isPast = isPast,
                                        positionMs = currentPositionMs,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = { fetchLyrics() },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Icon(
                        imageVector = ExteraIcons.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = "Обновить")
                }

                FilledTonalButton(
                    onClick = {
                        if (lyrics != null && !lyrics.instrumental) {
                            copyLyrics(lyrics)
                        }
                    },
                    enabled = lyrics != null && !lyrics.instrumental,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Icon(
                        imageVector = ExteraIcons.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = "Копировать")
                }
            }
        }
    }

    @Composable
    private fun LyricsLineItem(
        line: Lyrics.Line,
        isActive: Boolean,
        isPast: Boolean,
        positionMs: Long,
    ) {
        val scheme = MaterialTheme.colorScheme
        val containerColor = if (isActive) {
            scheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            androidx.compose.ui.graphics.Color.Transparent
        }
        val baseColor = when {
            isActive -> scheme.onPrimaryContainer
            isPast -> scheme.onSurface.copy(alpha = 0.45f)
            else -> scheme.onSurface.copy(alpha = 0.78f)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(containerColor)
                .padding(horizontal = if (isActive) 12.dp else 4.dp, vertical = if (isActive) 8.dp else 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val words = line.words
            if (isActive && words != null && words.isNotEmpty()) {
                val annotated = buildAnnotatedString {
                    append(line.text)
                    val textLen = line.text.length
                    for (word in words) {
                        val start = word.from.coerceIn(0, textLen)
                        val end = word.to.coerceIn(start, textLen)
                        if (end > start) {
                            val reached = positionMs >= word.start
                            addStyle(
                                style = SpanStyle(
                                    color = if (reached) {
                                        scheme.primary
                                    } else {
                                        scheme.onPrimaryContainer.copy(alpha = 0.55f)
                                    },
                                    fontWeight = if (reached) FontWeight.Bold else FontWeight.SemiBold,
                                ),
                                start = start,
                                end = end,
                            )
                        }
                    }
                }
                Text(
                    text = annotated,
                    style = MaterialTheme.typography.titleMedium,
                )
            } else {
                Text(
                    text = line.text,
                    style = if (isActive) {
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.bodyLarge
                    },
                    color = baseColor,
                )
            }

            if (!line.translation.isNullOrBlank()) {
                Text(
                    text = line.translation,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }

    private fun formatDuration(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", min, sec)
    }
}
