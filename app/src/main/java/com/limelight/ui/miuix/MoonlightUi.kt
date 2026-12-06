package com.limelight.ui.miuix

import android.app.Activity
import android.app.Dialog
import android.os.Build
import android.graphics.drawable.ColorDrawable
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.limelight.R
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.squircle.LocalSquircleEnabled
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

internal fun ComponentActivity.showPage(
    onBackWithoutPreview: (() -> Unit)? = null,
    previewPreviousPage: Boolean = false,
    canPreviewBack: () -> Boolean = { true },
    content: @Composable () -> Unit,
) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.isNavigationBarContrastEnforced = false
    setContent {
        MoonlightTheme {
            val options = LocalInterfaceOptions.current
            val dark = options.mode.fixedDark ?: isSystemInDarkTheme()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            val allowPreview = canPreviewBack()
            if (onBackWithoutPreview != null) {
                BackHandler(enabled = !options.predictiveBack || !allowPreview, onBack = onBackWithoutPreview)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && previewPreviousPage) {
                PredictiveActivityBack(
                    activity = this,
                    enabled = !isTaskRoot && options.predictiveBack && allowPreview,
                    style = options.backStyle,
                    onBack = onBackWithoutPreview ?: ::finish,
                    content = content,
                )
            } else {
                content()
            }
        }
    }
}

@Composable
internal fun MoonlightTheme(
    options: InterfaceOptions = rememberInterfaceOptions(),
    content: @Composable () -> Unit,
) {
    val mode = when (options.mode) {
        AppearanceMode.System -> if (options.dynamicColors) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
        AppearanceMode.Light -> if (options.dynamicColors) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        AppearanceMode.Dark -> if (options.dynamicColors) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
    }
    val keyColor = options.themeColor.color
    val controller = remember(mode, keyColor) {
        ThemeController(mode, keyColor = keyColor)
    }
    CompositionLocalProvider(
        LocalInterfaceOptions provides options,
        LocalSquircleEnabled provides true,
    ) {
        MiuixTheme(controller = controller, content = content)
    }
}

@Composable
internal fun MoonlightPage(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    scrollHaptics: Boolean = false,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val surface = MiuixTheme.colorScheme.surface
    val options = LocalInterfaceOptions.current
    val backdrop = if (options.blur && isRuntimeShaderSupported()) {
        rememberLayerBackdrop(backgroundColor = surface)
    } else null
    val scrollBehavior = MiuixScrollBehavior()
    val expandable = LocalConfiguration.current.screenWidthDp < 600
    val uniformBackdrop = if (options.progressiveTopBarBlur) null else backdrop
    val scrolled by remember(scrollBehavior) {
        derivedStateOf { scrollBehavior.state.contentOffset < -1f }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        floatingActionButton = floatingActionButton,
        topBar = {
            Box {
                if (uniformBackdrop != null) {
                    val opacity = animateFloatAsState(if (scrolled) 1f else 0f, label = "top bar blur opacity")
                    Box(
                        Modifier.matchParentSize()
                            .graphicsLayer { alpha = opacity.value }
                            .textureBlur(
                                backdrop = uniformBackdrop,
                                shape = RectangleShape,
                                blurRadius = 25f,
                                colors = BlurDefaults.blurColors(
                                    blendColors = listOf(BlendColorEntry(color = surface.copy(alpha = 0.8f))),
                                ),
                                enabled = opacity.value > 0f,
                            ),
                    )
                }
                GlassTopAppBar(
                    title = title,
                    isContentScrolled = scrolled,
                    backdrop = backdrop,
                    expandable = expandable,
                    progressiveBlur = options.progressiveTopBarBlur,
                    scrollBehavior = scrollBehavior,
                    backgroundAlpha = { if (uniformBackdrop == null) 1f else 0f },
                    navigationIcon = {
                        if (onBack != null) {
                            TopBarIconButton(MiuixIcons.Symbol.ChevronBackward, stringResource(R.string.miuix_back), onBack)
                        }
                    },
                    actions = { actions() },
                )
            }
        },
    ) { insets ->
        val source = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier
        val haptics = if (scrollHaptics) Modifier.scrollEndHaptic() else Modifier
        Box(Modifier.fillMaxSize().then(haptics).nestedScroll(scrollBehavior.nestedScrollConnection).then(source)) {
            CompositionLocalProvider(LocalPageBackdrop provides backdrop) {
                content(insets)
            }
        }
    }
}

internal val LocalPageBackdrop = compositionLocalOf<Backdrop?> { null }

@Composable
internal fun TopBarIconButton(symbol: VariableSymbol, label: String, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val overlay = GlassTopAppBarDefaults.buttonPressedOverlay()
    val pressProgress = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(if (pressed) 80 else 160),
        label = "top bar button press feedback",
    )
    GlassIconButton(
        onClick = onClick,
        // Observe the press without interfering with GlassIconButton's own click handling.
        modifier = Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                try {
                    waitForUpOrCancellation()
                } finally {
                    pressed = false
                }
            }
        },
    ) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                val alpha = overlay.alpha * pressProgress.value
                if (alpha > 0f) drawCircle(overlay.copy(alpha = alpha))
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                rememberSymbolPainter(symbol),
                label,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
internal fun PageIcon(symbol: VariableSymbol, label: String, action: () -> Unit) {
    IconButton(onClick = action, modifier = Modifier.size(42.dp)) {
        Icon(rememberSymbolPainter(symbol), label, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun DialogButtons(
    positive: String,
    onPositive: () -> Unit,
    negative: String? = null,
    onNegative: () -> Unit = {},
    enabled: Boolean = true
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (negative != null) {
            TextButton(negative, onClick = onNegative, minHeight = 48.dp, modifier = Modifier.weight(1f))
        }
        TextButton(
            positive,
            onClick = onPositive,
            enabled = enabled,
            minHeight = 48.dp,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.textButtonColorsPrimary(),
        )
    }
}

class MenuAction(val id: Int, val title: String)

object MiuixPopups {
    @JvmStatic
    @Suppress("DEPRECATION")
    fun menu(
        activity: Activity,
        title: String,
        actions: List<MenuAction>,
        onSelected: java.util.function.Consumer<MenuAction>,
        onDismiss: Runnable? = null
    ): Dialog = show(
        activity,
        onDismiss,
        prepareWindow = { window ->
            window.setWindowAnimations(0)
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
            window.attributes = window.attributes.apply {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            val parentBars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = parentBars.isAppearanceLightStatusBars
                isAppearanceLightNavigationBars = parentBars.isAppearanceLightNavigationBars
            }
        },
    ) { close ->
        OverlayDialog(
            show = true,
            title = title,
            modifier = Modifier.clipMenuPanelToSafeHeight(),
            onDismissRequest = close,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        actions.forEach { action ->
                            ArrowPreference(
                                title = action.title,
                                onClick = { close(); onSelected.accept(action) },
                            )
                        }
                    }
                }
                TextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = close,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    @JvmStatic
    fun message(
        activity: Activity,
        title: String,
        message: String,
        positive: String,
        negative: String?,
        onPositive: Runnable,
        onNegative: Runnable?,
        dismissible: Boolean
    ): Dialog = show(activity) { close ->
        OverlayDialog(show = true, title = title, onDismissRequest = { if (dismissible) close() }) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(message, Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()))
                DialogButtons(
                    positive = positive,
                    onPositive = { close(); onPositive.run() },
                    negative = negative,
                    onNegative = { close(); onNegative?.run() },
                )
            }
        }
    }.apply { setCancelable(dismissible) }

    internal fun show(
        activity: Activity,
        onDismiss: Runnable? = null,
        prepareWindow: (Window) -> Unit = {},
        content: @Composable (() -> Unit) -> Unit
    ): ComponentDialog {
        val dialog = ComponentDialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val compose = ComposeView(activity).apply {
            setContent { MoonlightTheme { Scaffold(containerColor = Color.Transparent) { content(dialog::dismiss) } } }
        }
        dialog.setContentView(compose)
        dialog.setCanceledOnTouchOutside(false)
        onDismiss?.let { callback -> dialog.setOnDismissListener { callback.run() } }
        dialog.window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        dialog.window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.let(prepareWindow)
        if (!activity.isFinishing && !activity.isDestroyed) {
            dialog.show()
            dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        }
        return dialog
    }
}

@Composable
private fun Modifier.clipMenuPanelToSafeHeight(): Modifier {
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    var panelTop by remember { mutableFloatStateOf(0f) }
    var rootHeight by remember { mutableIntStateOf(0) }
    // The dialog's slide animation moves the panel past its resting inset.
    // Clip only the moving panel so the scrim still covers the system bars.
    return onGloballyPositioned { coordinates ->
        panelTop = coordinates.positionInRoot().y
        rootHeight = coordinates.findRootCoordinates().size.height
    }.drawWithContent {
        val clipTop = (safeInsets.getTop(this) - panelTop).coerceAtLeast(0f)
        val clipBottom = (rootHeight - safeInsets.getBottom(this) - panelTop).coerceAtMost(size.height)
        if (clipTop < clipBottom) {
            clipRect(top = clipTop, bottom = clipBottom) { this@drawWithContent.drawContent() }
        }
    }
}

class MiuixProgress(activity: Activity, title: String, initialMessage: String, onCancel: Runnable?) {
    private val message = mutableStateOf(initialMessage)
    val dialog: Dialog = MiuixPopups.show(activity) { close ->
        val cancel = { if (onCancel != null) { close(); onCancel.run() } }
        OverlayDialog(show = true, title = title, onDismissRequest = cancel) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text(message.value, Modifier.weight(1f))
                }
                if (onCancel != null) {
                    TextButton(stringResource(android.R.string.cancel), onClick = cancel, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }.apply {
        setCancelable(onCancel != null)
        setOnCancelListener { onCancel?.run() }
    }

    fun update(text: String) {
        message.value = text
    }
}
