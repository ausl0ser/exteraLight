/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exterabox

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exteragram.messenger.exteralight.NativeExitCollector
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraExpandableToggleGrid
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRadioRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedRow
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSwitchRow
import com.exteragram.messenger.exteralight.compose.ExteraToggleChipSpec
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicInteger

class ExteraBoxSettingsActivity : ExteraComposeFragment() {

    override val fallbackTitle: String = "Настройки Monarch"
    private val controller = ExteraBoxController.getInstance()

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        var uiTick by remember { mutableIntStateOf(0) }
        var showIntervalDialog by remember { mutableStateOf(false) }

        DisposableEffect(Unit) {
            val weakSelf = WeakReference(this@ExteraBoxSettingsActivity)
            val listener = object : ExteraBoxController.StateListener {
                override fun onExteraBoxStateChanged() {
                    AndroidUtilities.runOnUIThread {
                        if (weakSelf.get()?.isAliveForUi() == true) {
                            uiTick++
                        }
                    }
                }
            }
            controller.addListener(listener)
            onDispose { controller.removeListener(listener) }
        }

        @Suppress("UNUSED_VARIABLE")
        val tick = uiTick
        val state = controller.getStateSnapshot()
        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val surfaceTokens = MaterialTheme.exteraSurface
        val scheme = MaterialTheme.colorScheme
        val pauseReasonLabel = controller.getPauseReasonLabel()
        val conditionMask = state.disableConditionMask and ProxyDisableCondition.MASK_ALL
        val conditionLabel = ProxyDisableCondition.formatMask(conditionMask)
        val tgwsCount = state.tgwsCustomRelays.size
        val tgwsTrailing = when {
            tgwsCount > 0 -> "Свои: $tgwsCount"
            state.tgwsDisableBuiltinRelays -> "Пул выкл."
            else -> state.tgwsRoute
        }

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
                            text = "Настройки Monarch",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            text = "Подписки, маршрутизация и диагностика",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { navigateBack() }) {
                            Icon(
                                imageVector = ExteraIcons.ArrowBack,
                                contentDescription = getString(R.string.Back),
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
                item(key = "auto_update") {
                    val interval = state.autoUpdateSubsIntervalHours
                    val intervalLabel = if (interval > 0) "$interval ч" else "Выкл"
                    ExteraSegmentedSection(title = "Автообновление подписок") {
                        ExteraSegmentedRow(
                            title = "Интервал",
                            icon = ExteraIcons.Schedule,
                            trailingText = intervalLabel,
                            trailingAccent = interval > 0,
                            showChevron = true,
                            index = 0,
                            count = 3,
                            onClick = { showIntervalDialog = true },
                        )
                        ExteraSegmentedSwitchRow(
                            title = "При запуске",
                            icon = ExteraIcons.Sync,
                            checked = state.autoUpdateSubsOnStartup,
                            onCheckedChange = {
                                controller.setAutoUpdateSubsOnStartup(it)
                                uiTick++
                            },
                            index = 1,
                            count = 3,
                        )
                        ExteraSegmentedRow(
                            title = "Обновить все",
                            icon = ExteraIcons.CloudSync,
                            trailingText = "${state.subscriptions.size} шт.",
                            index = 2,
                            count = 3,
                            onClick = { refreshAllSubscriptionsNow(state.subscriptions) },
                        )
                    }
                }

                item(key = "network_calls") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Сеть и звонки",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        ExteraSegmentedSection {
                            ExteraSegmentedRow(
                                title = "Условия автопаузы",
                                subtitle = if (pauseReasonLabel != null) {
                                    "Сейчас на паузе: $pauseReasonLabel"
                                } else {
                                    "Автоматически приостанавливает Monarch в выбранных сетях"
                                },
                                icon = ExteraIcons.Pause,
                                trailingText = conditionLabel,
                                trailingAccent = pauseReasonLabel != null || conditionMask != 0,
                                showChevron = true,
                                index = 0,
                                count = 1,
                                onClick = { showAutoPauseSheet(onChanged = { uiTick++ }) },
                            )
                        }
                        ExteraExpandableToggleGrid(
                            items = listOf(
                                ExteraToggleChipSpec(
                                    id = "calls",
                                    icon = ExteraIcons.Call,
                                    label = "Звонки",
                                    checked = state.proxyCalls,
                                    info = "Направляет голосовые и видеозвонки Telegram через выбранный сервер прокси для обхода блокировок звонков",
                                    onClick = {
                                        controller.setProxyCalls(!controller.isProxyCalls())
                                        uiTick++
                                    },
                                ),
                                ExteraToggleChipSpec(
                                    id = "plugins",
                                    icon = ExteraIcons.Extension,
                                    label = "Плагины",
                                    checked = state.routePlugins,
                                    info = "Направляет сетевые запросы плагинов Python через активный прокси",
                                    onClick = {
                                        controller.setRoutePlugins(!controller.isRoutePlugins())
                                        uiTick++
                                    },
                                ),
                                ExteraToggleChipSpec(
                                    id = "failover",
                                    icon = ExteraIcons.AutoMode,
                                    label = "Автосмена",
                                    checked = state.autoFailover,
                                    info = "Автоматически ищет и переключается на самый быстрый рабочий сервер, если текущий перестал отвечать.",
                                    onClick = {
                                        controller.setAutoFailover(!controller.isAutoFailover())
                                        uiTick++
                                    },
                                ),
                            ),
                        )
                    }
                }

                item(key = "tools") {
                    ExteraSegmentedSection(title = "Инструменты") {
                        ExteraSegmentedRow(
                            title = "Диагностика DC и IP",
                            icon = ExteraIcons.QueryStats,
                            showChevron = true,
                            index = 0,
                            count = 4,
                            onClick = {
                                ServersPreferencesActivity.showDcDiagnosticsDialog(
                                    this@ExteraBoxSettingsActivity,
                                    controller,
                                    resourceProvider,
                                )
                            },
                        )
                        ExteraSegmentedRow(
                            title = "HWID и клиент",
                            icon = ExteraIcons.Devices,
                            showChevron = true,
                            index = 1,
                            count = 4,
                            onClick = {
                                ExteraBoxSpoofDialogs.showGlobalSpoofDialog(
                                    this@ExteraBoxSettingsActivity,
                                    controller,
                                    resourceProvider,
                                )
                            },
                        )
                        ExteraSegmentedRow(
                            title = "Ретранслятор TGWS",
                            subtitle = "Кастомные домены, ws_route и fallback для встроенного TGWS",
                            icon = ExteraIcons.Link,
                            trailingText = tgwsTrailing,
                            trailingAccent = tgwsCount > 0,
                            showChevron = true,
                            index = 2,
                            count = 4,
                            onClick = { showTgwsSettingsSheet(onSaved = { uiTick++ }) },
                        )
                        ExteraSegmentedRow(
                            title = "Диагностика вылетов (Native/ANR)",
                            subtitle = "Последний отчёт NativeExitCollector и логи ядра",
                            icon = ExteraIcons.BugReport,
                            showChevron = true,
                            index = 3,
                            count = 4,
                            onClick = { showExitDiagnosticsSheet() },
                        )
                    }
                }
            }
        }

        if (showIntervalDialog) {
            IntervalPickerDialog(
                currentHours = state.autoUpdateSubsIntervalHours,
                onDismiss = { showIntervalDialog = false },
                onSelect = { hours ->
                    controller.setAutoUpdateSubsIntervalHours(hours)
                    uiTick++
                    showIntervalDialog = false
                },
            )
        }
    }

    private fun showAutoPauseSheet(onChanged: () -> Unit) {
        if (!isAliveForUi()) return
        val initialMask = controller.getDisableConditionMask() and ProxyDisableCondition.MASK_ALL
        val weakSelf = WeakReference(this)

        showDialog(object : ExteraComposeBottomSheet(this, needFocus = false) {
            @OptIn(ExperimentalMaterial3ExpressiveApi::class)
            @Composable
            override fun SheetContent() {
                var mask by remember { mutableIntStateOf(initialMask) }
                val scheme = MaterialTheme.colorScheme
                val bottomInset = LocalExteraSafeInsets.current.bottom

                fun toggleFlag(flag: Int, enabled: Boolean) {
                    val next = if (enabled) mask or flag else mask and flag.inv()
                    mask = next and ProxyDisableCondition.MASK_ALL
                    controller.setDisableConditionMask(mask)
                    AndroidUtilities.runOnUIThread {
                        if (weakSelf.get()?.isAliveForUi() == true) {
                            onChanged()
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp + bottomInset),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SheetHandle()
                    SheetHeader(
                        icon = ExteraIcons.Pause,
                        title = "Условия автопаузы",
                        subtitle = "Выберите сети, в которых Monarch будет приостанавливаться",
                    )

                    ExteraSegmentedSection {
                        ExteraSegmentedSwitchRow(
                            title = "Системный VPN",
                            subtitle = "Пауза при активном внешнем VPN (кроме split-tunnel исключений)",
                            icon = ExteraIcons.Security,
                            checked = (mask and ProxyDisableCondition.FLAG_VPN) != 0,
                            onCheckedChange = { toggleFlag(ProxyDisableCondition.FLAG_VPN, it) },
                            index = 0,
                            count = 3,
                        )
                        ExteraSegmentedSwitchRow(
                            title = "Wi-Fi",
                            subtitle = "Пауза при подключении к Wi-Fi без внешнего VPN",
                            icon = ExteraIcons.Public,
                            checked = (mask and ProxyDisableCondition.FLAG_WIFI) != 0,
                            onCheckedChange = { toggleFlag(ProxyDisableCondition.FLAG_WIFI, it) },
                            index = 1,
                            count = 3,
                        )
                        ExteraSegmentedSwitchRow(
                            title = "Мобильная сеть",
                            subtitle = "Пауза в сотовой сети (LTE/5G) без внешнего VPN",
                            icon = ExteraIcons.Speed,
                            checked = (mask and ProxyDisableCondition.FLAG_MOBILE) != 0,
                            onCheckedChange = { toggleFlag(ProxyDisableCondition.FLAG_MOBILE, it) },
                            index = 2,
                            count = 3,
                        )
                    }

                    Text(
                        text = "Активно: ${ProxyDisableCondition.formatMask(mask)}. При снятии паузы сохранённый прокси или Monarch переключатся автоматически.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(onClick = { dismiss() }) {
                            Text("Готово")
                        }
                    }
                }
            }
        })
    }

    private fun showTgwsSettingsSheet(onSaved: () -> Unit) {
        if (!isAliveForUi()) return
        val snapshot = controller.getStateSnapshot()
        val weakSelf = WeakReference(this)

        showDialog(object : ExteraComposeBottomSheet(this, needFocus = true) {
            @OptIn(ExperimentalMaterial3ExpressiveApi::class)
            @Composable
            override fun SheetContent() {
                var relaysText by remember { mutableStateOf(snapshot.tgwsCustomRelays.joinToString("\n")) }
                var routeText by remember { mutableStateOf(snapshot.tgwsRoute.ifBlank { ExteraBoxController.DEFAULT_TGWS_ROUTE }) }
                var useBuiltinPool by remember { mutableStateOf(!snapshot.tgwsDisableBuiltinRelays) }
                var allowDirectFallback by remember { mutableStateOf(snapshot.tgwsAllowDirectFallback) }
                var errorText by remember { mutableStateOf<String?>(null) }

                val scheme = MaterialTheme.colorScheme
                val bottomInset = LocalExteraSafeInsets.current.bottom

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp + bottomInset),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SheetHandle()
                    SheetHeader(
                        icon = ExteraIcons.Link,
                        title = "Ретранслятор TGWS",
                        subtitle = "Параметры встроенного узла TGWS (ws_route, пул ретрансляторов, fallback)",
                    )

                    OutlinedTextField(
                        value = relaysText,
                        onValueChange = {
                            relaysText = it
                            errorText = null
                        },
                        label = { Text("Кастомные ретрансляторы (по одному на строку)") },
                        placeholder = { Text("relay.example.com\nwss://edge.example.com/apiws") },
                        supportingText = { Text("Домены, публичные IP или ws:// / wss:// URL. Макс. ${ExteraBoxController.MAX_TGWS_RELAYS} шт.") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    )

                    OutlinedTextField(
                        value = routeText,
                        onValueChange = {
                            routeText = it
                            errorText = null
                        },
                        label = { Text("Путь ws_route") },
                        placeholder = { Text(ExteraBoxController.DEFAULT_TGWS_ROUTE) },
                        supportingText = { Text("Должен начинаться с '/', по умолчанию ${ExteraBoxController.DEFAULT_TGWS_ROUTE}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    )

                    ExteraSegmentedSection {
                        ExteraSegmentedSwitchRow(
                            title = "Использовать встроенный пул",
                            subtitle = "Пробовать встроенные ретрансляторы, если свои не указаны или недоступны",
                            icon = ExteraIcons.CloudSync,
                            checked = useBuiltinPool,
                            onCheckedChange = {
                                useBuiltinPool = it
                                errorText = null
                            },
                            index = 0,
                            count = 2,
                        )
                        ExteraSegmentedSwitchRow(
                            title = "Разрешить прямой fallback",
                            subtitle = "Подключаться напрямую, если все ретрансляторы недоступны",
                            icon = ExteraIcons.AutoMode,
                            checked = allowDirectFallback,
                            onCheckedChange = {
                                allowDirectFallback = it
                                errorText = null
                            },
                            index = 1,
                            count = 2,
                        )
                    }

                    if (!errorText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = scheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = errorText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        TextButton(onClick = { dismiss() }) {
                            Text(getString(R.string.Cancel))
                        }
                        Button(
                            onClick = {
                                val parsedRelays = relaysText
                                    .lineSequence()
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .toList()
                                val res = controller.updateTgwsSettings(
                                    customRelays = parsedRelays,
                                    route = routeText,
                                    disableBuiltin = !useBuiltinPool,
                                    allowDirectFallback = allowDirectFallback,
                                )
                                res.onSuccess {
                                    AndroidUtilities.runOnUIThread {
                                        val self = weakSelf.get()
                                        if (self?.isAliveForUi() == true) {
                                            self.showSuccessBulletin("Настройки TGWS сохранены")
                                            onSaved()
                                        }
                                    }
                                    dismiss()
                                }.onFailure { err ->
                                    errorText = err.message ?: "Некорректные настройки TGWS"
                                }
                            },
                        ) {
                            Text("Сохранить")
                        }
                    }
                }
            }
        })
    }

    private fun showExitDiagnosticsSheet() {
        val ctx = parentActivity ?: return
        if (!isAliveForUi()) return
        val weakSelf = WeakReference(this)

        showDialog(object : ExteraComposeBottomSheet(this, needFocus = false) {
            @OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
            @Composable
            override fun SheetContent() {
                var exitReport by remember {
                    mutableStateOf(
                        runCatching { NativeExitCollector.getLastExitReport(ctx) }.getOrNull()
                    )
                }
                val engineLogs = remember {
                    runCatching {
                        if (LightBoxNative.ensureLoaded()) LightBoxNative.recentLogs() else ""
                    }.getOrDefault("")
                }

                val combinedText = remember(exitReport, engineLogs) {
                    buildString {
                        append("=== NATIVE / ANR REPORT ===\n")
                        if (!exitReport.isNullOrBlank()) {
                            append(exitReport!!.trim())
                        } else {
                            append("Вылетов и ANR не зафиксировано")
                        }
                        append("\n\n=== MONARCH RECENT LOGS ===\n")
                        if (engineLogs.isNotBlank()) {
                            append(engineLogs.trim())
                        } else {
                            append("Логи ядра пусты")
                        }
                    }
                }

                val scheme = MaterialTheme.colorScheme
                val bottomInset = LocalExteraSafeInsets.current.bottom

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp + bottomInset),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SheetHandle()
                    SheetHeader(
                        icon = ExteraIcons.BugReport,
                        title = "Диагностика вылетов",
                        subtitle = if (!exitReport.isNullOrBlank()) {
                            "Зафиксирован отчёт Native/ANR"
                        } else {
                            "Вылетов и ANR не зафиксировано"
                        },
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 340.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = combinedText,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = scheme.onSurface,
                                )
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                AndroidUtilities.addToClipboard(combinedText)
                                AndroidUtilities.runOnUIThread {
                                    weakSelf.get()?.takeIf { it.isAliveForUi() }
                                        ?.showSuccessBulletin("Отчёт скопирован")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = ExteraIcons.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Копировать")
                        }

                        FilledTonalButton(
                            onClick = {
                                val activity = hostActivity() ?: return@FilledTonalButton
                                runCatching {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "exteraLight Native/ANR Diagnostics")
                                        putExtra(Intent.EXTRA_TEXT, combinedText)
                                    }
                                    activity.startActivity(Intent.createChooser(sendIntent, "Поделиться отчётом"))
                                }.onFailure {
                                    AndroidUtilities.runOnUIThread {
                                        weakSelf.get()?.takeIf { it.isAliveForUi() }
                                            ?.showErrorBulletin("Не удалось открыть меню отправки")
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = ExteraIcons.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Поделиться")
                        }

                        TextButton(
                            onClick = {
                                runCatching { NativeExitCollector.clearLastExitReport(ctx) }
                                exitReport = null
                                AndroidUtilities.runOnUIThread {
                                    weakSelf.get()?.takeIf { it.isAliveForUi() }
                                        ?.showInfoBulletin("Отчёт вылетов очищен")
                                }
                            },
                            enabled = !exitReport.isNullOrBlank(),
                        ) {
                            Icon(
                                imageVector = ExteraIcons.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Очистить")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(onClick = { dismiss() }) {
                            Text("Закрыть")
                        }
                    }
                }
            }
        })
    }

    private fun refreshAllSubscriptionsNow(subs: List<SubscriptionItem>) {
        if (subs.isEmpty()) {
            showErrorBulletin("Нет подписок")
            return
        }
        showInfoBulletin("Обновляю подписки...")
        val weakSelf = WeakReference(this)
        val remaining = AtomicInteger(subs.size)
        val totalNodes = AtomicInteger(0)
        val errorCount = AtomicInteger(0)
        val onDone: () -> Unit = {
            if (remaining.decrementAndGet() == 0) {
                AndroidUtilities.runOnUIThread {
                    val self = weakSelf.get()?.takeIf { it.isAliveForUi() } ?: return@runOnUIThread
                    val nodes = totalNodes.get()
                    val errs = errorCount.get()
                    if (errs > 0 && nodes == 0) {
                        self.showErrorBulletin("Ошибка обновления подписок ($errs)")
                    } else if (errs > 0) {
                        self.showInfoBulletin("Обновлено нод: $nodes (ошибок: $errs)")
                    } else {
                        self.showSuccessBulletin("Обновлено нод: $nodes")
                    }
                }
            }
        }
        for (sub in subs) {
            controller.refreshSubscription(sub.id) { count, err ->
                if (err == null) totalNodes.addAndGet(count) else errorCount.incrementAndGet()
                onDone()
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SheetHandle() {
    Box(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .size(width = 36.dp, height = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SheetHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedPolygonShape(MaterialShapes.Cookie9Sided))
                .background(scheme.primaryContainer),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLargeEmphasized,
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
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun IntervalPickerDialog(
    currentHours: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val options = remember {
        listOf(
            0 to "Выключено",
            1 to "Каждый час",
            3 to "Каждые 3 часа",
            6 to "Каждые 6 часов",
            12 to "Каждые 12 часов",
            24 to "Каждые 24 часа",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Автообновление подписок") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                options.forEachIndexed { index, (hours, label) ->
                    ExteraSegmentedRadioRow(
                        title = label,
                        selected = hours == currentHours,
                        onClick = { onSelect(hours) },
                        index = index,
                        count = options.size,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(getString(R.string.Cancel))
            }
        },
    )
}
