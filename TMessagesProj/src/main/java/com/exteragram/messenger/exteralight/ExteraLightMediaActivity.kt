/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.exteragram.messenger.lyricsOnline as exteraLyricsOnline
import com.exteragram.messenger.lyricsProviders as exteraLyricsProviders
import com.exteragram.messenger.recognitionProvider as exteraRecognitionProvider
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRadioRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSwitchRow
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import com.exteragram.messenger.exteralight.preview.ExteraFeaturePreviewCard
import com.exteragram.messenger.exteralight.preview.WavyAudioPreview
import com.exteragram.messenger.player.lyrics.LyricsProvider
import com.exteragram.messenger.speech.AndroidSpeechRecognizerProvider
import com.exteragram.messenger.speech.VoiceRecognitionController
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment
import java.lang.ref.WeakReference

class ExteraLightMediaActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "Медиа и статус"

    private var uiTick by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        uiTick++
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        val ctx = LocalContext.current
        val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
        var showMediaAccessDialog by remember { mutableStateOf(false) }

        DisposableEffect(Unit) {
            val weakSelf = WeakReference(this@ExteraLightMediaActivity)
            val nc = NotificationCenter.getGlobalInstance()
            val delegate = NotificationCenter.NotificationCenterDelegate { _, _, _ ->
                weakSelf.get()?.let { self ->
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
        val mediaGranted = remember(tick) { NowPlayingManager.isNotificationAccessGranted(ctx) }
        val curTrack = remember(tick, mediaGranted) {
            if (mediaGranted) NowPlayingManager.getCurrentTrack(includeArtwork = false) else null
        }
        val wavySeekbar = remember(tick) { ExteraLightStyleConfig.wavySeekbarEnabled }
        val syncBio = remember(tick) { NowPlayingManager.syncBioEnabled }
        val lyricsOnline = remember(tick) { exteraLyricsOnline }
        val enabledProviders = remember(tick) { exteraLyricsProviders }
        val recognitionProvider = remember(tick) { exteraRecognitionProvider }
        val onDeviceSttAvailable = remember(tick) { AndroidSpeechRecognizerProvider.isAvailable(ctx) }
        val sttStatusText = remember(onDeviceSttAvailable) {
            when {
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> "Нужен Android 13+"
                onDeviceSttAvailable -> "On-device доступен"
                else -> "On-device недоступен"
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
                            text = "Медиа и статус",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = "Плеер и отображение текущего трека",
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
                item(key = "now_playing_card") {
                    NowPlayingStatusCard(
                        mediaGranted = mediaGranted,
                        track = curTrack,
                        onRequestAccess = { showMediaAccessDialog = true },
                    )
                }

                item(key = "wavy_audio_preview") {
                    ExteraFeaturePreviewCard(
                        title = "Волна аудио",
                        subtitle = "Анимированная волна для плееров и ГС",
                        icon = ExteraIcons.GraphicEq,
                        checked = wavySeekbar,
                        onCheckedChange = {
                            ExteraLightStyleConfig.wavySeekbarEnabled = it
                            uiTick++
                        },
                    ) {
                        WavyAudioPreview(
                            wavyEnabled = wavySeekbar,
                            isActive = isResumed,
                            defaultPlaying = false,
                        )
                    }
                }

                item(key = "media_settings_section") {
                    ExteraSegmentedSection(title = "Статус профиля") {
                        ExteraSegmentedSwitchRow(
                            title = "Трек в «О себе»",
                            subtitle = if (mediaGranted) {
                                "Автоматически подставляет текущий трек в описание профиля, при отключении возвращает исходный текст"
                            } else {
                                "Требуется доступ к MediaSession для чтения названия трека"
                            },
                            icon = ExteraIcons.MusicNote,
                            checked = syncBio,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable && !NowPlayingManager.isNotificationAccessGranted(ctx)) {
                                    showMediaAccessDialog = true
                                } else {
                                    NowPlayingManager.syncBioEnabled = wantEnable
                                    uiTick++
                                }
                            },
                            index = 0,
                            count = 1,
                        )
                    }
                }

                item(key = "lyrics_section") {
                    val allProvidersCount = LyricsProvider.values().size
                    val activeProvidersCount = LyricsProvider.values().count { enabledProviders.contains(it.id) }
                    ExteraSegmentedSection(title = "Тексты песен (Word-Sync)") {
                        ExteraSegmentedSwitchRow(
                            title = "Онлайн-тексты",
                            subtitle = "Поиск синхронизированных и пословных текстов через выбранные источники",
                            icon = ExteraIcons.CloudSync,
                            checked = lyricsOnline,
                            onCheckedChange = {
                                exteraLyricsOnline = it
                                uiTick++
                            },
                            index = 0,
                            count = 3,
                        )
                        ExteraSegmentedRow(
                            title = "Активные провайдеры",
                            subtitle = "Источники текста и таймингов слов",
                            icon = ExteraIcons.Settings,
                            trailingText = "$activeProvidersCount/$allProvidersCount",
                            trailingAccent = activeProvidersCount > 0,
                            showChevron = true,
                            onClick = {
                                showSheet(
                                    LyricsProvidersSheet(this@ExteraLightMediaActivity) {
                                        uiTick++
                                    },
                                )
                            },
                            index = 1,
                            count = 3,
                        )
                        ExteraSegmentedRow(
                            title = "Текст текущего трека",
                            subtitle = if (curTrack != null) {
                                curTrack.formattedText()
                            } else if (mediaGranted) {
                                "Запустите трек в плеере для просмотра текста"
                            } else {
                                "Нужен доступ к медиасессии"
                            },
                            icon = ExteraIcons.MusicNote,
                            showChevron = true,
                            onClick = {
                                if (!NowPlayingManager.isNotificationAccessGranted(ctx)) {
                                    showMediaAccessDialog = true
                                } else {
                                    val live = NowPlayingManager.getCurrentTrack(includeArtwork = false)
                                    if (live == null) {
                                        showInfoBulletin("Сейчас нет активного трека")
                                    } else {
                                        showSheet(
                                            ExteraLyricsSheet(
                                                fragment = this@ExteraLightMediaActivity,
                                                title = live.title,
                                                artist = live.artist,
                                                durationMs = live.durationMs,
                                                album = live.album,
                                                initialPositionMs = live.positionMs,
                                            ),
                                        )
                                    }
                                }
                            },
                            index = 2,
                            count = 3,
                        )
                    }
                }

                item(key = "speech_recognition_section") {
                    ExteraSegmentedSection(title = "Распознавание речи") {
                        ExteraSegmentedRadioRow(
                            title = "Auto",
                            subtitle = "Android STT на API 33+ с переходом на Vosk · $sttStatusText",
                            icon = ExteraIcons.AutoMode,
                            selected = recognitionProvider == VoiceRecognitionController.PROVIDER_AUTO,
                            onClick = {
                                exteraRecognitionProvider = VoiceRecognitionController.PROVIDER_AUTO
                                uiTick++
                            },
                            index = 0,
                            count = 3,
                        )
                        ExteraSegmentedRadioRow(
                            title = "Android STT",
                            subtitle = "Системный движок без Premium и загрузки моделей · $sttStatusText",
                            icon = ExteraIcons.GraphicEq,
                            selected = recognitionProvider == VoiceRecognitionController.PROVIDER_ANDROID_STT,
                            onClick = {
                                exteraRecognitionProvider = VoiceRecognitionController.PROVIDER_ANDROID_STT
                                uiTick++
                            },
                            index = 1,
                            count = 3,
                        )
                        ExteraSegmentedRadioRow(
                            title = "Vosk",
                            subtitle = "Офлайн-модели Vosk (управляются в настройках чатов)",
                            icon = ExteraIcons.Settings,
                            selected = recognitionProvider == VoiceRecognitionController.PROVIDER_VOSK,
                            onClick = {
                                exteraRecognitionProvider = VoiceRecognitionController.PROVIDER_VOSK
                                uiTick++
                            },
                            index = 2,
                            count = 3,
                        )
                    }
                }
            }
        }

        if (showMediaAccessDialog) {
            AlertDialog(
                onDismissRequest = { showMediaAccessDialog = false },
                icon = {
                    Icon(
                        imageVector = ExteraIcons.Info,
                        contentDescription = null,
                    )
                },
                title = {
                    Text(text = "Нужен доступ к медиасессии")
                },
                text = {
                    Text(
                        text = "Доступ используется только для чтения названия текущего трека через MediaSession; чужие уведомления не читаются.",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showMediaAccessDialog = false
                            NowPlayingManager.openNotificationAccessSettings(ctx)
                        },
                    ) {
                        Text(text = "Открыть настройки")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showMediaAccessDialog = false }) {
                        Text(text = "Отмена")
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NowPlayingStatusCard(
    mediaGranted: Boolean,
    track: NowPlayingTrack?,
    onRequestAccess: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val hasTrack = mediaGranted && track != null
    val iconContainer = when {
        hasTrack && track.isPlaying -> scheme.primaryContainer
        hasTrack -> scheme.secondaryContainer
        mediaGranted -> scheme.surfaceContainerHighest
        else -> scheme.tertiaryContainer
    }
    val iconTint = when {
        hasTrack && track.isPlaying -> scheme.onPrimaryContainer
        hasTrack -> scheme.onSecondaryContainer
        mediaGranted -> scheme.onSurfaceVariant
        else -> scheme.onTertiaryContainer
    }

    val cardContent: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedPolygonShape(MaterialShapes.Square))
                    .background(iconContainer),
            ) {
                Icon(
                    imageVector = if (mediaGranted) ExteraIcons.MusicNote else ExteraIcons.Info,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = when {
                            hasTrack -> track.title.ifBlank { track.artist }
                            mediaGranted -> "Сейчас ничего не играет"
                            else -> "Нужен доступ к медиасессии"
                        },
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasTrack) {
                        ExteraStatusPill(
                            text = if (track.isPlaying) "Играет" else "Пауза",
                            containerColor = if (track.isPlaying) scheme.primaryContainer else scheme.secondaryContainer,
                            contentColor = if (track.isPlaying) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                        )
                    } else if (!mediaGranted) {
                        ExteraStatusPill(
                            text = "Нет доступа",
                            containerColor = scheme.tertiaryContainer,
                            contentColor = scheme.onTertiaryContainer,
                        )
                    }
                }
                Text(
                    text = when {
                        hasTrack -> track.artist.ifBlank { "Активный медиаплеер" }
                        mediaGranted -> "Запустите любой плеер, чтобы увидеть текущий трек"
                        else -> "Доступ используется только для чтения названия трека через MediaSession; чужие уведомления не читаются."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = if (mediaGranted) 2 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (!mediaGranted) {
        Surface(
            onClick = onRequestAccess,
            shape = MaterialTheme.shapes.largeIncreased,
            color = MaterialTheme.exteraSurface.cardContainer,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
            content = cardContent,
        )
    } else {
        Surface(
            shape = MaterialTheme.shapes.largeIncreased,
            color = MaterialTheme.exteraSurface.cardContainer,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
            content = cardContent,
        )
    }
}

private class LyricsProvidersSheet(
    private val fragment: BaseFragment,
    private val onChanged: () -> Unit,
) : ExteraComposeBottomSheet(fragment, needFocus = false) {

    private var selectedIds by mutableStateOf(exteraLyricsProviders.toSet())

    private fun toggleProvider(provider: LyricsProvider) {
        val next = selectedIds.toMutableSet()
        if (next.contains(provider.id)) {
            if (next.size <= 1) return
            next.remove(provider.id)
        } else {
            next.add(provider.id)
        }
        selectedIds = next
        exteraLyricsProviders = next
        onChanged()
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun SheetContent() {
        val scheme = MaterialTheme.colorScheme
        val bottomInset = LocalExteraSafeInsets.current.bottom
        val providers = remember { LyricsProvider.values().toList() }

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
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Провайдеры текстов",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "Должен быть включён хотя бы один источник",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { dismiss() }) {
                    Icon(
                        imageVector = ExteraIcons.Close,
                        contentDescription = "Закрыть",
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                providers.forEachIndexed { index, provider ->
                    val checked = selectedIds.contains(provider.id)
                    SegmentedListItem(
                        checked = checked,
                        onCheckedChange = { toggleProvider(provider) },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = providers.size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = if (checked) {
                                scheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.exteraSurface.cardContainer
                            },
                        ),
                        trailingContent = {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                            )
                        },
                        supportingContent = {
                            Text(
                                text = provider.id,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = provider.title,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
