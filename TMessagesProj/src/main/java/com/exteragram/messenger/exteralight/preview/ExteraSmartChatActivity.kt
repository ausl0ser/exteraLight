/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import java.lang.ref.WeakReference

class ExteraSmartChatActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "Умный чат и жесты"

    private var uiTick by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        uiTick++
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        DisposableEffect(Unit) {
            val weakSelf = WeakReference(this@ExteraSmartChatActivity)
            val delegate = NotificationCenter.NotificationCenterDelegate { _, _, _ ->
                weakSelf.get()?.let { self ->
                    if (!self.isFinishing && !self.isFinished && self.fragmentView != null) {
                        self.uiTick++
                    }
                }
            }
            val globalNc = NotificationCenter.getGlobalInstance()
            globalNc.addObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
            onDispose {
                globalNc.removeObserver(delegate, ExteraLightStyleConfig.NOTIFICATION_STYLE_CHANGED)
            }
        }

        val tick = uiTick
        val mediaGridPinchEnabled = remember(tick) { ExteraLightStyleConfig.mediaGridPinchEnabled }
        val emojiCols = remember(tick) { ExteraLightStyleConfig.emojiColumnsOverride }
        val stickersCols = remember(tick) { ExteraLightStyleConfig.stickersColumnsOverride }
        val hasGridOverrides = emojiCols > 0 || stickersCols > 0
        val inlineHighlightsEnabled = remember(tick) { ExteraLightStyleConfig.inlineHighlightsEnabled }
        val inlineCalculatorEnabled = remember(tick) { ExteraLightStyleConfig.inlineCalculatorEnabled }
        val nativeDocViewerEnabled = remember(tick) { ExteraLightStyleConfig.nativeDocumentViewerEnabled }

        val pinchSubtitle = if (hasGridOverrides) {
            val emojiPart = if (emojiCols > 0) "Эмодзи: $emojiCols" else "Эмодзи: авто"
            val stickerPart = if (stickersCols > 0) "Стикеры: $stickersCols" else "Стикеры: авто"
            "$emojiPart · $stickerPart"
        } else {
            "Масштабирование числа колонок двумя пальцами"
        }

        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val surfaceTokens = androidx.compose.material3.MaterialTheme.exteraSurface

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
                            text = "Умный чат и жесты",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = "Щипок сетки, конвертер, калькулятор и документы",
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
                item(key = "media_grid_pinch") {
                    ExteraFeaturePreviewCard(
                        title = "Щипок сетки эмодзи и стикеров",
                        subtitle = pinchSubtitle,
                        icon = ExteraIcons.PhotoLibrary,
                        checked = mediaGridPinchEnabled,
                        onCheckedChange = { enabled ->
                            ExteraLightStyleConfig.mediaGridPinchEnabled = enabled
                            uiTick++
                        },
                        footerContent = if (hasGridOverrides) {
                            {
                                FilledTonalButton(
                                    onClick = {
                                        ExteraLightStyleConfig.emojiColumnsOverride = 0
                                        ExteraLightStyleConfig.stickersColumnsOverride = 0
                                        uiTick++
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        imageVector = ExteraIcons.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Сбросить сетку на авто",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        previewContent = {
                            MediaGridPinchPreview(enabled = mediaGridPinchEnabled)
                        },
                    )
                }

                item(key = "inline_highlights") {
                    ExteraFeaturePreviewCard(
                        title = "Конвертер в чатах",
                        subtitle = "Подсветка валют, единиц измерения и часовых поясов в сообщениях",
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
                }

                item(key = "inline_calculator") {
                    ExteraFeaturePreviewCard(
                        title = "Калькулятор по = в поле ввода",
                        subtitle = "Быстрый расчёт выражений и перевод единиц прямо при вводе",
                        icon = ExteraIcons.AutoAwesome,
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

                item(key = "native_document_viewer") {
                    ExteraFeaturePreviewCard(
                        title = "Нативный просмотрщик документов",
                        subtitle = "Встроенное чтение TXT, логов, JSON, XML и кода в стиле Material 3",
                        icon = ExteraIcons.Description,
                        checked = nativeDocViewerEnabled,
                        onCheckedChange = { enabled ->
                            ExteraLightStyleConfig.nativeDocumentViewerEnabled = enabled
                            uiTick++
                        },
                        previewContent = {
                            DocumentViewerPreview(enabled = nativeDocViewerEnabled)
                        },
                    )
                }
            }
        }
    }
}
