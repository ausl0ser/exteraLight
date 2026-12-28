/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.docviewer

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.exteragram.messenger.exteralight.ExteraLightStyleConfig
import com.exteragram.messenger.exteralight.compose.ExteraComposeBottomSheet
import com.exteragram.messenger.exteralight.compose.ExteraComposeFragment
import com.exteragram.messenger.exteralight.compose.ExteraIcons
import com.exteragram.messenger.exteralight.compose.ExteraMetricTextStyles
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSection
import com.exteragram.messenger.exteralight.compose.ExteraSegmentedSwitchRow
import com.exteragram.messenger.exteralight.compose.ExteraStatusPill
import com.exteragram.messenger.exteralight.compose.LocalExteraSafeInsets
import com.exteragram.messenger.exteralight.compose.exteraSurface
import com.exteragram.messenger.exteralight.compose.rememberExteraTopBarWindowInsets
import com.exteragram.messenger.utils.chats.ChatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildVars
import org.telegram.messenger.DialogObject
import org.telegram.messenger.FileLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.InternalPathGuard
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MediaController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.FlagSecureReason
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private const val MAX_SEARCH_MATCHES = 50_000
private const val MAX_COPY_ALL_CHARS = 400_000
private const val MAX_UNWRAPPED_LINE_CHARS = 500
private const val SEARCH_DEBOUNCE_MS = 180L

private data class SearchMatch(
    val lineIndex: Int,
    val start: Int,
    val end: Int,
)

private data class SearchIndex(
    val query: String,
    val matchCase: Boolean,
    val matches: List<SearchMatch>,
    val byLine: Map<Int, List<Int>>,
    val capped: Boolean,
)

private sealed interface ViewerUiState {
    data object Loading : ViewerUiState
    data class Ready(val doc: LoadedDocument) : ViewerUiState
    data object Binary : ViewerUiState
    data class Error(val message: String) : ViewerUiState
}

class ExteraDocumentViewerActivity(
    private val messageObject: MessageObject,
    private val file: File,
) : ExteraComposeFragment() {

    override val fallbackTitle: String
        get() = displayFileName

    private val displayFileName: String =
        messageObject.documentName?.takeIf { it.isNotBlank() } ?: file.name

    private val mimeType: String? = messageObject.mimeType

    private val noforwards: Boolean = run {
        val dialogId = messageObject.dialogId
        messageObject.messageOwner.noforwards ||
            DialogObject.isEncryptedDialog(dialogId) ||
            MessagesController.getInstance(messageObject.currentAccount).isPeerNoForwards(dialogId)
    }

    private var flagSecure: FlagSecureReason? = null

    private var viewerState by mutableStateOf<ViewerUiState>(ViewerUiState.Loading)
    private var encodingPreference by mutableStateOf(AUTO_ENCODING_ID)
    private var reloadTick by mutableIntStateOf(0)

    private var fontSizeSp by mutableFloatStateOf(ExteraLightStyleConfig.docViewerFontSizeSp)
    private var wordWrap by mutableStateOf(ExteraLightStyleConfig.docViewerWordWrap)
    private var lineNumbers by mutableStateOf(ExteraLightStyleConfig.docViewerLineNumbers)
    private var monoMode by mutableIntStateOf(ExteraLightStyleConfig.docViewerMonoMode)

    private var searchExpanded by mutableStateOf(false)
    private var searchQuery by mutableStateOf("")
    private var searchMatchCase by mutableStateOf(false)
    private var currentMatchIndex by mutableIntStateOf(0)
    private var searchIndex by mutableStateOf<SearchIndex?>(null)
    private var searching by mutableStateOf(false)

    private var horizontalScrollOffsetPx: Int = 0
    private var pendingScrollToLine: Int? by mutableStateOf(null)
    private var pendingScrollRequestId by mutableIntStateOf(0)
    private var binaryFallbackAttempted = false

    init {
        setCurrentAccount(messageObject.currentAccount)
    }

    companion object {
        @JvmStatic
        fun canOpen(message: MessageObject?): Boolean {
            if (!ExteraLightStyleConfig.nativeDocumentViewerEnabled) return false
            val doc = message?.document ?: return false
            val fileName = FileLoader.getDocumentFileName(doc)
            return DocumentFileLoader.isSupportedDocument(fileName, message.extension, message.mimeType)
        }

        @JvmStatic
        fun shouldOpenDirectlyInChat(message: MessageObject?): Boolean {
            return canOpen(message) && !DocumentFileLoader.isPureMarkdownOrDiffSmall(message)
        }

        @JvmStatic
        fun open(fragment: BaseFragment?, message: MessageObject?): Boolean {
            if (fragment == null || message == null || !canOpen(message)) return false
            val activity = fragment.parentActivity ?: return false
            val file = resolveMessageFile(message) ?: return false
            if (!file.exists() || !file.isFile) return false
            if (InternalPathGuard.isBlockedInternalFile(activity, file)) return false
            return fragment.presentFragment(ExteraDocumentViewerActivity(message, file))
        }

        private fun resolveMessageFile(message: MessageObject): File? {
            val chatPath = ChatUtils.getInstance().getPathToMessage(message)
            if (!chatPath.isNullOrBlank()) {
                val f = File(chatPath)
                if (f.exists() && f.isFile) return f
            }
            val attachPath = message.messageOwner?.attachPath
            if (!attachPath.isNullOrBlank()) {
                val f = File(attachPath)
                if (f.exists() && f.isFile) return f
            }
            val loaderFile = FileLoader.getInstance(message.currentAccount).getPathToMessage(message.messageOwner)
            if (loaderFile != null && loaderFile.exists() && loaderFile.isFile) {
                return loaderFile
            }
            return null
        }
    }

    override fun onResume() {
        super.onResume()
        if (noforwards && flagSecure == null) {
            parentActivity?.window?.let { window ->
                flagSecure = FlagSecureReason(window) { true }
            }
        }
        flagSecure?.attach()
    }

    override fun onBecomeFullyHidden() {
        super.onBecomeFullyHidden()
        flagSecure?.detach()
    }

    override fun onFragmentDestroy() {
        flagSecure?.detach()
        flagSecure = null
        super.onFragmentDestroy()
    }

    override fun onBackPressed(invoked: Boolean): Boolean {
        if (searchExpanded) {
            if (invoked) {
                closeSearch()
            }
            return false
        }
        return super.onBackPressed(invoked)
    }

    override fun isSwipeBackEnabled(event: MotionEvent): Boolean {
        if (!wordWrap && horizontalScrollOffsetPx > 0) {
            return false
        }
        return super.isSwipeBackEnabled(event)
    }

    private fun closeSearch() {
        searchExpanded = false
        searchQuery = ""
        searchIndex = null
        searching = false
        currentMatchIndex = 0
    }

    private fun requestScrollToLine(lineIndexZeroBased: Int) {
        pendingScrollToLine = lineIndexZeroBased.coerceAtLeast(0)
        pendingScrollRequestId++
    }

    private fun shouldUseMonospace(typeInfo: DocumentTypeInfo): Boolean = when (monoMode) {
        ExteraLightStyleConfig.DOC_MONO_ALWAYS -> true
        ExteraLightStyleConfig.DOC_MONO_NEVER -> false
        else -> typeInfo.isCodeLike
    }

    private fun openExternally(finishOnSuccess: Boolean = false): Boolean {
        if (noforwards) return false
        val activity = parentActivity ?: return false
        return try {
            val opened = AndroidUtilities.openForView(messageObject, activity, resourceProvider, false)
            if (opened) {
                if (finishOnSuccess && !isFinishing && !isFinished) {
                    finishFragment(true)
                }
                true
            } else {
                showErrorBulletin(LocaleController.formatString(R.string.NoHandleAppInstalled, mimeType ?: ""))
                false
            }
        } catch (t: Throwable) {
            FileLog.e(t)
            showErrorBulletin(LocaleController.formatString(R.string.NoHandleAppInstalled, mimeType ?: ""))
            false
        }
    }

    private fun copyAllText(doc: LoadedDocument) {
        if (noforwards) return
        if (doc.totalChars > MAX_COPY_ALL_CHARS) {
            showErrorBulletin("Файл слишком большой для копирования целиком — выделите нужный фрагмент")
            return
        }
        val activity = parentActivity ?: return
        try {
            val text = doc.lines.joinToString("\n")
            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            cm.setPrimaryClip(ClipData.newPlainText(displayFileName, text))
            showSuccessBulletin(LocaleController.getString(R.string.TextCopied))
        } catch (t: Throwable) {
            FileLog.e(t)
            showErrorBulletin("Не удалось скопировать текст")
        }
    }

    private fun saveToDownloads() {
        if (noforwards) return
        val activity = parentActivity ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P || BuildVars.NO_SCOPED_STORAGE) &&
            activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            activity.requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 4)
            return
        }
        val list = ArrayList<MessageObject>(1).apply { add(messageObject) }
        MediaController.saveFilesFromMessages(activity, accountInstance, list) { count ->
            if (parentActivity == null || fragmentView == null || isFinished) return@saveFilesFromMessages
            if (count > 0) {
                BulletinFactory.of(this).createDownloadBulletin(BulletinFactory.FileType.UNKNOWN, resourceProvider).show()
            }
        }
    }

    private fun shareFile() {
        if (noforwards) return
        val activity = parentActivity ?: return
        try {
            val shareMime = mimeType?.takeIf { it.isNotBlank() } ?: "text/plain"
            val uri = FileProvider.getUriForFile(activity, ApplicationLoader.getApplicationId() + ".provider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = shareMime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivityForResult(Intent.createChooser(intent, LocaleController.getString(R.string.ShareFile)), 500)
        } catch (t: Throwable) {
            FileLog.e(t)
            showErrorBulletin("Не удалось поделиться файлом")
        }
    }

    private fun showReaderSettingsSheet(doc: LoadedDocument?) {
        showSheet(
            DocumentReaderSettingsSheet(
                fragment = this,
                doc = doc,
                fileName = displayFileName,
                initialFontSize = fontSizeSp,
                initialWordWrap = wordWrap,
                initialLineNumbers = lineNumbers,
                initialMonoMode = monoMode,
                initialEncodingId = encodingPreference,
                onFontSizeChanged = { newSize ->
                    fontSizeSp = newSize
                    ExteraLightStyleConfig.docViewerFontSizeSp = newSize
                },
                onWordWrapChanged = { enabled ->
                    wordWrap = enabled
                    ExteraLightStyleConfig.docViewerWordWrap = enabled
                },
                onLineNumbersChanged = { enabled ->
                    lineNumbers = enabled
                    ExteraLightStyleConfig.docViewerLineNumbers = enabled
                },
                onMonoModeChanged = { mode ->
                    monoMode = mode
                    ExteraLightStyleConfig.docViewerMonoMode = mode
                },
                onEncodingChanged = { encId ->
                    if (encodingPreference != encId) {
                        encodingPreference = encId
                        reloadTick++
                    }
                },
            ),
        )
    }

    private fun showGoToLineSheet(totalLines: Int) {
        if (totalLines <= 0) return
        showSheet(
            GoToLineSheet(
                fragment = this,
                totalLines = totalLines,
                onGoToLine = { lineOneBased ->
                    requestScrollToLine(lineOneBased - 1)
                },
            ),
        )
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content() {
        val scheme = MaterialTheme.colorScheme
        val surfaceTokens = MaterialTheme.exteraSurface
        val listState = rememberLazyListState()
        val hScrollState = rememberScrollState()
        val coroutineScope = rememberCoroutineScope()
        val focusRequester = remember { FocusRequester() }
        var menuExpanded by remember { mutableStateOf(false) }

        val currentOffset = hScrollState.value
        LaunchedEffect(currentOffset) {
            horizontalScrollOffsetPx = currentOffset
        }

        // Load file off the main thread when opened or encoding changes.
        LaunchedEffect(file.absolutePath, encodingPreference, reloadTick) {
            viewerState = ViewerUiState.Loading
            val result = withContext(Dispatchers.IO) {
                DocumentFileLoader.loadDocument(
                    file = file,
                    fileName = displayFileName,
                    mimeType = mimeType,
                    forcedEncodingId = encodingPreference,
                )
            }
            when (result) {
                is LoadResult.Success -> viewerState = ViewerUiState.Ready(result.doc)
                LoadResult.BinaryFile -> {
                    viewerState = ViewerUiState.Binary
                    if (!binaryFallbackAttempted && !noforwards) {
                        binaryFallbackAttempted = true
                        openExternally(finishOnSuccess = true)
                    }
                }
                is LoadResult.Error -> viewerState = ViewerUiState.Error(result.message)
            }
        }

        val readyDoc = (viewerState as? ViewerUiState.Ready)?.doc

        // Asynchronous debounced search.
        LaunchedEffect(searchExpanded, searchQuery, searchMatchCase, readyDoc) {
            val doc = readyDoc
            val q = searchQuery
            if (!searchExpanded || doc == null || q.isEmpty()) {
                searchIndex = null
                searching = false
                currentMatchIndex = 0
                return@LaunchedEffect
            }
            searching = true
            delay(SEARCH_DEBOUNCE_MS)
            val built = withContext(Dispatchers.Default) {
                buildSearchIndex(doc.lines, q, searchMatchCase)
            }
            searchIndex = built
            searching = false
            currentMatchIndex = 0
            built.matches.firstOrNull()?.let { first ->
                listState.scrollToItem(first.lineIndex, scrollOffset = -120)
            }
        }

        // Focus search field when expanded.
        LaunchedEffect(searchExpanded) {
            if (searchExpanded) {
                delay(80)
                runCatching { focusRequester.requestFocus() }
            }
        }

        // Handle explicit go-to-line / top / bottom requests.
        LaunchedEffect(pendingScrollRequestId, readyDoc) {
            val target = pendingScrollToLine ?: return@LaunchedEffect
            val doc = readyDoc ?: return@LaunchedEffect
            if (doc.lines.isEmpty()) return@LaunchedEffect
            val clamped = target.coerceIn(0, doc.lines.lastIndex)
            pendingScrollToLine = null
            listState.animateScrollToItem(clamped)
        }

        val numberFormat = remember { NumberFormat.getIntegerInstance(Locale("ru")) }
        val subtitleText = remember(readyDoc, file.length(), numberFormat) {
            if (readyDoc != null) {
                val sizeStr = AndroidUtilities.formatFileSize(readyDoc.fileSizeBytes)
                val linesStr = numberFormat.format(readyDoc.lines.size)
                "${readyDoc.typeInfo.badge} · $sizeStr · ${readyDoc.activeEncoding.label} · $linesStr стр."
            } else {
                AndroidUtilities.formatFileSize(file.length())
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = surfaceTokens.screenBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = displayFileName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
                        if (readyDoc != null && readyDoc.lines.isNotEmpty()) {
                            if (searchExpanded) {
                                FilledTonalIconButton(
                                    onClick = { closeSearch() },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = scheme.primaryContainer,
                                        contentColor = scheme.onPrimaryContainer,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = ExteraIcons.Search,
                                        contentDescription = LocaleController.getString(R.string.Search),
                                    )
                                }
                            } else {
                                IconButton(onClick = { searchExpanded = true }) {
                                    Icon(
                                        imageVector = ExteraIcons.Search,
                                        contentDescription = LocaleController.getString(R.string.Search),
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { showReaderSettingsSheet(readyDoc) }) {
                            Icon(
                                imageVector = ExteraIcons.Tune,
                                contentDescription = "Настройки чтения",
                            )
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(
                                    imageVector = ExteraIcons.MoreVert,
                                    contentDescription = LocaleController.getString(R.string.AccDescrMoreOptions),
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                if (readyDoc != null && readyDoc.lines.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Перейти к строке…") },
                                        leadingIcon = { Icon(ExteraIcons.FormatListNumbered, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            showGoToLineSheet(readyDoc.lines.size)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("В начало") },
                                        leadingIcon = { Icon(ExteraIcons.KeyboardArrowUp, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            coroutineScope.launch { listState.animateScrollToItem(0) }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("В конец") },
                                        leadingIcon = { Icon(ExteraIcons.KeyboardArrowDown, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            coroutineScope.launch {
                                                listState.animateScrollToItem(readyDoc.lines.lastIndex)
                                            }
                                        },
                                    )
                                }
                                if (!noforwards) {
                                    if (readyDoc != null && readyDoc.lines.isNotEmpty()) {
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                        DropdownMenuItem(
                                            text = { Text("Копировать весь текст") },
                                            leadingIcon = { Icon(ExteraIcons.ContentCopy, contentDescription = null) },
                                            onClick = {
                                                menuExpanded = false
                                                copyAllText(readyDoc)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(LocaleController.getString(R.string.SaveToDownloads)) },
                                        leadingIcon = { Icon(ExteraIcons.Download, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            saveToDownloads()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(LocaleController.getString(R.string.ShareFile)) },
                                        leadingIcon = { Icon(ExteraIcons.Share, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            shareFile()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(LocaleController.getString(R.string.OpenInExternalApp)) },
                                        leadingIcon = { Icon(ExteraIcons.OpenInNew, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            openExternally(finishOnSuccess = false)
                                        },
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = surfaceTokens.topBarContainer,
                        scrolledContainerColor = surfaceTokens.topBarScrolledContainer,
                    ),
                    windowInsets = rememberExteraTopBarWindowInsets(),
                )
            },
        ) { innerPadding ->
            val safeInsets = LocalExteraSafeInsets.current
            val bottomSystemPad = maxOf(
                safeInsets.bottom,
                WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding(),
            )
            val showSearchPill = searchExpanded && readyDoc != null && searchQuery.isNotEmpty()

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Search bar placed in Column above LazyColumn (per M3E fragment rule).
                    AnimatedVisibility(
                        visible = searchExpanded && readyDoc != null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        SearchBarRow(
                            query = searchQuery,
                            matchCase = searchMatchCase,
                            focusRequester = focusRequester,
                            onQueryChange = { searchQuery = it },
                            onToggleCase = { searchMatchCase = !searchMatchCase },
                            onClear = { searchQuery = "" },
                            onClose = { closeSearch() },
                            onSubmit = {
                                val idx = searchIndex
                                if (idx != null && idx.matches.isNotEmpty()) {
                                    val next = (currentMatchIndex + 1) % idx.matches.size
                                    currentMatchIndex = next
                                    val m = idx.matches[next]
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(m.lineIndex, scrollOffset = -120)
                                    }
                                }
                            },
                        )
                    }

                    if (readyDoc != null && readyDoc.truncated) {
                        TruncatedBanner(
                            loadedBytes = readyDoc.loadedBytes,
                            totalBytes = readyDoc.fileSizeBytes,
                            canOpenExternal = !noforwards,
                            onOpenExternal = { openExternally(finishOnSuccess = false) },
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = scheme.outlineVariant.copy(alpha = 0.6f),
                    )

                    when (val state = viewerState) {
                        ViewerUiState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = bottomSystemPad),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    LoadingIndicator(modifier = Modifier.size(48.dp))
                                    Text(
                                        text = "Чтение документа…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        ViewerUiState.Binary -> {
                            StatePlaceholderCard(
                                title = "Бинарный файл",
                                description = if (noforwards) {
                                    "Этот файл не содержит читаемого текста. Сохранение и внешнее открытие ограничены настройками чата."
                                } else {
                                    "Файл не похож на текстовый документ. Вы можете открыть его в подходящем приложении."
                                },
                                primaryActionLabel = if (noforwards) null else LocaleController.getString(R.string.OpenInExternalApp),
                                onPrimaryAction = { openExternally(finishOnSuccess = true) },
                                bottomPadding = bottomSystemPad,
                            )
                        }

                        is ViewerUiState.Error -> {
                            StatePlaceholderCard(
                                title = "Не удалось открыть файл",
                                description = state.message,
                                primaryActionLabel = if (noforwards) null else LocaleController.getString(R.string.OpenInExternalApp),
                                onPrimaryAction = { openExternally(finishOnSuccess = false) },
                                bottomPadding = bottomSystemPad,
                            )
                        }

                        is ViewerUiState.Ready -> {
                            val doc = state.doc
                            if (doc.lines.isEmpty()) {
                                StatePlaceholderCard(
                                    title = "Пустой файл",
                                    description = "В этом документе нет текста (${AndroidUtilities.formatFileSize(doc.fileSizeBytes)}).",
                                    primaryActionLabel = null,
                                    onPrimaryAction = {},
                                    bottomPadding = bottomSystemPad,
                                )
                            } else {
                                val useMono = shouldUseMonospace(doc.typeInfo)
                                val activeMatch = searchIndex?.matches?.getOrNull(currentMatchIndex)
                                val listBottomPad = bottomSystemPad + if (showSearchPill) 80.dp else 20.dp
                                val lineNumberDigits = doc.lines.size.toString().length.coerceAtLeast(2)

                                val textStyle = TextStyle(
                                    fontFamily = if (useMono) FontFamily.Monospace else FontFamily.Default,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.48f).sp,
                                    color = scheme.onSurface,
                                )
                                val lineNumberStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (fontSizeSp * 0.84f).coerceAtLeast(9.5f).sp,
                                    lineHeight = (fontSizeSp * 1.48f).sp,
                                    fontFeatureSettings = "tnum",
                                    color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    textAlign = TextAlign.End,
                                )

                                val measurer = rememberTextMeasurer()
                                val density = LocalDensity.current
                                val gutterWidthDp = remember(lineNumberDigits, fontSizeSp, density.density, density.fontScale) {
                                    val sample = "9".repeat(lineNumberDigits)
                                    val wPx = measurer.measure(sample, style = lineNumberStyle).size.width
                                    with(density) { wPx.toDp() } + 16.dp
                                }

                                val listContent: @Composable (Modifier) -> Unit = { listModifier ->
                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(top = 8.dp, bottom = listBottomPad),
                                        modifier = listModifier,
                                    ) {
                                        items(
                                            count = doc.lines.size,
                                            key = { it },
                                        ) { index ->
                                            val lineText = doc.lines[index]
                                            val matchIndices = searchIndex?.byLine?.get(index)
                                            val isCurrentMatchLine = activeMatch?.lineIndex == index
                                            val dividerColor = scheme.outlineVariant.copy(alpha = 0.45f)

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(
                                                        if (isCurrentMatchLine) {
                                                            scheme.primaryContainer.copy(alpha = 0.28f)
                                                        } else {
                                                            scheme.surface.copy(alpha = 0f)
                                                        },
                                                    )
                                                    .drawBehind {
                                                        if (lineNumbers) {
                                                            val x = gutterWidthDp.toPx()
                                                            drawLine(
                                                                color = dividerColor,
                                                                start = Offset(x, 0f),
                                                                end = Offset(x, size.height),
                                                                strokeWidth = 1.dp.toPx(),
                                                            )
                                                        }
                                                    }
                                                    .padding(vertical = 1.dp),
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                if (lineNumbers) {
                                                    DisableSelection {
                                                        Box(
                                                            modifier = Modifier
                                                                .width(gutterWidthDp)
                                                                .padding(start = 8.dp, end = 8.dp),
                                                            contentAlignment = Alignment.TopEnd,
                                                        ) {
                                                            Text(
                                                                text = (index + 1).toString(),
                                                                style = lineNumberStyle,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                            )
                                                        }
                                                    }
                                                }

                                                val rendered = remember(
                                                    lineText,
                                                    matchIndices,
                                                    currentMatchIndex,
                                                    searchIndex?.matches,
                                                    scheme.primary,
                                                    scheme.onPrimary,
                                                    scheme.primaryContainer,
                                                    scheme.onPrimaryContainer,
                                                ) {
                                                    if (matchIndices.isNullOrEmpty() || searchIndex == null) {
                                                        null
                                                    } else {
                                                        val allMatches = searchIndex!!.matches
                                                        buildAnnotatedString {
                                                            append(lineText)
                                                            for (mIdx in matchIndices) {
                                                                val m = allMatches[mIdx]
                                                                val isActive = mIdx == currentMatchIndex
                                                                val s = m.start.coerceIn(0, lineText.length)
                                                                val e = m.end.coerceIn(s, lineText.length)
                                                                if (s < e) {
                                                                    addStyle(
                                                                        style = SpanStyle(
                                                                            background = if (isActive) scheme.primary else scheme.primaryContainer,
                                                                            color = if (isActive) scheme.onPrimary else scheme.onPrimaryContainer,
                                                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                                                        ),
                                                                        start = s,
                                                                        end = e,
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                val horizontalPad = if (lineNumbers) 10.dp else 16.dp
                                                if (rendered != null) {
                                                    Text(
                                                        text = rendered,
                                                        style = textStyle,
                                                        softWrap = wordWrap,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .padding(start = horizontalPad, end = 16.dp),
                                                    )
                                                } else {
                                                    Text(
                                                        text = lineText,
                                                        style = textStyle,
                                                        softWrap = wordWrap,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .padding(start = horizontalPad, end = 16.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                val wrappedContainer: @Composable (@Composable (Modifier) -> Unit) -> Unit = { body ->
                                    if (wordWrap) {
                                        body(Modifier.fillMaxSize())
                                    } else {
                                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                            val charWidthDp = remember(useMono, fontSizeSp, density.density, density.fontScale) {
                                                val sample = if (useMono) "M" else "W"
                                                val px = measurer.measure(sample, style = textStyle).size.width
                                                with(density) { px.toDp() }.coerceAtLeast(6.dp)
                                            }
                                            val cappedChars = doc.maxLineLength.coerceIn(20, MAX_UNWRAPPED_LINE_CHARS)
                                            val estimatedContentWidth = charWidthDp * cappedChars +
                                                (if (lineNumbers) gutterWidthDp + 12.dp else 16.dp) + 32.dp
                                            val canvasWidth = maxOf(maxWidth, estimatedContentWidth)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .horizontalScroll(hScrollState),
                                            ) {
                                                body(
                                                    Modifier
                                                        .width(canvasWidth)
                                                        .fillMaxHeight(),
                                                )
                                            }
                                        }
                                    }
                                }

                                if (noforwards) {
                                    wrappedContainer(listContent)
                                } else {
                                    SelectionContainer {
                                        wrappedContainer(listContent)
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating M3E search navigation pill.
                AnimatedVisibility(
                    visible = showSearchPill,
                    enter = fadeIn() + scaleIn(initialScale = 0.85f),
                    exit = fadeOut() + scaleOut(targetScale = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottomSystemPad + 16.dp, start = 16.dp, end = 16.dp),
                ) {
                    val idx = searchIndex
                    val total = idx?.matches?.size ?: 0
                    val counterText = when {
                        searching -> "Поиск…"
                        total == 0 -> "Не найдено"
                        idx?.capped == true -> "${numberFormat.format(currentMatchIndex + 1)} / ${numberFormat.format(total)}+"
                        else -> "${numberFormat.format(currentMatchIndex + 1)} / ${numberFormat.format(total)}"
                    }
                    Surface(
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh,
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        ) {
                            Text(
                                text = counterText,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (total == 0 && !searching) scheme.error else scheme.onSurface,
                                maxLines = 1,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    if (idx != null && total > 0) {
                                        val prev = if (currentMatchIndex - 1 < 0) total - 1 else currentMatchIndex - 1
                                        currentMatchIndex = prev
                                        val m = idx.matches[prev]
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(m.lineIndex, scrollOffset = -120)
                                        }
                                    }
                                },
                                enabled = total > 1,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.KeyboardArrowUp,
                                    contentDescription = "Предыдущее",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (idx != null && total > 0) {
                                        val next = (currentMatchIndex + 1) % total
                                        currentMatchIndex = next
                                        val m = idx.matches[next]
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(m.lineIndex, scrollOffset = -120)
                                        }
                                    }
                                },
                                enabled = total > 1,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = ExteraIcons.KeyboardArrowDown,
                                    contentDescription = "Следующее",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildSearchIndex(
    lines: List<String>,
    query: String,
    matchCase: Boolean,
): SearchIndex {
    val matches = ArrayList<SearchMatch>(64)
    val byLine = HashMap<Int, MutableList<Int>>()
    val needle = if (matchCase) query else query.lowercase(Locale.ROOT)
    val needleLen = needle.length
    var capped = false

    outer@ for (lineIdx in lines.indices) {
        val rawLine = lines[lineIdx]
        if (rawLine.length < needleLen) continue
        val haystack = if (matchCase) rawLine else rawLine.lowercase(Locale.ROOT)
        var searchFrom = 0
        while (searchFrom <= haystack.length - needleLen) {
            val found = haystack.indexOf(needle, startIndex = searchFrom)
            if (found < 0) break
            val mIdx = matches.size
            matches.add(SearchMatch(lineIdx, found, found + needleLen))
            byLine.getOrPut(lineIdx) { ArrayList(2) }.add(mIdx)
            if (matches.size >= MAX_SEARCH_MATCHES) {
                capped = true
                break@outer
            }
            searchFrom = found + maxOf(needleLen, 1)
        }
    }
    return SearchIndex(
        query = query,
        matchCase = matchCase,
        matches = matches,
        byLine = byLine,
        capped = capped,
    )
}

@Composable
private fun SearchBarRow(
    query: String,
    matchCase: Boolean,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onToggleCase: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
    onSubmit: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh,
            modifier = Modifier
                .weight(1f)
                .height(44.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
            ) {
                Icon(
                    imageVector = ExteraIcons.Search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Поиск по тексту…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = ExteraIcons.Close,
                            contentDescription = "Очистить",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        FilterChip(
            selected = matchCase,
            onClick = onToggleCase,
            label = {
                Text(
                    text = "Aa",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            },
            shape = CircleShape,
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = scheme.primaryContainer,
                selectedLabelColor = scheme.onPrimaryContainer,
            ),
            modifier = Modifier.height(40.dp),
        )

        IconButton(
            onClick = onClose,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = ExteraIcons.Close,
                contentDescription = "Закрыть поиск",
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun TruncatedBanner(
    loadedBytes: Long,
    totalBytes: Long,
    canOpenExternal: Boolean,
    onOpenExternal: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = ExteraIcons.Info,
                contentDescription = null,
                tint = scheme.onTertiaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Показаны первые ${AndroidUtilities.formatFileSize(loadedBytes)} из ${AndroidUtilities.formatFileSize(totalBytes)}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
            if (canOpenExternal) {
                FilledTonalButton(
                    onClick = onOpenExternal,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Text(
                        text = "Открыть в…",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatePlaceholderCard(
    title: String,
    description: String,
    primaryActionLabel: String?,
    onPrimaryAction: () -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, bottom = bottomPadding),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.exteraSurface.cardContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .background(scheme.secondaryContainer, RoundedCornerShape(18.dp)),
                ) {
                    Icon(
                        imageVector = ExteraIcons.Description,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (!primaryActionLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(onClick = onPrimaryAction) {
                        Icon(
                            imageVector = ExteraIcons.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(primaryActionLabel)
                    }
                }
            }
        }
    }
}

private class DocumentReaderSettingsSheet(
    fragment: BaseFragment,
    private val doc: LoadedDocument?,
    private val fileName: String,
    initialFontSize: Float,
    initialWordWrap: Boolean,
    initialLineNumbers: Boolean,
    initialMonoMode: Int,
    initialEncodingId: String,
    private val onFontSizeChanged: (Float) -> Unit,
    private val onWordWrapChanged: (Boolean) -> Unit,
    private val onLineNumbersChanged: (Boolean) -> Unit,
    private val onMonoModeChanged: (Int) -> Unit,
    private val onEncodingChanged: (String) -> Unit,
) : ExteraComposeBottomSheet(fragment, needFocus = false) {

    private var fontSize by mutableFloatStateOf(initialFontSize)
    private var wordWrap by mutableStateOf(initialWordWrap)
    private var lineNumbers by mutableStateOf(initialLineNumbers)
    private var monoMode by mutableIntStateOf(initialMonoMode)
    private var encodingId by mutableStateOf(initialEncodingId)

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
    @Composable
    override fun SheetContent() {
        val scheme = MaterialTheme.colorScheme
        val scrollState = rememberScrollState()
        val numberFormat = remember { NumberFormat.getIntegerInstance(Locale("ru")) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .background(scheme.primaryContainer, RoundedCornerShape(14.dp)),
                ) {
                    Icon(
                        imageVector = ExteraIcons.Tune,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Настройки чтения",
                        style = MaterialTheme.typography.titleLarge,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (doc != null) {
                    ExteraStatusPill(
                        text = doc.typeInfo.badge,
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                    )
                }
            }

            if (doc != null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.exteraSurface.cardContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MetaStat("Размер", AndroidUtilities.formatFileSize(doc.fileSizeBytes))
                        MetaStat("Строк", numberFormat.format(doc.lines.size))
                        MetaStat("Символов", numberFormat.format(doc.totalChars))
                        MetaStat("Кодировка", doc.activeEncoding.label)
                    }
                }
            }

            // Font size controls
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.exteraSurface.cardContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Размер шрифта",
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val next = (fontSize - 1f).coerceIn(
                                        ExteraLightStyleConfig.DOC_FONT_SIZE_MIN,
                                        ExteraLightStyleConfig.DOC_FONT_SIZE_MAX,
                                    )
                                    fontSize = next
                                    onFontSizeChanged(next)
                                },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Text("A−", style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                text = "${fontSize.roundToInt()} sp",
                                style = ExteraMetricTextStyles.badge.copy(fontSize = 13.sp),
                                color = scheme.primary,
                            )
                            FilledTonalIconButton(
                                onClick = {
                                    val next = (fontSize + 1f).coerceIn(
                                        ExteraLightStyleConfig.DOC_FONT_SIZE_MIN,
                                        ExteraLightStyleConfig.DOC_FONT_SIZE_MAX,
                                    )
                                    fontSize = next
                                    onFontSizeChanged(next)
                                },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Text("A+", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Slider(
                        value = fontSize,
                        onValueChange = { v ->
                            val snapped = (v * 2f).roundToInt() / 2f
                            fontSize = snapped
                            onFontSizeChanged(snapped)
                        },
                        valueRange = ExteraLightStyleConfig.DOC_FONT_SIZE_MIN..ExteraLightStyleConfig.DOC_FONT_SIZE_MAX,
                    )
                }
            }

            // Display switches
            ExteraSegmentedSection(title = "Отображение") {
                ExteraSegmentedSwitchRow(
                    title = "Перенос строк",
                    subtitle = "Вписывать длинные строки по ширине экрана",
                    icon = ExteraIcons.WrapText,
                    checked = wordWrap,
                    onCheckedChange = {
                        wordWrap = it
                        onWordWrapChanged(it)
                    },
                    index = 0,
                    count = 2,
                )
                ExteraSegmentedSwitchRow(
                    title = "Номера строк",
                    subtitle = "Колонка нумерации слева от текста",
                    icon = ExteraIcons.FormatListNumbered,
                    checked = lineNumbers,
                    onCheckedChange = {
                        lineNumbers = it
                        onLineNumbersChanged(it)
                    },
                    index = 1,
                    count = 2,
                )
            }

            // Font style segmented row
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Шрифт",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = scheme.primary,
                    modifier = Modifier.padding(start = 4.dp),
                )
                val labels = listOf("Авто", "Моно", "Обычный")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    labels.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = monoMode == idx,
                            onClick = {
                                monoMode = idx
                                onMonoModeChanged(idx)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = labels.size),
                        ) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Encoding chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Кодировка",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = scheme.primary,
                    modifier = Modifier.padding(start = 4.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val autoLabel = doc?.let { "Авто (${it.detectedEncoding.label})" } ?: "Авто"
                    FilterChip(
                        selected = encodingId == AUTO_ENCODING_ID,
                        onClick = {
                            encodingId = AUTO_ENCODING_ID
                            onEncodingChanged(AUTO_ENCODING_ID)
                        },
                        label = { Text(autoLabel, maxLines = 1) },
                    )
                    for (enc in DocumentEncoding.selectableList) {
                        FilterChip(
                            selected = encodingId.equals(enc.id, ignoreCase = true),
                            onClick = {
                                encodingId = enc.id
                                onEncodingChanged(enc.id)
                            },
                            label = { Text(enc.label, maxLines = 1) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { dismiss() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Готово")
            }
        }
    }
}

@Composable
private fun MetaStat(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.SemiBold,
            ),
            color = scheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private class GoToLineSheet(
    fragment: BaseFragment,
    private val totalLines: Int,
    private val onGoToLine: (Int) -> Unit,
) : ExteraComposeBottomSheet(fragment, needFocus = true) {

    private var input by mutableStateOf("")
    private var errorText by mutableStateOf<String?>(null)

    private fun submit() {
        val parsed = input.trim().toIntOrNull()
        if (parsed == null || parsed < 1 || parsed > totalLines) {
            errorText = "Введите число от 1 до $totalLines"
            return
        }
        onGoToLine(parsed)
        dismiss()
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun SheetContent() {
        val scheme = MaterialTheme.colorScheme
        val focusRequester = remember { FocusRequester() }
        val numberFormat = remember { NumberFormat.getIntegerInstance(Locale("ru")) }

        LaunchedEffect(Unit) {
            delay(120)
            runCatching { focusRequester.requestFocus() }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Перейти к строке",
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
            )
            Text(
                text = "Всего строк: ${numberFormat.format(totalLines)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = scheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = input,
                onValueChange = { raw ->
                    input = raw.filter { it.isDigit() }.take(9)
                    errorText = null
                },
                label = { Text("Номер строки (1–$totalLines)") },
                isError = errorText != null,
                supportingText = errorText?.let { msg -> { Text(msg) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onGoToLine(1)
                        dismiss()
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text("Начало", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onGoToLine((totalLines / 2).coerceAtLeast(1))
                        dismiss()
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text("Середина", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onGoToLine(totalLines)
                        dismiss()
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text("Конец", maxLines = 1)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = { dismiss() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(LocaleController.getString(R.string.Cancel))
                }
                Button(
                    onClick = { submit() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Перейти")
                }
            }
        }
    }
}
