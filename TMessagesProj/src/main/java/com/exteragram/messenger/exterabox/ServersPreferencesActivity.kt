/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.exterabox

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraMetricTextStyles
import com.exteragram.messenger.exteralight.compose.ExteraPingPill
import com.exteragram.messenger.exteralight.compose.ExteraProxyHeroCard
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.ExteraWavySectionDivider
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.RoundedPolygonShape
import com.exteragram.messenger.exteralight.compose.VectorFlagIcon
import com.exteragram.messenger.exteralight.compose.exteraStatus
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.extractCountryCodeFromFlagEmoji
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import com.exteragram.messenger.exteralight.compose.stripFlagEmojis
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ServersPreferencesActivity(
    private val openAddSubscription: Boolean = false,
) : ExteraComposeFragment() {

    companion object {
        fun showDcDiagnosticsDialog(
            fragment: BaseFragment,
            controller: ExteraBoxController,
            @Suppress("UNUSED_PARAMETER") resourceProvider: Theme.ResourcesProvider?,
        ) {
            if (fragment.parentActivity == null) return
            fragment.showDialog(object : ExteraComposeBottomSheet(fragment, needFocus = false) {
                @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                @Composable
                override fun SheetContent() {
                    var loading by remember { mutableStateOf(true) }
                    var result by remember { mutableStateOf<ExteraBoxController.DcDiagnosticsResult?>(null) }
                    var retryTick by remember { mutableIntStateOf(0) }

                    LaunchedEffect(retryTick) {
                        loading = true
                        controller.runDcDiagnosticsAsync { res ->
                            result = res
                            loading = false
                        }
                    }

                    val scheme = MaterialTheme.colorScheme
                    val statusColors = MaterialTheme.exteraStatus
                    val bottomInset = LocalExteraSafeInsets.current.bottom

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp + bottomInset),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(scheme.outlineVariant.copy(alpha = 0.7f)),
                        )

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
                                if (loading) {
                                    LoadingIndicator(
                                        color = scheme.onPrimaryContainer,
                                        modifier = Modifier.size(24.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = ExteraIcons.QueryStats,
                                        contentDescription = null,
                                        tint = scheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Диагностика DC и выходного IP",
                                    style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    text = if (loading) "Измеряю пинг до DC1–DC5..." else "Дата-центры Телеграм",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (loading) {
                            LinearWavyProgressIndicator(
                                color = scheme.primary,
                                trackColor = scheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        val res = result
                        if (res != null) {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = scheme.surfaceContainerHigh,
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
                                        val cc = res.exitCountryCode?.trim().orEmpty()
                                        if (cc.isNotEmpty()) {
                                            VectorFlagIcon(cc, Modifier.size(22.dp, 15.dp))
                                        }
                                        Text(
                                            text = "Выходной IP: ${res.exitIp ?: "не определён"}",
                                            style = ExteraMetricTextStyles.ping,
                                            color = scheme.onSurface,
                                        )
                                    }
                                    if (!res.exitCountry.isNullOrBlank()) {
                                        Text(
                                            text = buildString {
                                                append(res.exitCountry)
                                                if (!res.exitCountryCode.isNullOrBlank()) {
                                                    append(" (${res.exitCountryCode})")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    ExteraStatusPill(
                                        text = if (res.proxyRunning) "Через прокси" else "Напрямую (прокси выкл)",
                                        containerColor = if (res.proxyRunning) scheme.primaryContainer else scheme.surfaceContainerHighest,
                                        contentColor = if (res.proxyRunning) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                                res.entries.forEachIndexed { idx, entry ->
                                    SegmentedListItem(
                                        shapes = ListItemDefaults.segmentedShapes(index = idx, count = res.entries.size),
                                        colors = ListItemDefaults.segmentedColors(containerColor = scheme.surfaceContainer),
                                        trailingContent = {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                DcPingBadge("Direct", entry.directMs, statusColors, scheme)
                                                if (res.proxyRunning) {
                                                    DcPingBadge("Прокси", entry.proxyMs, statusColors, scheme)
                                                }
                                            }
                                        },
                                    ) {
                                        Text(
                                            text = "DC${entry.dcId}",
                                            style = MaterialTheme.typography.titleMediumEmphasized,
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                enabled = !loading,
                                onClick = { retryTick++ },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Text("Повторить")
                            }
                            Button(
                                onClick = { dismiss() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Text("Закрыть")
                            }
                        }
                    }
                }
            })
        }
    }

    override val fallbackTitle: String = "Прокси-карта"
    private val controller = ExteraBoxController.getInstance()
    private var pendingAddSubPrompt by mutableStateOf(openAddSubscription)

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        val ctx = LocalContext.current
        var uiTick by remember { mutableIntStateOf(0) }
        var searchExpanded by remember { mutableStateOf(false) }
        var searchQuery by remember { mutableStateOf("") }
        var fabMenuExpanded by remember { mutableStateOf(false) }

        var showAddKey by remember { mutableStateOf(false) }
        var showAddSub by remember { mutableStateOf(false) }
        var showAddRaw by remember { mutableStateOf(false) }
        var renameSubTarget by remember { mutableStateOf<SubscriptionItem?>(null) }
        var renameNodeTarget by remember { mutableStateOf<ServerNode?>(null) }

        LaunchedEffect(pendingAddSubPrompt) {
            if (pendingAddSubPrompt) {
                pendingAddSubPrompt = false
                showAddSub = true
            }
        }

        DisposableEffect(Unit) {
            val stateListener = object : ExteraBoxController.StateListener {
                override fun onExteraBoxStateChanged() {
                    AndroidUtilities.runOnUIThread { uiTick++ }
                }
            }
            controller.addListener(stateListener)
            onDispose {
                controller.removeListener(stateListener)
            }
        }

        val state = remember(uiTick) { controller.getStateSnapshot() }
        val currentSubs = state.subscriptions
        val currentNodes = state.nodes
        val selected = remember(state) {
            val selId = state.selectedNodeId
            if (selId != null) {
                currentNodes.firstOrNull { it.id == selId } ?: currentNodes.firstOrNull()
            } else {
                currentNodes.firstOrNull()
            }
        }
        val isRunningFast = remember(uiTick) { controller.isRunningFast() }
        val runningNow = state.enabled && isRunningFast
        val timeFormat = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

        val activeSub = remember(state, selected) {
            selected?.subscriptionId?.let { sid -> currentSubs.firstOrNull { it.id == sid } }
                ?: currentSubs.firstOrNull()
        }
        val showActiveSubNodes = remember(state, activeSub, selected) {
            activeSub != null && (selected?.subscriptionId != null || currentNodes.none { it.subscriptionId == null })
        }
        val query = searchQuery.trim().lowercase(Locale.ROOT)
        val visibleNodes = remember(state, activeSub, showActiveSubNodes, query) {
            val baseNodes = if (showActiveSubNodes) {
                currentNodes.filter { it.subscriptionId == activeSub!!.id }
            } else {
                currentNodes.filter { it.subscriptionId == null }
            }
            val filtered = if (query.isEmpty()) {
                baseNodes
            } else {
                currentNodes.filter {
                    it.name.lowercase(Locale.ROOT).contains(query) ||
                        it.protocol.lowercase(Locale.ROOT).contains(query) ||
                        it.server.lowercase(Locale.ROOT).contains(query) ||
                        (it.countryCode?.lowercase(Locale.ROOT)?.contains(query) == true)
                }
            }
            ServerNode.sortByPing(filtered)
        }
        val standaloneNodes = remember(state, showActiveSubNodes, query) {
            if (query.isEmpty() && showActiveSubNodes) {
                ServerNode.sortByPing(currentNodes.filter { it.subscriptionId == null })
            } else {
                emptyList()
            }
        }
        val sectionTitle = when {
            query.isNotEmpty() -> "Поиск · ${visibleNodes.size}"
            showActiveSubNodes -> "${activeSub!!.name} · ${visibleNodes.size}"
            currentSubs.isEmpty() -> "Серверы · ${visibleNodes.size}"
            else -> "Отдельные серверы · ${visibleNodes.size}"
        }

        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val surfaceTokens = MaterialTheme.exteraSurface
        val scheme = MaterialTheme.colorScheme
        val bottomInset = LocalExteraSafeInsets.current.bottom

        Box(modifier = Modifier.fillMaxSize()) {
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
                                text = "Прокси-карта",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        subtitle = {
                            Text(
                                text = "${currentSubs.size} подп. · ${currentNodes.size} серв.",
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
                        actions = {
                            IconButton(
                                onClick = {
                                    if (searchExpanded) {
                                        searchExpanded = false
                                        searchQuery = ""
                                    } else {
                                        searchExpanded = true
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = if (searchExpanded) ExteraIcons.Close else ExteraIcons.Search,
                                    contentDescription = "Поиск серверов",
                                )
                            }
                            IconButton(onClick = { openFragment(ExteraBoxSettingsActivity()) }) {
                                Icon(
                                    imageVector = ExteraIcons.Settings,
                                    contentDescription = "Настройки Monarch",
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
                    extraTop = if (searchExpanded) 6.dp else 8.dp,
                    extraBottom = 96.dp,
                    horizontal = 16.dp,
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding()),
                ) {
                    AnimatedVisibility(
                        visible = searchExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Поиск серверов...") },
                            leadingIcon = { Icon(ExteraIcons.Search, contentDescription = null) },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(ExteraIcons.Close, contentDescription = "Очистить")
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                        )
                    }

                    LazyColumn(
                        contentPadding = contentPad,
                        verticalArrangement = Arrangement.Top,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        item(key = "hero") {
                        ExteraProxyHeroCard(
                            state = state,
                            selected = selected,
                            isRunning = isRunningFast,
                            isConnecting = controller.isConnecting,
                            activePort = controller.activePort,
                            lastError = controller.lastError,
                            onCardClick = { toggleProxy(state, currentNodes) },
                            onToggleClick = { toggleProxy(state, currentNodes) },
                            onFastestClick = { triggerConnectFastest(currentNodes) },
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }

                    if (selected != null && ExteraBoxController.isBuiltinTgwsNode(selected)) {
                        item(key = "tgws_info") {
                            BuiltinTgwsInfoBanner(modifier = Modifier.padding(bottom = 12.dp))
                        }
                    }

                    item(key = "div1") {
                        ExteraWavySectionDivider(
                            active = runningNow,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }

                    if (currentSubs.isNotEmpty()) {
                        val autoLabel = when {
                            state.autoUpdateSubsIntervalHours > 0 -> " · авто ${state.autoUpdateSubsIntervalHours} ч"
                            state.autoUpdateSubsOnStartup -> " · при входе"
                            else -> ""
                        }
                        item(key = "subs_hdr") {
                            Text(
                                text = "Подписки · ${currentSubs.size}$autoLabel",
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = scheme.primary,
                                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                            )
                        }
                        itemsIndexed(
                            items = currentSubs,
                            key = { _, sub -> "sub_${sub.id}" },
                        ) { index, sub ->
                            val dateStr = if (sub.lastUpdatedMs > 0L) timeFormat.format(Date(sub.lastUpdatedMs)) else null
                            SubscriptionListRow(
                                sub = sub,
                                index = index,
                                count = currentSubs.size,
                                hasActiveServer = selected?.subscriptionId == sub.id,
                                updatedTime = dateStr,
                                onOpen = { openFragment(SubscriptionServersActivity(sub.id)) },
                                onRefresh = { refreshSingleSubscription(sub) },
                                onSpoof = {
                                    ExteraBoxSpoofDialogs.showSubscriptionSpoofDialog(
                                        this@ServersPreferencesActivity,
                                        controller,
                                        sub,
                                        resourceProvider,
                                    )
                                },
                                onCopyHwid = {
                                    AndroidUtilities.addToClipboard(controller.getEffectiveHwid(sub))
                                    showSuccessBulletin("HWID скопирован")
                                },
                                onCopyUrl = {
                                    AndroidUtilities.addToClipboard(sub.url)
                                    BulletinFactory.of(this@ServersPreferencesActivity).createCopyLinkBulletin().show()
                                },
                                onRename = { renameSubTarget = sub },
                                onDelete = {
                                    controller.deleteSubscription(sub.id)
                                    uiTick++
                                },
                                modifier = Modifier.padding(
                                    bottom = if (index < currentSubs.lastIndex) ListItemDefaults.SegmentedGap else 0.dp,
                                ),
                            )
                        }

                        item(key = "div2") {
                            ExteraWavySectionDivider(
                                active = false,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }

                    if (visibleNodes.isNotEmpty() || currentSubs.isEmpty() || query.isNotEmpty()) {
                        item(key = "nodes_hdr") {
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = scheme.primary,
                                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                            )
                        }

                        if (visibleNodes.isEmpty()) {
                            item(key = "nodes_empty") {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = surfaceTokens.cardContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = if (query.isNotEmpty()) "Ничего не найдено" else "Нет серверов",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
                                        modifier = Modifier.padding(24.dp),
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = visibleNodes,
                                key = { _, node -> "node_${node.id}" },
                            ) { index, node ->
                                ServerNodeListRow(
                                    node = node,
                                    index = index,
                                    count = visibleNodes.size,
                                    selected = selected?.id == node.id,
                                    isRunning = runningNow,
                                    onClick = {
                                        controller.selectAndStart(node.id)
                                        uiTick++
                                    },
                                    onPing = { controller.pingNode(node.id) },
                                    onRename = { renameNodeTarget = node },
                                    onCopyJson = {
                                        AndroidUtilities.addToClipboard(node.rawJson)
                                        showSuccessBulletin("JSON скопирован")
                                    },
                                    onResetTraffic = {
                                        controller.resetNodeTraffic(node.id)
                                        uiTick++
                                    },
                                    onDelete = {
                                        controller.deleteNode(node.id)
                                        uiTick++
                                    },
                                    modifier = Modifier.padding(
                                        bottom = if (index < visibleNodes.lastIndex) ListItemDefaults.SegmentedGap else 0.dp,
                                    ),
                                )
                            }
                        }
                    }

                    if (standaloneNodes.isNotEmpty()) {
                        item(key = "standalone_div") {
                            ExteraWavySectionDivider(
                                active = false,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                        item(key = "standalone_hdr") {
                            Text(
                                text = "Отдельные серверы · ${standaloneNodes.size}",
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = scheme.primary,
                                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                            )
                        }
                        itemsIndexed(
                            items = standaloneNodes,
                            key = { _, node -> "standalone_${node.id}" },
                        ) { index, node ->
                            ServerNodeListRow(
                                node = node,
                                index = index,
                                count = standaloneNodes.size,
                                selected = selected?.id == node.id,
                                isRunning = runningNow,
                                onClick = {
                                    controller.selectAndStart(node.id)
                                    uiTick++
                                },
                                onPing = { controller.pingNode(node.id) },
                                onRename = { renameNodeTarget = node },
                                onCopyJson = {
                                    AndroidUtilities.addToClipboard(node.rawJson)
                                    showSuccessBulletin("JSON скопирован")
                                },
                                onResetTraffic = {
                                    controller.resetNodeTraffic(node.id)
                                    uiTick++
                                },
                                onDelete = {
                                    controller.deleteNode(node.id)
                                    uiTick++
                                },
                                modifier = Modifier.padding(
                                    bottom = if (index < standaloneNodes.lastIndex) ListItemDefaults.SegmentedGap else 0.dp,
                                ),
                            )
                        }
                    }
                }
                }
            }

            // Bottom Floating Toolbar (отдельно от FAB Menu, чтобы меню свободно раскрывалось на всю ширину)
            AnimatedVisibility(
                visible = !fabMenuExpanded,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, end = 88.dp, bottom = 16.dp + bottomInset),
            ) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                ) {
                    IconButton(
                        onClick = { triggerConnectFastest(currentNodes) },
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(ExteraIcons.Bolt, contentDescription = "Быстрый сервер")
                    }
                    IconButton(
                        onClick = {
                            controller.pingAllNodes()
                            showInfoBulletin("Пинг...")
                        },
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(ExteraIcons.Speed, contentDescription = "Проверить пинг всех")
                    }
                    IconButton(
                        onClick = { refreshAllSubscriptions(currentSubs) },
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(ExteraIcons.Refresh, contentDescription = "Обновить все подписки")
                    }
                    IconButton(
                        onClick = { showDcDiagnosticsDialog(this@ServersPreferencesActivity, controller, resourceProvider) },
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(ExteraIcons.QueryStats, contentDescription = "Диагностика DC и IP")
                    }
                    IconButton(
                        onClick = {
                            ExteraBoxSpoofDialogs.showGlobalSpoofDialog(
                                this@ServersPreferencesActivity,
                                controller,
                                resourceProvider,
                            )
                        },
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(ExteraIcons.Devices, contentDescription = "HWID и клиент")
                    }
                }
            }

            // Scrim-подложка под раскрытым FAB Menu
            AnimatedVisibility(
                visible = fabMenuExpanded,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.56f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { fabMenuExpanded = false },
                        ),
                )
            }

            // M3E FAB Menu: горизонтальные pill-кнопки над ToggleFloatingActionButton
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp + bottomInset),
            ) {
                AnimatedVisibility(
                    visible = fabMenuExpanded,
                    enter = fadeIn() + slideInVertically { it / 3 },
                    exit = fadeOut() + slideOutVertically { it / 3 },
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FabMenuPillItem(
                            icon = ExteraIcons.Link,
                            label = "Ключ / ссылка",
                            onClick = {
                                fabMenuExpanded = false
                                showAddKey = true
                            },
                        )
                        FabMenuPillItem(
                            icon = ExteraIcons.CloudDownload,
                            label = "Подписка (URL)",
                            onClick = {
                                fabMenuExpanded = false
                                showAddSub = true
                            },
                        )
                        FabMenuPillItem(
                            icon = ExteraIcons.Code,
                            label = "Raw JSON",
                            onClick = {
                                fabMenuExpanded = false
                                showAddRaw = true
                            },
                        )
                    }
                }

                ToggleFloatingActionButton(
                    checked = fabMenuExpanded,
                    onCheckedChange = { fabMenuExpanded = it },
                ) {
                    val imageVector by remember {
                        derivedStateOf {
                            if (checkedProgress > 0.5f) ExteraIcons.Close else ExteraIcons.Add
                        }
                    }
                    Icon(
                        painter = rememberVectorPainter(imageVector),
                        contentDescription = "Добавить источник",
                        modifier = Modifier.animateIcon({ checkedProgress }),
                    )
                }
            }
        }

        if (showAddKey) {
            AddKeyDialog(
                readClipboard = { readClipboardText(ctx) },
                onDismiss = { showAddKey = false },
                onImport = { raw, name ->
                    showAddKey = false
                    val weakSelf = WeakReference(this)
                    controller.importKeysOrConfig(raw, name) { count, err ->
                        val frag = weakSelf.get() ?: return@importKeysOrConfig
                        if (!frag.isAliveForUi()) return@importKeysOrConfig
                        if (err != null) frag.showErrorBulletin("Ошибка: $err")
                        else frag.showSuccessBulletin("Добавлено серверов: $count")
                    }
                },
            )
        }

        if (showAddSub) {
            AddSubscriptionDialog(
                snapshot = state,
                readClipboard = { readClipboardText(ctx) },
                onDismiss = { showAddSub = false },
                onAdd = { name, url, hwidEnabled, presetId, customUa ->
                    showAddSub = false
                    showInfoBulletin("Загружаю подписку...")
                    val weakSelf = WeakReference(this)
                    controller.addSubscription(
                        name = name,
                        url = url,
                        hwidEnabled = hwidEnabled,
                        clientPreset = presetId,
                        customUserAgent = customUa,
                    ) { count, err ->
                        val frag = weakSelf.get() ?: return@addSubscription
                        if (!frag.isAliveForUi()) return@addSubscription
                        if (err != null) frag.showErrorBulletin("Ошибка подписки: $err")
                        else frag.showSuccessBulletin("Загружено серверов: $count")
                    }
                },
            )
        }

        if (showAddRaw) {
            AddRawJsonDialog(
                readClipboard = { readClipboardText(ctx) },
                onDismiss = { showAddRaw = false },
                onSave = { name, raw ->
                    showAddRaw = false
                    val weakSelf = WeakReference(this)
                    controller.importRawJsonConfig(name, raw) { ok, err ->
                        val frag = weakSelf.get() ?: return@importRawJsonConfig
                        if (!frag.isAliveForUi()) return@importRawJsonConfig
                        if (!ok) frag.showErrorBulletin("Ошибка JSON: $err")
                        else frag.showSuccessBulletin("JSON-конфиг добавлен")
                    }
                },
            )
        }

        renameSubTarget?.let { sub ->
            RenameDialog(
                title = "Переименовать подписку",
                initial = sub.name,
                onDismiss = { renameSubTarget = null },
                onSave = { newName ->
                    controller.renameSubscription(sub.id, newName)
                    renameSubTarget = null
                    uiTick++
                },
            )
        }

        renameNodeTarget?.let { node ->
            RenameDialog(
                title = "Переименовать сервер",
                initial = node.name,
                onDismiss = { renameNodeTarget = null },
                onSave = { newName ->
                    controller.renameNode(node.id, newName)
                    renameNodeTarget = null
                    uiTick++
                },
            )
        }
    }

    private fun toggleProxy(state: ExteraBoxState, currentNodes: List<ServerNode>) {
        val next = !state.enabled
        if (next && currentNodes.isEmpty()) {
            showErrorBulletin("Сначала добавьте сервер")
            return
        }
        controller.setEnabled(next)
    }

    private fun triggerConnectFastest(currentNodes: List<ServerNode>) {
        if (currentNodes.isEmpty()) {
            showErrorBulletin("Список серверов пуст")
            return
        }
        showInfoBulletin("Ищу самый быстрый сервер...")
        val weakSelf = WeakReference(this)
        controller.connectFastest { best, err ->
            val frag = weakSelf.get() ?: return@connectFastest
            if (!frag.isAliveForUi()) return@connectFastest
            if (best == null) {
                frag.showErrorBulletin(err ?: "Не удалось подключиться")
            } else {
                frag.showSuccessBulletin("Выбран ${stripFlagEmojis(best.name)} (${best.latencyMs} ms)")
            }
        }
    }

    private fun refreshAllSubscriptions(subs: List<SubscriptionItem>) {
        if (subs.isEmpty()) {
            showErrorBulletin("Нет добавленных подписок")
            return
        }
        subs.forEach { sub ->
            controller.refreshSubscription(sub.id)
        }
        showInfoBulletin("Обновляю подписки...")
    }

    private fun refreshSingleSubscription(sub: SubscriptionItem) {
        showInfoBulletin("Обновляю...")
        val weakSelf = WeakReference(this)
        controller.refreshSubscription(sub.id) { count, err ->
            val frag = weakSelf.get() ?: return@refreshSubscription
            if (!frag.isAliveForUi()) return@refreshSubscription
            if (err != null) frag.showErrorBulletin(err)
            else frag.showSuccessBulletin("+$count")
        }
    }

    private fun readClipboardText(ctx: Context): String {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        val clip = cm.primaryClip ?: return ""
        if (clip.itemCount <= 0) return ""
        return clip.getItemAt(0).coerceToText(ctx)?.toString()?.trim() ?: ""
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BuiltinTgwsInfoBanner(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.tertiaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, scheme.tertiary.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Icon(
                imageVector = ExteraIcons.Info,
                contentDescription = null,
                tint = scheme.tertiary,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(20.dp),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "Бесплатный встроенный TGWS",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = scheme.onTertiaryContainer,
                )
                Text(
                    text = "Бесплатный Flowseal Telegram-Websocket прокси, может быть нестабилен на многих операторах, не поддерживает звонки и внешние ссылки, для доступа ко всему функционалу добавьте свой прокси ключ или подписку",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FabMenuPillItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = scheme.tertiaryContainer,
        contentColor = scheme.onTertiaryContainer,
        shadowElevation = 6.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun DcPingBadge(
    prefix: String,
    ms: Int,
    status: com.exteragram.messenger.exteralight.compose.ExteraStatusColors,
    scheme: androidx.compose.material3.ColorScheme,
) {
    val label = when {
        ms > 0 -> "$prefix $ms мс"
        ms == -1 -> "$prefix —"
        else -> "$prefix err"
    }
    val (bg, fg) = when {
        ms in 1..150 -> status.goodContainer to status.onGoodContainer
        ms in 151..350 -> status.warnContainer to status.onWarnContainer
        ms > 350 || ms == -2 -> status.badContainer to status.onBadContainer
        else -> scheme.surfaceContainerHigh to scheme.onSurfaceVariant
    }
    ExteraStatusPill(text = label, containerColor = bg, contentColor = fg)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
private fun SubscriptionListRow(
    sub: SubscriptionItem,
    index: Int,
    count: Int,
    hasActiveServer: Boolean,
    updatedTime: String?,
    onOpen: () -> Unit,
    onRefresh: () -> Unit,
    onSpoof: () -> Unit,
    onCopyHwid: () -> Unit,
    onCopyUrl: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val surface = MaterialTheme.exteraSurface
    var menuOpen by remember { mutableStateOf(false) }

    val usedBytes = (sub.uploadBytes.coerceAtLeast(0L) + sub.downloadBytes.coerceAtLeast(0L))
    val hasTraffic = sub.totalBytes > 0L
    val shape = ListItemDefaults.segmentedShapes(index = index, count = count).shape
    val containerColor = if (hasActiveServer) {
        scheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        surface.cardContainer
    }

    Surface(
        shape = shape,
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onOpen,
                onLongClick = { menuOpen = true },
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = sub.name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val infoLine = buildString {
                    append("${sub.nodeCount} серв.")
                    if (!updatedTime.isNullOrBlank()) append(" · $updatedTime")
                    if (!sub.lastError.isNullOrBlank()) append(" · ошибка")
                }
                Text(
                    text = infoLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!sub.lastError.isNullOrBlank()) scheme.error else scheme.onSurfaceVariant,
                )
                if (hasTraffic) {
                    val frac = (usedBytes.toFloat() / sub.totalBytes.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { frac },
                        trackColor = scheme.surfaceContainerHighest,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                    Text(
                        text = "${TrafficFormatter.formatBytes(usedBytes)} / ${TrafficFormatter.formatBytes(sub.totalBytes)}",
                        style = ExteraMetricTextStyles.metricLabel,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(onClick = onRefresh) {
                    Icon(ExteraIcons.Refresh, contentDescription = "Обновить")
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(ExteraIcons.MoreVert, contentDescription = "Меню подписки")
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(ExteraIcons.FolderOpen, contentDescription = null) },
                            text = { Text("Открыть серверы") },
                            onClick = { menuOpen = false; onOpen() },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(ExteraIcons.Refresh, contentDescription = null) },
                            text = { Text("Обновить") },
                            onClick = { menuOpen = false; onRefresh() },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(ExteraIcons.Devices, contentDescription = null) },
                            text = { Text("HWID и клиент") },
                            onClick = { menuOpen = false; onSpoof() },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(ExteraIcons.ContentCopy, contentDescription = null) },
                            text = { Text("Копировать HWID") },
                            onClick = { menuOpen = false; onCopyHwid() },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(ExteraIcons.Link, contentDescription = null) },
                            text = { Text("Копировать URL") },
                            onClick = { menuOpen = false; onCopyUrl() },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(ExteraIcons.Edit, contentDescription = null) },
                            text = { Text("Переименовать") },
                            onClick = { menuOpen = false; onRename() },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(ExteraIcons.Delete, contentDescription = null) },
                            text = { Text("Удалить подписку") },
                            onClick = { menuOpen = false; onDelete() },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun ServerNodeListRow(
    node: ServerNode,
    index: Int,
    count: Int,
    selected: Boolean,
    isRunning: Boolean,
    onClick: () -> Unit,
    onPing: () -> Unit,
    onRename: () -> Unit,
    onCopyJson: () -> Unit,
    onResetTraffic: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val surface = MaterialTheme.exteraSurface
    var menuOpen by remember { mutableStateOf(false) }
    val isBuiltinTgws = remember(node.id, node.protocol) { ExteraBoxController.isBuiltinTgwsNode(node) }
    val tech = remember(node.id, node.rawJson, node.protocol) { NodeMetaExtractor.getTechInfo(node) }
    val totalTraffic = node.rxBytes + node.txBytes
    val resolvedCountry = remember(node.id, node.countryCode, node.name) {
        node.countryCode?.trim().orEmpty().ifEmpty { extractCountryCodeFromFlagEmoji(node.name).orEmpty() }
    }
    val displayNodeName = remember(node.id, node.name, resolvedCountry) {
        if (resolvedCountry.isEmpty()) node.name else stripFlagEmojis(node.name)
    }
    val shape = ListItemDefaults.segmentedShapes(index = index, count = count).shape
    val containerColor = when {
        selected && isRunning -> scheme.primaryContainer.copy(alpha = 0.55f)
        selected -> scheme.secondaryContainer.copy(alpha = 0.55f)
        else -> surface.cardContainer
    }

    Surface(
        shape = shape,
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuOpen = true },
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.width(28.dp),
            ) {
                if (resolvedCountry.isNotEmpty()) {
                    VectorFlagIcon(resolvedCountry, Modifier.size(28.dp, 20.dp))
                } else {
                    Icon(
                        imageVector = ExteraIcons.NetworkCheck,
                        contentDescription = null,
                        tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = displayNodeName,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    if (isBuiltinTgws) {
                        Text(
                            text = "Встроенный прокси • Websocket",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (totalTraffic > 0L) {
                            Text(
                                text = "· ${TrafficFormatter.formatBytes(totalTraffic)}",
                                style = ExteraMetricTextStyles.metricLabel,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    } else {
                        if (tech.protocol.isNotBlank()) {
                            ExteraStatusPill(tech.protocol, scheme.primaryContainer, scheme.onPrimaryContainer)
                        }
                        if (!tech.transport.isNullOrBlank()) {
                            ExteraStatusPill(tech.transport, scheme.secondaryContainer, scheme.onSecondaryContainer)
                        }
                        if (!tech.mask.isNullOrBlank()) {
                            ExteraStatusPill(tech.mask, scheme.tertiaryContainer, scheme.onTertiaryContainer)
                        }
                        if (totalTraffic > 0L) {
                            Text(
                                text = TrafficFormatter.formatBytes(totalTraffic),
                                style = ExteraMetricTextStyles.metricLabel,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ExteraPingPill(latencyMs = node.latencyMs)
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = ExteraIcons.MoreVert,
                            contentDescription = "Меню сервера",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(ExteraIcons.Speed, contentDescription = null) },
                            text = { Text("Проверить пинг") },
                            onClick = { menuOpen = false; onPing() },
                        )
                        if (!isBuiltinTgws) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(ExteraIcons.Edit, contentDescription = null) },
                                text = { Text("Переименовать") },
                                onClick = { menuOpen = false; onRename() },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(ExteraIcons.ContentCopy, contentDescription = null) },
                                text = { Text("Копировать JSON") },
                                onClick = { menuOpen = false; onCopyJson() },
                            )
                        }
                        if (totalTraffic > 0L) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(ExteraIcons.ClearAll, contentDescription = null) },
                                text = { Text("Сбросить трафик") },
                                onClick = { menuOpen = false; onResetTraffic() },
                            )
                        }
                        if (!isBuiltinTgws) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(ExteraIcons.Delete, contentDescription = null) },
                                text = { Text("Удалить сервер") },
                                onClick = { menuOpen = false; onDelete() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddKeyDialog(
    readClipboard: () -> String,
    onDismiss: () -> Unit,
    onImport: (raw: String, customName: String?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var raw by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить ключ / ссылки") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = raw,
                    onValueChange = { raw = it; errorMsg = null },
                    label = { Text("Ключ / ссылки") },
                    placeholder = { Text("vless://, hy2://, tuic://, ss://, masque://...") },
                    minLines = 3,
                    maxLines = 6,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { err -> { Text(err) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = {
                        val clip = readClipboard()
                        if (clip.isNotEmpty()) raw = clip else errorMsg = "Буфер обмена пуст"
                    },
                ) {
                    Icon(ExteraIcons.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Из буфера")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = raw.trim()
                    if (trimmed.isEmpty()) errorMsg = "Вставьте ключ или ссылку"
                    else onImport(trimmed, name.trim().takeIf { it.isNotEmpty() })
                },
            ) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(getString(R.string.Cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddSubscriptionDialog(
    snapshot: ExteraBoxState,
    readClipboard: () -> String,
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String, hwidEnabled: Boolean, presetId: String, customUa: String) -> Unit,
) {
    val globalPreset = remember(snapshot.defaultClientPreset) { ClientSpoofPreset.fromId(snapshot.defaultClientPreset) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var hwidEnabled by remember { mutableStateOf(snapshot.defaultHwidEnabled) }
    var selectedPresetId by remember { mutableStateOf("") }
    var customUa by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить подписку") },
        text = {
            Column(
                modifier = Modifier
                    .height(370.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название подписки") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; errorMsg = null },
                    label = { Text("URL подписки") },
                    placeholder = { Text("https://... или http://...") },
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { err -> { Text(err) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = {
                        val clip = readClipboard()
                        if (clip.isNotEmpty()) url = clip else errorMsg = "Буфер обмена пуст"
                    },
                ) {
                    Icon(ExteraIcons.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Из буфера")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Отправлять HWID", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = hwidEnabled, onCheckedChange = { hwidEnabled = it })
                }
                Text("Клиент (User-Agent)", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val defSel = selectedPresetId.isBlank()
                    FilterChip(
                        selected = defSel,
                        onClick = { selectedPresetId = "" },
                        leadingIcon = if (defSel) {
                            { Icon(ExteraIcons.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                        } else null,
                        label = { Text("По умолч. (${globalPreset.displayName})") },
                    )
                    ClientSpoofPreset.entries.forEach { p ->
                        val sel = selectedPresetId == p.id
                        FilterChip(
                            selected = sel,
                            onClick = { selectedPresetId = p.id },
                            leadingIcon = if (sel) {
                                { Icon(ExteraIcons.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                            } else null,
                            label = { Text(p.displayName) },
                        )
                    }
                }
                AnimatedVisibility(visible = selectedPresetId == ClientSpoofPreset.CUSTOM.id) {
                    OutlinedTextField(
                        value = customUa,
                        onValueChange = { customUa = it },
                        label = { Text("User-Agent (например, Happ/3.0.0/android)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedUrl = url.trim()
                    if (!trimmedUrl.startsWith("http://", ignoreCase = true) &&
                        !trimmedUrl.startsWith("https://", ignoreCase = true)
                    ) {
                        errorMsg = "URL должен начинаться с http:// или https://"
                    } else {
                        onAdd(name.trim(), trimmedUrl, hwidEnabled, selectedPresetId, customUa.trim())
                    }
                },
            ) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(getString(R.string.Cancel))
            }
        },
    )
}

@Composable
private fun AddRawJsonDialog(
    readClipboard: () -> String,
    onDismiss: () -> Unit,
    onSave: (name: String, raw: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var raw by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить JSON-конфиг") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название конфига") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = raw,
                    onValueChange = { raw = it; errorMsg = null },
                    label = { Text("sing-box JSON") },
                    placeholder = { Text("{ \"outbounds\": [ ... ] }") },
                    minLines = 4,
                    maxLines = 8,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { err -> { Text(err) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = {
                        val clip = readClipboard()
                        if (clip.isNotEmpty()) raw = clip else errorMsg = "Буфер обмена пуст"
                    },
                ) {
                    Icon(ExteraIcons.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Из буфера")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = raw.trim()
                    if (!trimmed.startsWith("{")) {
                        errorMsg = "Конфиг должен быть JSON-объектом ({...})"
                    } else {
                        onSave(name.trim().ifEmpty { "JSON Конфиг" }, trimmed)
                    }
                },
            ) {
                Text(getString(R.string.Save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(getString(R.string.Cancel))
            }
        },
    )
}

@Composable
internal fun RenameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text("Название") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val t = value.trim()
                    if (t.isNotEmpty()) onSave(t)
                },
            ) {
                Text(getString(R.string.Save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(getString(R.string.Cancel))
            }
        },
    )
}
