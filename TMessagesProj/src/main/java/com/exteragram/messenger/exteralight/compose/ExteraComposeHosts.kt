/*

 This is the source code of exteraLight for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger.exteralight.compose

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import kotlin.math.roundToInt

/**
 * Предоставляет Compose-экранам безопасные отступы системных панелей даже внутри
 * Telegram `BaseFragment` (где `ActionBarLayout` может потреблять insets на родителе).
 */
data class ExteraSafeInsets(
    val top: Dp = 0.dp,
    val bottom: Dp = 0.dp,
    val left: Dp = 0.dp,
    val right: Dp = 0.dp,
)

val LocalExteraSafeInsets = compositionLocalOf { ExteraSafeInsets() }

@Composable
fun rememberExteraContentPadding(
    extraTop: Dp = 0.dp,
    extraBottom: Dp = 16.dp,
    horizontal: Dp = 16.dp,
): PaddingValues {
    val safe = LocalExteraSafeInsets.current
    val navBottom = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
    val effectiveBottom = maxOf(safe.bottom, navBottom) + extraBottom
    return PaddingValues(
        start = horizontal + safe.left,
        top = extraTop,
        end = horizontal + safe.right,
        bottom = effectiveBottom,
    )
}

/**
 * Возвращает [WindowInsets] верхнего безопасного отступа (статус-бар / вырез)
 * для Material 3 `TopAppBar`, размещённого внутри [ExteraComposeFragment].
 */
@Composable
fun rememberExteraTopBarWindowInsets(): WindowInsets {
    val safe = LocalExteraSafeInsets.current
    return WindowInsets(
        left = safe.left,
        top = safe.top,
        right = safe.right,
        bottom = 0.dp,
    )
}

internal class ExteraViewLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private var attached = false

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun onCreate() {
        if (!attached) {
            savedStateController.performAttach()
            savedStateController.performRestore(null)
            attached = true
        }
        if (!lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            moveTo(Lifecycle.State.CREATED)
        }
    }

    fun onStart() = moveTo(Lifecycle.State.STARTED)

    fun onResume() = moveTo(Lifecycle.State.RESUMED)

    fun onPause() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            moveTo(Lifecycle.State.STARTED)
        }
    }

    fun onStop() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            moveTo(Lifecycle.State.CREATED)
        }
    }

    fun onDestroy() = moveTo(Lifecycle.State.DESTROYED)

    private fun moveTo(target: Lifecycle.State) {
        try {
            if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
                lifecycleRegistry.currentState = target
            }
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }
}

/**
 * Базовый фрагмент Telegram, хостящий Jetpack Compose + Material 3 Expressive экран
 * с изолированным per-view [LifecycleOwner] и мостом к [Theme.ResourcesProvider].
 */
abstract class ExteraComposeFragment : BaseFragment(), ViewModelStoreOwner {

    private val internalViewModelStore = ViewModelStore()
    private var viewLifecycleOwner: ExteraViewLifecycleOwner? = null
    private var hostRootView: FrameLayout? = null
    private var fragmentResumed = false
    private var viewsCleared = false
    private var fragmentDestroyed = false
    private var insetsState by mutableStateOf(ExteraSafeInsets())

    override val viewModelStore: ViewModelStore
        get() = internalViewModelStore

    open val usesComposeTopBar: Boolean = true

    protected open val fallbackTitle: String = ""

    override fun isSupportEdgeToEdge(): Boolean = true

    override fun isSwipeBackEnabled(event: MotionEvent): Boolean = true

    override fun isLightStatusBar(): Boolean {
        val surface = Theme.getColor(Theme.key_windowBackgroundWhite, resourceProvider)
        if (surface != 0) {
            return AndroidUtilities.computePerceivedBrightness(surface) >= 0.72f
        }
        return !Theme.isCurrentThemeDark()
    }

    @Composable
    protected abstract fun Content()

    override fun createView(context: Context): View {
        destroyViewLifecycleIfDetached()
        viewsCleared = false
        fragmentDestroyed = false

        if (usesComposeTopBar) {
            actionBar.setAddToContainer(false)
        } else {
            actionBar.setBackButtonImage(R.drawable.ic_ab_back)
            if (fallbackTitle.isNotEmpty()) {
                actionBar.setTitle(fallbackTitle)
            }
            actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
                override fun onItemClick(id: Int) {
                    if (id == -1) finishFragment()
                }
            })
        }

        val owner = ExteraViewLifecycleOwner().also {
            it.onCreate()
            viewLifecycleOwner = it
        }

        val initialTopPx = AndroidUtilities.statusBarHeight.coerceAtLeast(0)
        val initialBottomPx = AndroidUtilities.navigationBarHeight.coerceAtLeast(0)
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        insetsState = ExteraSafeInsets(
            top = (initialTopPx / density).dp,
            bottom = (initialBottomPx / density).dp,
        )

        val root = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(this@ExteraComposeFragment)
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                if (viewLifecycleOwner === owner) {
                    owner.onCreate()
                    owner.onStart()
                    if (fragmentResumed) {
                        owner.onResume()
                    }
                }
            }

            override fun onViewDetachedFromWindow(v: View) {
                owner.onPause()
                if (viewsCleared || fragmentDestroyed) {
                    owner.onDestroy()
                    if (viewLifecycleOwner === owner) {
                        viewLifecycleOwner = null
                    }
                } else {
                    owner.onStop()
                }
            }
        })
        hostRootView = root

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(this@ExteraComposeFragment)
        }
        composeView.setContent {
            val safe = insetsState
            val sysTop = with(LocalDensity.current) {
                WindowInsets.statusBars.getTop(this).toDp()
            }
            val sysBottom = with(LocalDensity.current) {
                WindowInsets.navigationBars.getBottom(this).toDp()
            }
            val mergedInsets = safe.copy(
                top = maxOf(safe.top, sysTop),
                bottom = maxOf(safe.bottom, sysBottom),
            )
            CompositionLocalProvider(LocalExteraSafeInsets provides mergedInsets) {
                ExteraComposeTheme(resourceProvider = resourceProvider) {
                    this@ExteraComposeFragment.Content()
                }
            }
        }

        root.addView(
            composeView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        fragmentView = root
        return root
    }

    override fun onInsets(left: Int, top: Int, right: Int, bottom: Int) {
        val ctx = context ?: parentActivity ?: return
        val density = ctx.resources.displayMetrics.density.coerceAtLeast(1f)
        insetsState = ExteraSafeInsets(
            top = (top.coerceAtLeast(0) / density).dp,
            bottom = (bottom.coerceAtLeast(0) / density).dp,
            left = (left.coerceAtLeast(0) / density).dp,
            right = (right.coerceAtLeast(0) / density).dp,
        )
    }

    override fun onResume() {
        fragmentResumed = true
        super.onResume()
        viewLifecycleOwner?.onResume()
    }

    override fun onPause() {
        fragmentResumed = false
        viewLifecycleOwner?.onPause()
        super.onPause()
    }

    override fun clearViews() {
        viewsCleared = true
        destroyViewLifecycleIfDetached()
        hostRootView = null
        super.clearViews()
    }

    override fun onFragmentDestroy() {
        fragmentDestroyed = true
        fragmentResumed = false
        destroyViewLifecycleIfDetached()
        hostRootView = null
        internalViewModelStore.clear()
        super.onFragmentDestroy()
    }

    private fun destroyViewLifecycleIfDetached() {
        if (hostRootView?.isAttachedToWindow != true) {
            viewLifecycleOwner?.onPause()
            viewLifecycleOwner?.onDestroy()
            viewLifecycleOwner = null
        }
    }

    protected fun navigateBack() {
        finishFragment()
    }

    protected fun openFragment(fragment: BaseFragment) {
        presentFragment(fragment)
    }

    protected fun showSheet(dialog: android.app.Dialog) {
        showDialog(dialog)
    }

    protected fun showSuccessBulletin(text: CharSequence) {
        if (isFinished || fragmentView == null || parentActivity == null) return
        BulletinFactory.of(this).createSuccessBulletin(text).show()
    }

    protected fun showErrorBulletin(text: CharSequence) {
        if (isFinished || fragmentView == null || parentActivity == null) return
        BulletinFactory.of(this).createErrorBulletin(text).show()
    }

    protected fun showInfoBulletin(text: CharSequence) {
        if (isFinished || fragmentView == null || parentActivity == null) return
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, text).show()
    }
}

/**
 * Базовый [Dialog]-хост в стиле Material 3 Expressive BottomSheet для Jetpack Compose.
 * Заменяет нестабильное измерение Telegram `BottomSheet.ContainerView` с `ComposeView`
 * на полноэкранный прозрачный [Dialog] со scrim-затемнением, анимацией выезда M3E и свайпом вниз.
 */
abstract class ExteraComposeBottomSheet(
    protected val hostFragment: BaseFragment,
    private val needFocus: Boolean = false,
) : Dialog(
    hostFragment.parentActivity ?: hostFragment.context ?: ApplicationLoader.applicationContext,
    R.style.TransparentDialogNoAnimation,
), ViewModelStoreOwner {

    private val internalViewModelStore = ViewModelStore()
    private val sheetLifecycle = ExteraViewLifecycleOwner()
    private var rootContainer: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var recomposeTick by mutableIntStateOf(0)
    private var dismissPending = false

    override val viewModelStore: ViewModelStore
        get() = internalViewModelStore

    @Composable
    protected abstract fun SheetContent()

    protected fun requestRecompose() {
        recomposeTick++
    }

    override fun show() {
        if (hostFragment.isFinished || hostFragment.parentActivity == null) return
        try {
            super.show()
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setCancelable(true)
        setCanceledOnTouchOutside(true)

        window?.let { win ->
            win.setWindowAnimations(0)
            win.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            if (Build.VERSION.SDK_INT >= 30) {
                win.setDecorFitsSystemWindows(false)
            }
            win.statusBarColor = android.graphics.Color.TRANSPARENT
            win.navigationBarColor = android.graphics.Color.TRANSPARENT
            win.attributes = win.attributes.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.MATCH_PARENT
                gravity = Gravity.BOTTOM
                if (needFocus) {
                    softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                } else {
                    flags = flags or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                }
                if (Build.VERSION.SDK_INT >= 28) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            AndroidUtilities.setLightNavigationBar(
                this,
                !ExteraThemeBridge.isDarkTheme(hostFragment.resourceProvider),
            )
        }

        sheetLifecycle.onCreate()
        attachTreeOwnersToDecor()

        val ctx = context
        val container = FrameLayout(ctx).apply {
            setViewTreeLifecycleOwner(sheetLifecycle)
            setViewTreeSavedStateRegistryOwner(sheetLifecycle)
            setViewTreeViewModelStoreOwner(this@ExteraComposeBottomSheet)
        }
        container.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                attachTreeOwnersToDecor()
                sheetLifecycle.onCreate()
                sheetLifecycle.onStart()
                sheetLifecycle.onResume()
            }

            override fun onViewDetachedFromWindow(v: View) {
                sheetLifecycle.onPause()
                sheetLifecycle.onDestroy()
                internalViewModelStore.clear()
            }
        })

        val cv = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(sheetLifecycle)
            setViewTreeSavedStateRegistryOwner(sheetLifecycle)
            setViewTreeViewModelStoreOwner(this@ExteraComposeBottomSheet)
        }

        container.addView(
            cv,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        rootContainer = container
        composeView = cv

        setContentView(
            container,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        attachTreeOwnersToDecor()

        cv.setContent {
            @Suppress("UNUSED_VARIABLE")
            val tick = recomposeTick
            val bottomPad = with(LocalDensity.current) {
                if (WindowInsets.ime.getBottom(this) > 0) {
                    0.dp
                } else {
                    maxOf(
                        WindowInsets.navigationBars.getBottom(this).toDp(),
                        (AndroidUtilities.navigationBarHeight.coerceAtLeast(0) / density).dp,
                    )
                }
            }
            ExteraComposeTheme(resourceProvider = hostFragment.resourceProvider) {
                SheetScaffoldContainer(
                    bottomPad = bottomPad,
                    onDismiss = { dismiss() },
                ) {
                    this@ExteraComposeBottomSheet.SheetContent()
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun SheetScaffoldContainer(
        bottomPad: Dp,
        onDismiss: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        var visible by remember { mutableStateOf(false) }
        var closing by remember { mutableStateOf(false) }
        val requestClose = remember(onDismiss) {
            {
                if (!closing) {
                    closing = true
                    visible = false
                }
            }
        }
        LaunchedEffect(closing) {
            if (closing) {
                delay(160L)
                onDismiss()
            }
        }
        var dragOffsetPx by remember { mutableFloatStateOf(0f) }
        val scrimAlpha by animateFloatAsState(
            targetValue = if (visible) 0.52f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "sheetScrim",
        )
        val dismissThresholdPx = with(LocalDensity.current) { 120.dp.toPx() }
        val maxHeightDp = (LocalConfiguration.current.screenHeightDp * 0.88f).dp
        val sheetNestedScroll = remember(dismissThresholdPx, requestClose) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (dragOffsetPx > 0f && available.y < 0f) {
                        val next = (dragOffsetPx + available.y).coerceAtLeast(0f)
                        val consumedY = next - dragOffsetPx
                        dragOffsetPx = next
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source == NestedScrollSource.UserInput && available.y > 0f) {
                        dragOffsetPx = (dragOffsetPx + available.y).coerceAtLeast(0f)
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (dragOffsetPx > 0f) {
                        if (dragOffsetPx > dismissThresholdPx || available.y > 900f) {
                            requestClose()
                        } else {
                            dragOffsetPx = 0f
                        }
                        return available
                    }
                    return Velocity.Zero
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    if (dragOffsetPx > 0f) {
                        if (dragOffsetPx > dismissThresholdPx) {
                            requestClose()
                        } else {
                            dragOffsetPx = 0f
                        }
                    }
                    return Velocity.Zero
                }
            }
        }

        LaunchedEffect(Unit) {
            visible = true
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = requestClose,
                    ),
            )

            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                ) { it } + fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                exit = slideOutVertically(
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                ) { it } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 2.dp,
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeightDp)
                        .imePadding()
                        .offset { IntOffset(0, dragOffsetPx.roundToInt()) }
                        .nestedScroll(sheetNestedScroll)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    CompositionLocalProvider(
                        LocalExteraSafeInsets provides ExteraSafeInsets(bottom = bottomPad),
                    ) {
                        content()
                    }
                }
            }
        }
    }

    private fun attachTreeOwnersToDecor() {
        window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(sheetLifecycle)
            decor.setViewTreeSavedStateRegistryOwner(sheetLifecycle)
            decor.setViewTreeViewModelStoreOwner(this)
        }
        rootContainer?.let { container ->
            container.setViewTreeLifecycleOwner(sheetLifecycle)
            container.setViewTreeSavedStateRegistryOwner(sheetLifecycle)
            container.setViewTreeViewModelStoreOwner(this)
        }
    }

    override fun dismiss() {
        if (dismissPending) return
        dismissPending = true
        val host = rootContainer
        if (host != null && host.isAttachedToWindow) {
            host.post {
                try {
                    super.dismiss()
                } catch (t: Throwable) {
                    FileLog.e(t)
                }
            }
        } else {
            try {
                super.dismiss()
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        attachTreeOwnersToDecor()
        sheetLifecycle.onStart()
        sheetLifecycle.onResume()
    }

    override fun onStop() {
        if (rootContainer?.isAttachedToWindow != true) {
            sheetLifecycle.onPause()
            sheetLifecycle.onDestroy()
            internalViewModelStore.clear()
        }
        super.onStop()
    }

    protected fun hostActivity(): Activity? = hostFragment.parentActivity
}
