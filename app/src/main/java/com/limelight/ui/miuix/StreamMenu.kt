package com.limelight.ui.miuix

import androidx.core.content.edit

import android.app.Activity
import android.app.Dialog
import android.view.KeyEvent as AndroidKeyEvent
import android.view.WindowInsets.Type.systemBars
import android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
import android.view.WindowManager
import android.content.Context
import android.view.animation.AnimationUtils
import androidx.activity.addCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.limelight.R
import com.limelight.binding.input.virtual_controller.VirtualController.ControllerMode
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode
import com.limelight.preferences.StreamDisplaySettings
import com.limelight.preferences.StreamPerformanceBarOptions
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.DigitalStatistics
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.GameConsole
import top.yukonga.miuix.kmp.icon.symbol.Keyboard
import top.yukonga.miuix.kmp.icon.symbol.Mouse
import top.yukonga.miuix.kmp.icon.symbol.Power
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.icon.symbol.ScreenSize
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.function.Consumer
import java.util.function.Predicate
import kotlin.math.roundToInt

private val streamMenuFadeIn = tween<Float>(83, delayMillis = 50, easing = LinearEasing)
private val streamMenuFadeOut = tween<Float>(83, delayMillis = 35, easing = LinearEasing)

@Composable
internal fun rememberSidebarEasing(): Easing {
    val context = LocalContext.current
    return remember(context) {
        val interpolator = AnimationUtils.loadInterpolator(context, android.R.interpolator.fast_out_extra_slow_in)
        Easing { interpolator.getInterpolation(it) }
    }
}

@Composable
internal fun rememberSidebarMotion(
    visible: Boolean,
    exitDirection: Int = 1,
    onHidden: () -> Unit,
): Modifier {
    val offset = remember { Animatable(1f) }
    val opacity = remember { Animatable(0f) }
    val slideSpec = tween<Float>(450, easing = rememberSidebarEasing())
    val notifyHidden by rememberUpdatedState(onHidden)
    LaunchedEffect(visible) {
        val slide = launch { offset.animateTo(if (visible) 0f else 1f, slideSpec) }
        if (visible) {
            opacity.animateTo(1f, streamMenuFadeIn)
        } else {
            if (opacity.value > 0f) opacity.animateTo(0f, streamMenuFadeOut)
            // Once transparent, remove the sidebar so input can resume.
            slide.cancelAndJoin()
            offset.snapTo(1f)
            notifyHidden()
        }
    }
    return Modifier.graphicsLayer {
        translationX = minOf(size.width, 96.dp.toPx()) * offset.value * exitDirection
        alpha = opacity.value
    }
}

object StreamMenu {
    enum class Action(val touchscreenMode: TouchscreenMode? = null) {
        Dismiss, Keyboard, VirtualKeyboard, EditVirtualKeyboard, Statistics, Controls, Disconnect,
        ControlLayout, MoveControls, ResizeControls, SaveControls,
        MouseMode, Display, ApplyDisplay, FullKeyboard, Zoom, Appearance,
        NativeTouch(TouchscreenMode.NATIVE_TOUCH),
        TouchDirectMouse(TouchscreenMode.DIRECT_MOUSE),
        TouchTrackpad(TouchscreenMode.TRACKPAD),
        DisableMouseAndTouch(TouchscreenMode.DISABLED),
        TouchSwappedMouse(TouchscreenMode.SWAPPED_MOUSE),
        TrackpadMove(TouchscreenMode.TRACKPAD_MOVE),
        TrackpadLeftClick(TouchscreenMode.TRACKPAD_LEFT_CLICK),
        TrackpadGestures(TouchscreenMode.TRACKPAD_GESTURES),
        RelativeMouse, AbsoluteMouse,
    }

    @JvmStatic
    fun show(
        activity: Activity,
        zoomModeEnabled: Boolean,
        appName: String?,
        statisticsVisible: Boolean,
        controlsVisible: Boolean,
        controlsMode: ControllerMode,
        virtualKeyboardVisible: Boolean,
        touchscreenMode: TouchscreenMode,
        nativeTouchSupported: Boolean,
        absoluteMouseMode: Boolean,
        inputPreferences: PreferenceConfiguration,
        displaySettings: StreamDisplaySettings,
        adaptiveBitrate: Boolean,
        onDisplayApply: Consumer<StreamDisplaySettings>,
        performanceBar: StreamPerformanceBarOptions,
        onPerformanceBarChange: Consumer<StreamPerformanceBarOptions>,
        closeForAction: Predicate<Action>,
        onClosed: Consumer<Action>,
    ): Dialog {
        var action = Action.Dismiss
        var pendingDisplaySettings: StreamDisplaySettings? = null
        var closingAction by mutableStateOf<Action?>(null)
        fun requestClose(selected: Action) {
            if (closingAction == null) closingAction = selected
        }
        val blurWindow = StreamMenuBlurWindow(activity).apply { show() }

        return MiuixPopups.show(
            activity,
            onDismiss = {
                blurWindow.dismiss()
                onClosed.accept(action)
                if (action == Action.ApplyDisplay) {
                    pendingDisplaySettings?.let(onDisplayApply::accept)
                }
            },
            prepareWindow = { window ->
                window.setWindowAnimations(0)
                if (useHyperOsWideColor(activity)) {
                    window.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
                }
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                if (!activity.isInMultiWindowMode) {
                    window.insetsController?.apply {
                        systemBarsBehavior = BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(systemBars())
                    }
                }
            },
        ) { close ->
            var showStatistics by remember { mutableStateOf(statisticsVisible) }
            var barOptions by remember { mutableStateOf(performanceBar) }
            var showControls by remember { mutableStateOf(controlsVisible) }
            var layoutMode by remember { mutableStateOf(controlsMode) }
            var showVirtualKeyboard by remember { mutableStateOf(virtualKeyboardVisible) }
            var touchMode by remember { mutableStateOf(touchscreenMode) }
            var absoluteMouse by remember { mutableStateOf(absoluteMouseMode) }
            val motion = rememberSidebarMotion(visible = closingAction == null) {
                action = closingAction ?: return@rememberSidebarMotion
                close()
            }
            StreamMenuPanel(
                appName, showStatistics, showControls, layoutMode, showVirtualKeyboard,
                touchscreenMode = touchMode, nativeTouchSupported = nativeTouchSupported,
                absoluteMouseMode = absoluteMouse,
                inputPreferences = inputPreferences,
                displaySettings = displaySettings,
                adaptiveBitrate = adaptiveBitrate,
                onDisplayApply = { settings ->
                    if (closingAction == null) {
                        pendingDisplaySettings = settings
                        requestClose(Action.ApplyDisplay)
                    }
                },
                performanceBar = barOptions,
                onPerformanceBarChange = { options ->
                    barOptions = options
                    options.save(activity)
                    onPerformanceBarChange.accept(options)
                },
                zoomModeEnabled = zoomModeEnabled,
                blurWindow = blurWindow,
                closing = closingAction != null,
                sidebarMotion = motion,
            ) { selected ->
                if (closingAction != null) return@StreamMenuPanel
                if (selected == Action.Dismiss || closeForAction.test(selected)) {
                    requestClose(selected)
                    return@StreamMenuPanel
                }
                selected.touchscreenMode?.let { touchMode = it }
                when (selected) {
                    Action.Statistics -> showStatistics = !showStatistics
                    Action.VirtualKeyboard -> showVirtualKeyboard = !showVirtualKeyboard
                    Action.Controls -> showControls = !showControls
                    Action.MoveControls -> layoutMode = ControllerMode.MoveButtons
                    Action.ResizeControls -> layoutMode = ControllerMode.ResizeButtons
                    Action.SaveControls -> layoutMode = ControllerMode.Active
                    Action.RelativeMouse -> absoluteMouse = false
                    Action.AbsoluteMouse -> absoluteMouse = true
                    else -> Unit
                }
            }
        }.apply {
            onBackPressedDispatcher.addCallback { requestClose(Action.Dismiss) }
            setOnKeyListener { _, keyCode, event ->
                if (keyCode != AndroidKeyEvent.KEYCODE_BUTTON_B && keyCode != AndroidKeyEvent.KEYCODE_ESCAPE) {
                    false
                } else {
                    if (event.action == AndroidKeyEvent.ACTION_UP && !event.isCanceled) onBackPressedDispatcher.onBackPressed()
                    true
                }
            }
        }
    }
}

private enum class StreamMenuPage(val depth: Int) {
    Main(0), ControlLayout(1), MouseMode(1), VirtualMouseSensitivity(2),
    Display(1), Statistics(1), Appearance(1), EditOrder(1);

    val parent get() = if (this == VirtualMouseSensitivity) MouseMode else Main
}

private const val MENU_ORDER_KEY = "action_order"
private const val MENU_HIDDEN_KEY = "hidden_actions"
private const val MENU_TRANSPARENCY_KEY = "transparency"
private const val MENU_BLUR_AMOUNT_KEY = "blur_amount"
private val menuTransparencyRange = 0..80
private val menuBlurRange = 0..100

@Composable
internal fun StreamMenuPanel(
    appName: String?,
    statisticsVisible: Boolean,
    controlsVisible: Boolean,
    controlsMode: ControllerMode = ControllerMode.Active,
    virtualKeyboardVisible: Boolean = false,
    touchscreenMode: TouchscreenMode = TouchscreenMode.TRACKPAD,
    nativeTouchSupported: Boolean = true,
    absoluteMouseMode: Boolean = false,
    inputPreferences: PreferenceConfiguration? = null,
    displaySettings: StreamDisplaySettings? = null,
    adaptiveBitrate: Boolean = false,
    onDisplayApply: (StreamDisplaySettings) -> Unit = {},
    performanceBar: StreamPerformanceBarOptions = StreamPerformanceBarOptions(),
    onPerformanceBarChange: (StreamPerformanceBarOptions) -> Unit = {},
    zoomModeEnabled: Boolean = false,
    blurWindow: StreamMenuBlurWindow? = null,
    closing: Boolean = false,
    sidebarMotion: Modifier = Modifier,
    onAction: (StreamMenu.Action) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("stream_menu", Context.MODE_PRIVATE) }
    var transparency by remember {
        mutableIntStateOf(preferences.getInt(MENU_TRANSPARENCY_KEY, 0).coerceIn(menuTransparencyRange))
    }
    var blurAmount by remember {
        val previousAmount = if (preferences.getBoolean("blur_enabled", false)) {
            preferences.getInt("blur_strength", 40)
        } else 0
        mutableIntStateOf(preferences.getInt(MENU_BLUR_AMOUNT_KEY, previousAmount).coerceIn(menuBlurRange))
    }
    var blurAvailable by remember(blurWindow) { mutableStateOf(false) }
    DisposableEffect(blurWindow) {
        val manager = context.getSystemService(WindowManager::class.java)
        val listener = Consumer<Boolean> { blurAvailable = it }
        if (blurWindow != null) manager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        onDispose {
            if (blurWindow != null) manager.removeCrossWindowBlurEnabledListener(listener)
        }
    }
    var sidebarWidth by remember { mutableIntStateOf(0) }
    val blurWidth = sidebarWidth
    val canAdjustBlur = blurAvailable && transparency > 0
    val blurRadius = if (blurAmount > 0 && canAdjustBlur && !closing) {
        with(LocalDensity.current) { (blurAmount * 0.5f).dp.roundToPx().coerceAtLeast(1) }
    } else 0
    SideEffect {
        blurWindow?.update(blurWidth, blurRadius)
    }
    var savedOrder by remember {
        mutableStateOf(preferences.getString(MENU_ORDER_KEY, null).orEmpty().split(','))
    }
    var hiddenActions by remember {
        mutableStateOf(preferences.getStringSet(MENU_HIDDEN_KEY, null).orEmpty().toSet())
    }
    var page by remember {
        mutableStateOf(
            if (controlsVisible && controlsMode != ControllerMode.Active) StreamMenuPage.ControlLayout
            else StreamMenuPage.Main,
        )
    }
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = page != StreamMenuPage.Main) { page = page.parent }
    }
    val easing = rememberSidebarEasing()
    var sensitivityX by remember(inputPreferences) {
        mutableIntStateOf(inputPreferences?.trackpadSensitivityX ?: PreferenceConfiguration.DEFAULT_TRACKPAD_SENSITIVITY)
    }
    var sensitivityY by remember(inputPreferences) {
        mutableIntStateOf(inputPreferences?.trackpadSensitivityY ?: PreferenceConfiguration.DEFAULT_TRACKPAD_SENSITIVITY)
    }
    var wheelDistance by remember(inputPreferences) {
        mutableIntStateOf(inputPreferences?.virtualWheelDistance ?: PreferenceConfiguration.DEFAULT_VIRTUAL_WHEEL_DISTANCE)
    }
    val mouseModeScroll = rememberScrollState()
    val mainTiles = buildList {
        add(StreamMenuTile(StreamMenu.Action.Keyboard, R.string.miuix_stream_keyboard, MiuixIcons.Symbol.Keyboard))
        add(StreamMenuTile(StreamMenu.Action.FullKeyboard, R.string.miuix_stream_full_keyboard, MiuixIcons.Symbol.Keyboard))
        add(StreamMenuTile(StreamMenu.Action.Statistics, R.string.miuix_stream_statistics,
            MiuixIcons.Symbol.DigitalStatistics, statisticsVisible || performanceBar.isVisible))
        if (displaySettings != null) {
            add(StreamMenuTile(StreamMenu.Action.Display, R.string.miuix_stream_display, MiuixIcons.Symbol.ScreenSize))
        }
        add(StreamMenuTile(StreamMenu.Action.Zoom, R.string.miuix_stream_zoom, MiuixIcons.Symbol.ScreenSize, zoomModeEnabled))
        add(StreamMenuTile(StreamMenu.Action.MouseMode, R.string.miuix_stream_mouse_mode, MiuixIcons.Symbol.Mouse))
        add(StreamMenuTile(StreamMenu.Action.VirtualKeyboard, R.string.miuix_keys_title,
            MiuixIcons.Symbol.Keyboard, virtualKeyboardVisible))
        add(StreamMenuTile(StreamMenu.Action.EditVirtualKeyboard, R.string.miuix_keys_edit_in_stream, MiuixIcons.Symbol.Edit))
        add(StreamMenuTile(StreamMenu.Action.Controls, R.string.miuix_stream_controls,
            MiuixIcons.Symbol.GameConsole, controlsVisible))
        add(StreamMenuTile(StreamMenu.Action.ControlLayout, R.string.miuix_osc_layout, MiuixIcons.Symbol.Edit))
        add(StreamMenuTile(StreamMenu.Action.Appearance, R.string.miuix_stream_menu_appearance, MiuixIcons.Symbol.Settings))
        add(StreamMenuTile(StreamMenu.Action.Disconnect, R.string.miuix_stream_disconnect, MiuixIcons.Symbol.Power))
    }
    val tilesByName = mainTiles.associateBy { it.action.name }
    val orderedTiles = (savedOrder.mapNotNull { name ->
        tilesByName[if (name == "Bitrate") StreamMenu.Action.Display.name else name]
    } + mainTiles).distinctBy { it.action }
    Box(Modifier.fillMaxSize()) {
        Spacer(
            Modifier.align(AbsoluteAlignment.CenterLeft).fillMaxWidth(1f - StreamSidebarWidth).fillMaxHeight()
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = stringResource(R.string.miuix_stream_menu_close),
                ) {
                    onAction(StreamMenu.Action.Dismiss)
                },
        )
        val opacity = 1f - transparency / 100f
        StreamSidebar(
            Modifier.align(AbsoluteAlignment.CenterRight).fillMaxWidth(StreamSidebarWidth)
                .onSizeChanged { sidebarWidth = it.width }.then(sidebarMotion),
            horizontalInsetSide = WindowInsetsSides.Right,
            backgroundColor = colors.surface.copy(alpha = opacity),
            cardOpacity = opacity,
        ) {
            Box(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp)) {
                StreamMenuStatusBar()
            }
            AnimatedContent(
                targetState = page,
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                transitionSpec = {
                    val direction = if (targetState.depth > initialState.depth) 1 else -1
                    (slideInHorizontally(tween(300, easing = easing)) { it * direction / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(250, easing = easing)) { -it * direction / 3 } + fadeOut(tween(180)))
                },
                label = "Stream menu page",
            ) { visiblePage ->
                Column(Modifier.fillMaxSize()) {
                    if (visiblePage == StreamMenuPage.EditOrder) {
                        StreamMenuOrderEditor(
                            orderedTiles, hiddenActions,
                            onCancel = { if (page == visiblePage) page = visiblePage.parent },
                        ) onSave@{ updated, hidden ->
                            if (page != visiblePage) return@onSave
                            savedOrder = updated.map { it.action.name }
                            hiddenActions = hidden
                            preferences.edit {
                                putString(MENU_ORDER_KEY, savedOrder.joinToString(","))
                                putStringSet(MENU_HIDDEN_KEY, hiddenActions)
                            }
                            page = visiblePage.parent
                        }
                        return@Column
                    }
                    val actions = when (visiblePage) {
                        StreamMenuPage.ControlLayout -> buildList {
                            add(StreamMenuTile(
                                StreamMenu.Action.MoveControls,
                                R.string.miuix_osc_move,
                                MiuixIcons.Symbol.Edit,
                                controlsMode == ControllerMode.MoveButtons,
                            ))
                            add(StreamMenuTile(
                                StreamMenu.Action.ResizeControls,
                                R.string.miuix_osc_resize,
                                MiuixIcons.Symbol.ScreenSize,
                                controlsMode == ControllerMode.ResizeButtons,
                            ))
                            if (controlsMode != ControllerMode.Active) {
                                add(StreamMenuTile(StreamMenu.Action.SaveControls, R.string.miuix_osc_done, MiuixIcons.Symbol.Save))
                            }
                        }
                        StreamMenuPage.MouseMode -> buildList {
                            for (action in StreamMenu.Action.entries) {
                                val mode = action.touchscreenMode ?: continue
                                if (mode == TouchscreenMode.NATIVE_TOUCH && !nativeTouchSupported) continue
                                add(StreamMenuTile(
                                    action, mode.titleRes,
                                    if (mode == TouchscreenMode.NATIVE_TOUCH) MiuixIcons.Symbol.ScreenSize else MiuixIcons.Symbol.Mouse,
                                    touchscreenMode == mode,
                                ))
                            }
                        }
                        StreamMenuPage.Main -> orderedTiles.filter { tile ->
                            tile.action.name !in hiddenActions && (tile.action != StreamMenu.Action.ControlLayout || controlsVisible)
                        }
                        StreamMenuPage.VirtualMouseSensitivity,
                        StreamMenuPage.Display, StreamMenuPage.Statistics, StreamMenuPage.Appearance,
                        StreamMenuPage.EditOrder -> emptyList()
                    }

                    Column(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    ) {
                        val heading = when (visiblePage) {
                            StreamMenuPage.ControlLayout -> R.string.miuix_osc_layout
                            StreamMenuPage.MouseMode -> R.string.miuix_stream_mouse_mode
                            StreamMenuPage.VirtualMouseSensitivity -> R.string.miuix_virtual_mouse_sensitivity
                            StreamMenuPage.Display -> R.string.miuix_stream_display
                            StreamMenuPage.Statistics -> R.string.miuix_stream_statistics
                            StreamMenuPage.Appearance -> R.string.miuix_stream_menu_appearance
                            StreamMenuPage.Main, StreamMenuPage.EditOrder -> null
                        }
                        if (heading != null) {
                            StreamMenuSubpageHeader(title = stringResource(heading), navigation = {
                                PageIcon(MiuixIcons.Symbol.ChevronBackward, stringResource(R.string.miuix_back)) {
                                    if (page == visiblePage) page = visiblePage.parent
                                }
                            })
                        }
                        if (visiblePage == StreamMenuPage.Main) {
                            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    appName.orEmpty(),
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    color = colors.onSurface,
                                    style = MiuixTheme.textStyles.title3.copy(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                PageIcon(MiuixIcons.Symbol.Sort1, stringResource(R.string.miuix_stream_edit_order)) {
                                    page = StreamMenuPage.EditOrder
                                }
                            }
                        }
                    }
                    if (visiblePage == StreamMenuPage.Display && displaySettings != null) {
                        StreamMenuDisplay(
                            displaySettings, adaptiveBitrate, closing, onDisplayApply,
                        )
                        return@Column
                    }
                    val scroll = if (visiblePage == StreamMenuPage.MouseMode) mouseModeScroll else rememberScrollState()
                    Column(
                        Modifier.weight(1f).verticalScroll(scroll).padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (row in actions.chunked(2)) {
                            Row(
                                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (tile in row) {
                                    val modifier = Modifier.weight(1f).fillMaxHeight()
                                    val selectionModifier = if (visiblePage == StreamMenuPage.MouseMode) {
                                        modifier.semantics {
                                            role = Role.RadioButton
                                            selected = tile.active
                                        }
                                    } else modifier
                                    StreamActionCard(tile, selectionModifier) {
                                        if (page != visiblePage) return@StreamActionCard
                                        when (tile.action) {
                                            StreamMenu.Action.ControlLayout -> page = StreamMenuPage.ControlLayout
                                            StreamMenu.Action.MouseMode -> page = StreamMenuPage.MouseMode
                                            StreamMenu.Action.Display -> page = StreamMenuPage.Display
                                            StreamMenu.Action.Statistics -> page = StreamMenuPage.Statistics
                                            StreamMenu.Action.Appearance -> page = StreamMenuPage.Appearance
                                            else -> onAction(tile.action)
                                        }
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        if (visiblePage == StreamMenuPage.VirtualMouseSensitivity) {
                            val sensitivityRange =
                                PreferenceConfiguration.MIN_TRACKPAD_SENSITIVITY..PreferenceConfiguration.MAX_TRACKPAD_SENSITIVITY
                            val percent = stringResource(R.string.suffix_seekbar_deadzone)
                            StreamMenuSlider(
                                title = stringResource(R.string.miuix_trackpad_sensitivity_x),
                                value = sensitivityX,
                                valueText = "$sensitivityX$percent",
                                range = sensitivityRange,
                                step = PreferenceConfiguration.TRACKPAD_SENSITIVITY_STEP,
                                onValueChange = { sensitivityX = it },
                                onValueChangeFinished = { inputPreferences?.saveTrackpadSensitivityX(context, sensitivityX) },
                            )
                            StreamMenuSlider(
                                title = stringResource(R.string.miuix_trackpad_sensitivity_y),
                                value = sensitivityY,
                                valueText = "$sensitivityY$percent",
                                range = sensitivityRange,
                                step = PreferenceConfiguration.TRACKPAD_SENSITIVITY_STEP,
                                onValueChange = { sensitivityY = it },
                                onValueChangeFinished = { inputPreferences?.saveTrackpadSensitivityY(context, sensitivityY) },
                            )
                            StreamMenuSlider(
                                title = stringResource(R.string.miuix_virtual_wheel_distance),
                                value = wheelDistance,
                                valueText = wheelDistance.toString(),
                                range = PreferenceConfiguration.MIN_VIRTUAL_WHEEL_DISTANCE..PreferenceConfiguration.MAX_VIRTUAL_WHEEL_DISTANCE,
                                onValueChange = { wheelDistance = it },
                                onValueChangeFinished = { inputPreferences?.saveVirtualWheelDistance(context, wheelDistance) },
                            )
                        }
                        if (visiblePage == StreamMenuPage.Statistics) {
                            StreamMenuPerformanceSettings(
                                showDetails = statisticsVisible,
                                onDetailsChange = { onAction(StreamMenu.Action.Statistics) },
                                barOptions = performanceBar,
                                onBarOptionsChange = onPerformanceBarChange,
                            )
                        }
                        if (visiblePage == StreamMenuPage.Appearance) {
                            StreamMenuSlider(
                                title = stringResource(R.string.miuix_stream_menu_transparency),
                                value = transparency,
                                valueText = stringResource(R.string.miuix_stream_percent, transparency),
                                range = menuTransparencyRange,
                                onValueChange = { transparency = it },
                                onValueChangeFinished = {
                                    preferences.edit { putInt(MENU_TRANSPARENCY_KEY, transparency) }
                                },
                            )
                            StreamMenuSlider(
                                title = stringResource(R.string.miuix_stream_menu_blur_strength),
                                value = blurAmount,
                                valueText = stringResource(R.string.miuix_stream_percent, blurAmount),
                                range = menuBlurRange,
                                enabled = canAdjustBlur,
                                onValueChange = { blurAmount = it },
                                onValueChangeFinished = {
                                    preferences.edit { putInt(MENU_BLUR_AMOUNT_KEY, blurAmount) }
                                },
                            )
                            val blurHint = when {
                                !blurAvailable -> R.string.miuix_stream_menu_blur_unavailable
                                blurAmount > 0 && transparency == 0 -> R.string.miuix_stream_menu_blur_transparency
                                else -> null
                            }
                            if (blurHint != null) {
                                Text(stringResource(blurHint), style = MiuixTheme.textStyles.footnote1,
                                    color = colors.onSurfaceSecondary)
                            }
                        }
                        if (visiblePage == StreamMenuPage.MouseMode) {
                            Text(
                                stringResource(R.string.miuix_stream_external_mouse),
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                                style = MiuixTheme.textStyles.footnote1,
                                color = colors.onSurfaceSecondary,
                            )
                            Row(
                                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val relative = StreamMenuTile(StreamMenu.Action.RelativeMouse,
                                    R.string.miuix_stream_relative_mouse, MiuixIcons.Symbol.Mouse, !absoluteMouseMode)
                                val absolute = StreamMenuTile(StreamMenu.Action.AbsoluteMouse,
                                    R.string.miuix_stream_absolute_mouse, MiuixIcons.Symbol.Mouse, absoluteMouseMode)
                                for (tile in listOf(relative, absolute)) {
                                    StreamActionCard(tile, Modifier.weight(1f).fillMaxHeight().semantics {
                                        role = Role.RadioButton
                                        selected = tile.active
                                    }) {
                                        onAction(tile.action)
                                    }
                                }
                            }
                            Card(Modifier.fillMaxWidth(), colors = streamSidebarCardColors()) {
                                ArrowPreference(
                                    title = stringResource(R.string.miuix_virtual_mouse_sensitivity),
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    onClick = { page = StreamMenuPage.VirtualMouseSensitivity },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamMenuPerformanceSettings(
    showDetails: Boolean,
    onDetailsChange: () -> Unit,
    barOptions: StreamPerformanceBarOptions,
    onBarOptionsChange: (StreamPerformanceBarOptions) -> Unit,
) {
    val rowPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    Card(Modifier.fillMaxWidth(), colors = streamSidebarCardColors()) {
        SwitchPreference(
            title = stringResource(R.string.miuix_perf_top_bar),
            checked = barOptions.enabled,
            insideMargin = rowPadding,
            onCheckedChange = { onBarOptionsChange(barOptions.copy(enabled = it)) },
        )
        SwitchPreference(
            title = stringResource(R.string.miuix_perf_detailed_overlay),
            checked = showDetails,
            insideMargin = rowPadding,
            onCheckedChange = { onDetailsChange() },
        )
    }
    Text(
        stringResource(R.string.miuix_perf_top_bar_metrics),
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceSecondary,
    )
    Card(Modifier.fillMaxWidth(), colors = streamSidebarCardColors()) {
        StreamPerformanceBarOptions.Metric.entries.forEach { metric ->
            SwitchPreference(
                title = stringResource(metric.label),
                checked = metric in barOptions.metrics,
                insideMargin = rowPadding,
                onCheckedChange = { checked ->
                    val metrics = if (checked) barOptions.metrics + metric else barOptions.metrics - metric
                    onBarOptionsChange(barOptions.copy(metrics = metrics))
                },
            )
        }
    }
}

@Composable
internal fun StreamMenuSubpageHeader(
    title: String,
    navigation: @Composable () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    Box(Modifier.fillMaxWidth().heightIn(min = 42.dp), contentAlignment = Alignment.Center) {
        Text(
            title,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 42.dp),
            textAlign = TextAlign.Center,
            style = MiuixTheme.textStyles.title4,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.align(AbsoluteAlignment.CenterLeft)) { navigation() }
        Box(Modifier.align(AbsoluteAlignment.CenterRight)) { actions() }
    }
}

@Composable
private fun StreamMenuSlider(
    title: String,
    value: Int,
    valueText: String,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    step: Int = 1,
    enabled: Boolean = true,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = streamSidebarCardColors(),
    ) {
        val textColor = if (enabled) Color.Unspecified else MiuixTheme.colorScheme.disabledOnSurface
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).padding(end = 8.dp), color = textColor, style = MiuixTheme.textStyles.body2)
            Text(valueText, color = textColor, style = MiuixTheme.textStyles.body2)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / step - 1,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).semantics { contentDescription = title },
        )
    }
}

internal const val StreamSidebarWidth = 0.4f
private val LocalStreamSidebarCardOpacity = compositionLocalOf<Float?> { null }

@Composable
internal fun StreamSidebar(
    modifier: Modifier,
    horizontalInsetSide: WindowInsetsSides = WindowInsetsSides.End,
    backgroundColor: Color = MiuixTheme.colorScheme.surface,
    cardOpacity: Float? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxHeight()
            .background(backgroundColor)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + horizontalInsetSide))
            .padding(horizontal = 12.dp),
    ) {
        CompositionLocalProvider(LocalStreamSidebarCardOpacity provides cardOpacity) {
            content()
        }
    }
}

@Composable
internal fun streamSidebarCardColors(highlighted: Boolean = false): CardColors {
    val colors = MiuixTheme.colorScheme
    val cardColors = if (highlighted) {
        CardDefaults.defaultColors(colors.primaryContainer, colors.onPrimaryContainer)
    } else {
        CardDefaults.defaultColors(
            color = if (colors.surfaceContainer == colors.surface) colors.surfaceContainerHighest else colors.surfaceContainer,
            contentColor = if (colors.surfaceContainer == colors.surface) colors.onSurfaceContainerHighest else colors.onSurfaceContainer,
        )
    }
    val opacity = LocalStreamSidebarCardOpacity.current ?: return cardColors
    val background = if (highlighted) cardColors.color else lerp(cardColors.color, colors.surface, 0.35f)
    return cardColors.copy(color = background.copy(alpha = background.alpha * opacity))
}

internal data class StreamMenuTile(
    val action: StreamMenu.Action,
    @param:StringRes val label: Int,
    val icon: VariableSymbol,
    val active: Boolean = false,
)

@Composable
internal fun StreamActionCard(
    tile: StreamMenuTile,
    modifier: Modifier,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Card(
        modifier = modifier.onFocusChanged { focused = it.hasFocus }.onKeyEvent {
            if (it.key != Key.ButtonA || onClick == null) return@onKeyEvent false
            if (it.type == KeyEventType.KeyUp) onClick()
            true
        },
        colors = streamSidebarCardColors(focused || tile.active),
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        showIndication = onClick != null,
        onClick = onClick,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(rememberSymbolPainter(tile.icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                stringResource(tile.label),
                style = MiuixTheme.textStyles.footnote1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
    }
}
