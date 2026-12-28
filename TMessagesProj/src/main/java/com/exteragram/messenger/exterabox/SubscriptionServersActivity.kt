/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.exterabox

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraProxyHeroCard
import com.exteragram.messenger.exteralight.compose.ExteraWavySectionDivider
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraContentPadding
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import java.lang.ref.WeakReference
import java.util.Locale

class SubscriptionServersActivity(
    private val subscriptionId: String,
) : ExteraComposeFragment() {

    private val controller = ExteraBoxController.getInstance()
    override val fallbackTitle: String
        get() = controller.getSubscriptionNameFast(subscriptionId) ?: "Подписка"

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        var uiTick by remember { mutableIntStateOf(0) }
        var searchExpanded by remember { mutableStateOf(false) }
        var searchQuery by remember { mutableStateOf("") }
        var renameNodeTarget by remember { mutableStateOf<ServerNode?>(null) }

        DisposableEffect(subscriptionId) {
            val stateListener = object : ExteraBoxController.StateListener {
                override fun onExteraBoxStateChanged() {
                    AndroidUtilities.runOnUIThread {
                        val exists = controller.getSubscriptionNameFast(subscriptionId) != null
                        if (!exists) {
                            navigateBack()
                        } else {
                            uiTick++
                        }
                    }
                }
            }
            controller.addListener(stateListener)
            onDispose {
                controller.removeListener(stateListener)
            }
        }

        val state = remember(uiTick) { controller.getStateSnapshot() }
        val sub = remember(state, subscriptionId) { state.subscriptions.firstOrNull { it.id == subscriptionId } }
        if (sub == null) {
            LaunchedEffect(Unit) { navigateBack() }
            Box(modifier = Modifier.fillMaxSize())
            return
        }

        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val subNodes = remember(state, subscriptionId, q) {
            val rawSubNodes = state.nodes.filter { it.subscriptionId == subscriptionId }
            val filtered = if (q.isEmpty()) {
                rawSubNodes
            } else {
                rawSubNodes.filter {
                    it.name.lowercase(Locale.ROOT).contains(q) ||
                        it.protocol.lowercase(Locale.ROOT).contains(q) ||
                        it.server.lowercase(Locale.ROOT).contains(q) ||
                        (it.countryCode?.lowercase(Locale.ROOT)?.contains(q) == true)
                }
            }
            ServerNode.sortByPing(filtered)
        }
        val selected = remember(state) {
            val selId = state.selectedNodeId
            if (selId != null) {
                state.nodes.firstOrNull { it.id == selId } ?: state.nodes.firstOrNull()
            } else {
                state.nodes.firstOrNull()
            }
        }
        val isRunningFast = remember(uiTick) { controller.isRunningFast() }
        val runningNow = state.enabled && isRunningFast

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
                    MediumFlexibleTopAppBar(
                        title = {
                            Text(
                                text = sub.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        subtitle = {
                            Text(
                                text = "${subNodes.size} серв.",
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
                            onCardClick = { toggleProxy(state, subNodes) },
                            onToggleClick = { toggleProxy(state, subNodes) },
                            onFastestClick = { connectFastestInSub(subNodes) },
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }

                    item(key = "divider") {
                        ExteraWavySectionDivider(
                            active = runningNow,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }

                    item(key = "header") {
                        Text(
                            text = "${sub.name} · ${subNodes.size}",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = scheme.primary,
                            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                        )
                    }

                    if (subNodes.isEmpty()) {
                        item(key = "empty") {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = surfaceTokens.cardContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (q.isNotEmpty()) "Ничего не найдено" else "Нет серверов",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(24.dp),
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = subNodes,
                            key = { _, node -> "sub_node_${node.id}" },
                        ) { index, node ->
                            ServerNodeListRow(
                                node = node,
                                index = index,
                                count = subNodes.size,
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
                                    bottom = if (index < subNodes.lastIndex) ListItemDefaults.SegmentedGap else 0.dp,
                                ),
                            )
                        }
                    }
                }
                }
            }

            HorizontalFloatingToolbar(
                expanded = true,
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp + bottomInset),
            ) {
                IconButton(onClick = { connectFastestInSub(subNodes) }) {
                    Icon(ExteraIcons.Bolt, contentDescription = "Быстрый сервер")
                }
                IconButton(
                    onClick = {
                        controller.pingSubscriptionNodes(subscriptionId)
                        showInfoBulletin("Пинг...")
                    },
                ) {
                    Icon(ExteraIcons.Speed, contentDescription = "Проверить пинг")
                }
                IconButton(onClick = { refreshSub(sub) }) {
                    Icon(ExteraIcons.Refresh, contentDescription = "Обновить")
                }
                IconButton(
                    onClick = {
                        ExteraBoxSpoofDialogs.showSubscriptionSpoofDialog(
                            this@SubscriptionServersActivity,
                            controller,
                            sub,
                            resourceProvider,
                        )
                    },
                ) {
                    Icon(ExteraIcons.Devices, contentDescription = "HWID и клиент")
                }
            }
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

    private fun toggleProxy(state: ExteraBoxState, subNodes: List<ServerNode>) {
        if (!state.enabled && state.selectedNodeId == null && subNodes.isNotEmpty()) {
            controller.selectAndStart(subNodes.first().id)
            return
        }
        val next = !state.enabled
        if (next && state.nodes.isEmpty()) {
            showErrorBulletin("Нет серверов")
            return
        }
        controller.setEnabled(next)
    }

    private fun connectFastestInSub(subNodes: List<ServerNode>) {
        if (subNodes.isEmpty()) {
            showErrorBulletin("Пусто")
            return
        }
        showInfoBulletin("Пинг...")
        val weakSelf = WeakReference(this)
        controller.connectFastestInSubscription(subscriptionId) { best, err ->
            val frag = weakSelf.get() ?: return@connectFastestInSubscription
            if (!frag.isAliveForUi()) return@connectFastestInSubscription
            if (best != null) {
                frag.showSuccessBulletin("${best.name} · ${best.latencyMs} ms")
            } else {
                frag.showErrorBulletin(err ?: "Ошибка")
            }
        }
    }

    private fun refreshSub(sub: SubscriptionItem) {
        showInfoBulletin("Обновляю...")
        val weakSelf = WeakReference(this)
        controller.refreshSubscription(sub.id) { count, err ->
            val frag = weakSelf.get() ?: return@refreshSubscription
            if (!frag.isAliveForUi()) return@refreshSubscription
            if (err != null) frag.showErrorBulletin(err)
            else frag.showSuccessBulletin("+$count")
        }
    }
}
