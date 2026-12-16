package com.limelight.ui.miuix

import com.limelight.ui.expressive.GroupItem

import com.limelight.ui.components.AppCard
import com.limelight.ui.components.AppSetting
import com.limelight.ui.components.AppSlider
import com.limelight.ui.components.AppSwitch

import com.limelight.ui.state.*

import android.app.Activity
import android.app.Dialog
import android.view.KeyEvent as AndroidKeyEvent
import android.view.WindowInsets.Type.systemBars
import android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
import android.view.WindowManager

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
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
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
import androidx.compose.ui.platform.LocalLayoutDirection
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
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.material3.MaterialTheme
import com.limelight.ui.expressive.*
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
        onCombo: java.util.function.BiConsumer<IntArray, String>,
        closeForAction: Predicate<StreamAction>,
        onClosed: Consumer<StreamAction>,
    ): Dialog {
        val session = StreamMenuSession(
            statisticsVisible, controlsVisible, controlsMode, virtualKeyboardVisible,
            touchscreenMode, absoluteMouseMode, performanceBar, closeForAction,
        )
        val blurWindow = StreamMenuBlurWindow(activity).apply { show() }

        return MiuixPopups.show(
            activity,
            onDismiss = {
                blurWindow.dismiss()
                session.finish(onClosed, onDisplayApply)
            },
            prepareWindow = { window ->
                window.setWindowAnimations(0)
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
            val motion: @Composable (Boolean) -> Modifier = { left ->
                rememberSidebarMotion(visible = session.closingAction == null, exitDirection = if (left) -1 else 1) {
                session.completeAnimation()
                close()
                }
            }
            StreamMenuTheme {
                StreamMenuPanel(
                    appName, session.showStatistics, session.showControls, session.layoutMode, session.showVirtualKeyboard,
                    touchscreenMode = session.touchMode, nativeTouchSupported = nativeTouchSupported,
                    absoluteMouseMode = session.absoluteMouse,
                    inputPreferences = inputPreferences,
                    displaySettings = displaySettings,
                    adaptiveBitrate = adaptiveBitrate,
                    onDisplayApply = session::applyDisplay,
                    performanceBar = session.barOptions,
                    onPerformanceBarChange = { options ->
                        session.changePerformance(activity, options)
                        onPerformanceBarChange.accept(options)
                    },
                    zoomModeEnabled = zoomModeEnabled,
                    blurWindow = blurWindow,
                    closing = session.closingAction != null,
                    sidebarMotion = motion,
                    onCombo = { onCombo.accept(it.toIntArray(), comboLabel(it)) },
                    onAction = session::dispatch,
                )
            }
        }.apply {
            onBackPressedDispatcher.addCallback { session.dispatch(StreamAction.Dismiss) }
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
    sidebarMotion: @Composable (Boolean) -> Modifier = { Modifier },
    onCombo: (List<Int>) -> Unit = {},
    onAction: (StreamAction) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val menu = remember(context, inputPreferences) { StreamMenuPreferences(context, inputPreferences) }
    var blurAvailable by remember(blurWindow) { mutableStateOf(false) }
    DisposableEffect(blurWindow) {
        val manager = context.getSystemService(WindowManager::class.java)
        val listener = Consumer<Boolean> { blurAvailable = it }
        if (blurWindow != null) manager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        onDispose {
            if (blurWindow != null) manager.removeCrossWindowBlurEnabledListener(listener)
        }
    }
    val left = menu.onLeft
    val widthFraction = menu.widthPercent / 100f
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val cutout = WindowInsets.displayCutout
    val oppositeInset = if (left) WindowInsets(left = cutout.getRight(density, direction))
        else WindowInsets(right = cutout.getLeft(density, direction))
    val edge = if (left) WindowInsetsSides.Left else WindowInsetsSides.Right
    var sidebarWidth by remember { mutableIntStateOf(0) }
    val blurWidth = sidebarWidth
    val canAdjustBlur = blurAvailable && menu.transparency > 0
    val blurRadius = if (menu.blurAmount > 0 && canAdjustBlur && !closing) {
        with(LocalDensity.current) { (menu.blurAmount * 0.5f).dp.roundToPx().coerceAtLeast(1) }
    } else 0
    SideEffect {
        blurWindow?.update(blurWidth, blurRadius, menu.onLeft)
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
    val mouseModeScroll = rememberScrollState()
    val comboTiles = remember(menu.combos) { menu.combos.map(::comboTile) }
    val mainTiles = buildList {
        add(StreamMenuTile(StreamAction.Keyboard, R.string.miuix_stream_keyboard, MiuixIcons.Symbol.Keyboard))
        add(StreamMenuTile(StreamAction.FullKeyboard, R.string.miuix_stream_full_keyboard, MiuixIcons.Symbol.Keyboard))
        add(StreamMenuTile(StreamAction.ComboKeys, R.string.miuix_stream_combo_keys, MiuixIcons.Symbol.Keyboard))
        add(StreamMenuTile(StreamAction.Statistics, R.string.miuix_stream_statistics,
            MiuixIcons.Symbol.DigitalStatistics, statisticsVisible || performanceBar.isVisible))
        if (displaySettings != null) {
            add(StreamMenuTile(StreamAction.Display, R.string.miuix_stream_display, MiuixIcons.Symbol.ScreenSize))
        }
        add(StreamMenuTile(StreamAction.Zoom, R.string.miuix_stream_zoom, MiuixIcons.Symbol.ScreenSize, zoomModeEnabled))
        add(StreamMenuTile(StreamAction.MouseMode, R.string.miuix_stream_mouse_mode, MiuixIcons.Symbol.Mouse))
        add(StreamMenuTile(StreamAction.VirtualKeyboard, R.string.miuix_keys_title,
            MiuixIcons.Symbol.Keyboard, virtualKeyboardVisible))
        add(StreamMenuTile(StreamAction.EditVirtualKeyboard, R.string.miuix_keys_edit_in_stream, MiuixIcons.Symbol.Edit))
        add(StreamMenuTile(StreamAction.Controls, R.string.miuix_stream_controls,
            MiuixIcons.Symbol.GameConsole, controlsVisible))
        add(StreamMenuTile(StreamAction.ControlLayout, R.string.miuix_osc_layout, MiuixIcons.Symbol.Edit))
        add(StreamMenuTile(StreamAction.Appearance, R.string.miuix_stream_menu_appearance, MiuixIcons.Symbol.Settings))
        add(StreamMenuTile(StreamAction.Disconnect, R.string.miuix_stream_disconnect, MiuixIcons.Symbol.Power))
    }
    val byAction = mainTiles.associateBy { it.action }
    val orderedTiles = orderedActions(menu.savedOrder, byAction.keys.toList()).map(byAction::getValue)
    Box(Modifier.fillMaxSize()) {
        Spacer(
            Modifier.align(if (left) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft).fillMaxWidth(1f - widthFraction).fillMaxHeight()
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = stringResource(R.string.miuix_stream_menu_close),
                ) {
                    onAction(StreamAction.Dismiss)
                },
        )
        val opacity = 1f - menu.transparency / 100f
        StreamSidebar(
            Modifier.align(if (left) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight).fillMaxWidth(widthFraction)
                .onSizeChanged { sidebarWidth = it.width }.then(sidebarMotion(left)),
            // Keep the same right margin when the camera moves to the left in reverse landscape.
            insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + edge).union(oppositeInset),
            backgroundColor = streamMenuBackground().copy(alpha = opacity),
            cardOpacity = opacity,
        ) {
            Box(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp)) {
                StreamMenuStatusBar()
            }
            var available by remember { mutableIntStateOf(0) }
            val contentWidth = with(density) { available.toDp() }
            // Allow 134 dp per action plus the 8 dp gap between adjacent tiles.
            val columns = when {
                contentWidth >= 418.dp -> 3
                contentWidth >= 276.dp -> 2
                else -> 1
            }
            val compact = contentWidth < 132.dp
            AnimatedContent(
                targetState = page,
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged {
                    available = it.width
                },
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
                            orderedTiles, menu.hiddenActions, columns, compact,
                            onCancel = { if (page == visiblePage) page = visiblePage.parent },
                        ) onSave@{ updated, hidden ->
                            if (page != visiblePage) return@onSave
                            menu.saveOrder(updated.map { it.action.name }, hidden)
                            page = visiblePage.parent
                        }
                        return@Column
                    }
                    if (visiblePage == StreamMenuPage.EditCombos) {
                        StreamMenuOrderEditor(
                            comboTiles, emptySet(), columns, compact, editingCombos = true,
                            onCancel = { page = visiblePage.parent },
                        ) { updated, _ ->
                            if (page == visiblePage) {
                                menu.saveCombos(updated.mapNotNull { it.combo })
                                page = visiblePage.parent
                            }
                        }
                        return@Column
                    }
                    val actions = when (visiblePage) {
                        StreamMenuPage.ControlLayout -> buildList {
                            add(StreamMenuTile(
                                StreamAction.MoveControls,
                                R.string.miuix_osc_move,
                                MiuixIcons.Symbol.Edit,
                                controlsMode == ControllerMode.MoveButtons,
                            ))
                            add(StreamMenuTile(
                                StreamAction.ResizeControls,
                                R.string.miuix_osc_resize,
                                MiuixIcons.Symbol.ScreenSize,
                                controlsMode == ControllerMode.ResizeButtons,
                            ))
                            if (controlsMode != ControllerMode.Active) {
                                add(StreamMenuTile(StreamAction.SaveControls, R.string.miuix_osc_done, MiuixIcons.Symbol.Save))
                            }
                        }
                        StreamMenuPage.MouseMode -> buildList {
                            for (action in StreamAction.entries) {
                                val mode = action.touchscreenMode ?: continue
                                if (mode == TouchscreenMode.NATIVE_TOUCH && !nativeTouchSupported) continue
                                add(StreamMenuTile(
                                    action, mode.titleRes,
                                    if (mode == TouchscreenMode.NATIVE_TOUCH) MiuixIcons.Symbol.ScreenSize else MiuixIcons.Symbol.Mouse,
                                    touchscreenMode == mode,
                                ))
                            }
                        }
                        StreamMenuPage.ComboKeys -> comboTiles
                        StreamMenuPage.EditCombos -> emptyList()
                        StreamMenuPage.Main -> orderedTiles.filter { tile ->
                            tile.action.name !in menu.hiddenActions && (tile.action != StreamAction.ControlLayout || controlsVisible)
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
                            StreamMenuPage.ComboKeys -> R.string.miuix_stream_combo_keys
                            StreamMenuPage.VirtualMouseSensitivity -> R.string.miuix_virtual_mouse_sensitivity
                            StreamMenuPage.Display -> R.string.miuix_stream_display
                            StreamMenuPage.Statistics -> R.string.miuix_stream_statistics
                            StreamMenuPage.Appearance -> R.string.miuix_stream_menu_appearance
                            StreamMenuPage.Main, StreamMenuPage.EditOrder, StreamMenuPage.EditCombos -> null
                        }
                        if (heading != null) {
                            StreamMenuSubpageHeader(title = stringResource(heading), navigation = {
                                MenuIconButton(MiuixIcons.Symbol.ChevronBackward, R.drawable.ms_arrow_back, stringResource(R.string.miuix_back)) {
                                    if (page == visiblePage) page = visiblePage.parent
                                }
                            }, actions = {
                                if (visiblePage == StreamMenuPage.ComboKeys) {
                                    MenuIconButton(MiuixIcons.Symbol.Sort1, R.drawable.ms_edit_note,
                                        stringResource(R.string.combo_edit)) { page = StreamMenuPage.EditCombos }
                                }
                            })
                        }
                        if (visiblePage == StreamMenuPage.Main) {
                            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    appName.orEmpty(),
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    color = if (LocalExpressive.current) MaterialTheme.colorScheme.onSurface else colors.onSurface,
                                    style = (if (LocalExpressive.current) MaterialTheme.typography.titleLarge else MiuixTheme.textStyles.title3).copy(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                MenuIconButton(MiuixIcons.Symbol.Sort1, R.drawable.ms_edit_note, stringResource(R.string.miuix_stream_edit_order)) {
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
                        for (row in actions.chunked(columns)) {
                            Row(
                                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (tile in row) {
                                    val modifier = Modifier.weight(1f).fillMaxHeight()
                                    val selectionModifier = if (visiblePage == StreamMenuPage.MouseMode) {
                                        modifier.semantics {
                                            role = Role.RadioButton
                                            selected = tile.active == true
                                        }
                                    } else modifier
                                    StreamActionCard(tile, selectionModifier, compact = compact) {
                                        if (page != visiblePage) return@StreamActionCard
                                        when (tile.action) {
                                            StreamAction.ControlLayout -> page = StreamMenuPage.ControlLayout
                                            StreamAction.MouseMode -> page = StreamMenuPage.MouseMode
                                            StreamAction.ComboKeys -> if (tile.combo == null) page = StreamMenuPage.ComboKeys
                                                else if (!closing) onCombo(tile.combo)
                                            StreamAction.Display -> page = StreamMenuPage.Display
                                            StreamAction.Statistics -> page = StreamMenuPage.Statistics
                                            StreamAction.Appearance -> page = StreamMenuPage.Appearance
                                            else -> onAction(tile.action)
                                        }
                                    }
                                }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (visiblePage == StreamMenuPage.VirtualMouseSensitivity) {
                            val sensitivityRange =
                                PreferenceConfiguration.MIN_TRACKPAD_SENSITIVITY..PreferenceConfiguration.MAX_TRACKPAD_SENSITIVITY
                            val percent = stringResource(R.string.unit_percent)
                            MenuSliderCard {
                                StreamMenuSlider(
                                    title = stringResource(R.string.miuix_trackpad_sensitivity_x),
                                    value = menu.sensitivityX,
                                    valueText = "${menu.sensitivityX}$percent",
                                    range = sensitivityRange,
                                    step = PreferenceConfiguration.TRACKPAD_SENSITIVITY_STEP,
                                    onValueChange = { menu.sensitivityX = it },
                                    onValueChangeFinished = { menu.saveX() },
                                )
                            }
                            MenuSliderCard {
                                StreamMenuSlider(
                                    title = stringResource(R.string.miuix_trackpad_sensitivity_y),
                                    value = menu.sensitivityY,
                                    valueText = "${menu.sensitivityY}$percent",
                                    range = sensitivityRange,
                                    step = PreferenceConfiguration.TRACKPAD_SENSITIVITY_STEP,
                                    onValueChange = { menu.sensitivityY = it },
                                    onValueChangeFinished = { menu.saveY() },
                                )
                            }
                            MenuSliderCard {
                                StreamMenuSlider(
                                    title = stringResource(R.string.miuix_virtual_wheel_distance),
                                    value = menu.wheelDistance,
                                    valueText = menu.wheelDistance.toString(),
                                    range = PreferenceConfiguration.MIN_VIRTUAL_WHEEL_DISTANCE..PreferenceConfiguration.MAX_VIRTUAL_WHEEL_DISTANCE,
                                    onValueChange = { menu.wheelDistance = it },
                                    onValueChangeFinished = { menu.saveWheel() },
                                )
                            }
                        }
                        if (visiblePage == StreamMenuPage.Statistics) {
                            StreamMenuPerformanceSettings(
                                showDetails = statisticsVisible,
                                onDetailsChange = { onAction(StreamAction.Statistics) },
                                barOptions = performanceBar,
                                onBarOptionsChange = onPerformanceBarChange,
                            )
                        }
                        if (visiblePage == StreamMenuPage.Appearance) {
                            AppCard(Modifier.fillMaxWidth(), sidebar = true) {
                                com.limelight.ui.components.AppChoice(
                                    title = stringResource(R.string.stream_sidebar_side),
                                    items = listOf(stringResource(R.string.stream_sidebar_left), stringResource(R.string.stream_sidebar_right)),
                                    selectedIndex = if (left) 0 else 1, compact = true,
                                    onSelectedIndexChange = { menu.saveSide(it == 0) },
                                )
                            }
                            // Keep the track stationary while the user drags it.
                            var pendingWidth by remember(menu.widthPercent) { mutableIntStateOf(menu.widthPercent) }
                            MenuAppearanceSliders(width = {
                                StreamMenuSlider(
                                    title = stringResource(R.string.stream_sidebar_width),
                                    value = pendingWidth,
                                    valueText = stringResource(R.string.miuix_perf_percent, pendingWidth),
                                    range = menuWidthRange,
                                    onValueChange = { pendingWidth = it },
                                    onValueChangeFinished = { menu.saveWidth(pendingWidth) },
                                )
                            }, transparency = {
                                StreamMenuSlider(
                                    title = stringResource(R.string.miuix_stream_menu_transparency),
                                    value = menu.transparency,
                                    valueText = stringResource(R.string.miuix_perf_percent, menu.transparency),
                                    range = menuTransparencyRange,
                                    onValueChange = { menu.transparency = it },
                                    onValueChangeFinished = {
                                        menu.saveTransparency()
                                    },
                                )
                            }, blur = {
                                StreamMenuSlider(
                                    title = stringResource(R.string.miuix_stream_menu_blur_strength),
                                    value = menu.blurAmount,
                                    valueText = stringResource(R.string.miuix_perf_percent, menu.blurAmount),
                                    range = menuBlurRange,
                                    enabled = canAdjustBlur,
                                    onValueChange = { menu.blurAmount = it },
                                    onValueChangeFinished = {
                                        menu.saveBlur()
                                    },
                                )
                            })
                            val blurHint = when {
                                !blurAvailable -> R.string.miuix_stream_menu_blur_unavailable
                                menu.blurAmount > 0 && menu.transparency == 0 -> R.string.miuix_stream_menu_blur_transparency
                                else -> null
                            }
                            if (blurHint != null) {
                                MenuHint(stringResource(blurHint))
                            }
                        }
                        if (visiblePage == StreamMenuPage.MouseMode) {
                            MenuHint(
                                stringResource(R.string.miuix_stream_external_mouse),
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                            )
                            val mouseTiles = listOf(
                                StreamMenuTile(StreamAction.RelativeMouse, R.string.miuix_stream_relative_mouse,
                                    MiuixIcons.Symbol.Mouse, !absoluteMouseMode),
                                StreamMenuTile(StreamAction.AbsoluteMouse, R.string.miuix_stream_absolute_mouse,
                                    MiuixIcons.Symbol.Mouse, absoluteMouseMode),
                            )
                            for (row in mouseTiles.chunked(columns)) {
                                Row(
                                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    for (tile in row) {
                                        StreamActionCard(tile, Modifier.weight(1f).fillMaxHeight().semantics {
                                            role = Role.RadioButton
                                            selected = tile.active == true
                                        }, compact = compact) { onAction(tile.action) }
                                    }
                                }
                            }
                            AppCard(Modifier.fillMaxWidth(), sidebar = true) {
                                AppSetting(
                                    title = stringResource(R.string.miuix_virtual_mouse_sensitivity),
                                    compact = true,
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
    AppCard(Modifier.fillMaxWidth(), sidebar = true) {
        GroupItem(0, 2) {
            AppSwitch(
                title = stringResource(R.string.miuix_perf_top_bar),
                checked = barOptions.enabled,
                compact = true,
                onCheckedChange = { onBarOptionsChange(barOptions.copy(enabled = it)) },
            )
        }
        GroupItem(1, 2) {
            AppSwitch(
                title = stringResource(R.string.miuix_perf_detailed_overlay),
                checked = showDetails,
                compact = true,
                onCheckedChange = { onDetailsChange() },
            )
        }
    }
    MenuHint(
        stringResource(R.string.miuix_perf_top_bar_metrics),
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
    AppCard(Modifier.fillMaxWidth(), sidebar = true) {
        val metrics = StreamPerformanceBarOptions.Metric.entries
        metrics.forEachIndexed { index, metric ->
            GroupItem(index, metrics.size) {
                AppSwitch(
                    title = stringResource(metric.label),
                    checked = metric in barOptions.metrics,
                    compact = true,
                    onCheckedChange = { checked ->
                        val metrics = if (checked) barOptions.metrics + metric else barOptions.metrics - metric
                        onBarOptionsChange(barOptions.copy(metrics = metrics))
                    },
                )
            }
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
            style = if (LocalExpressive.current) MaterialTheme.typography.titleMedium else MiuixTheme.textStyles.title4,
            color = if (LocalExpressive.current) MaterialTheme.colorScheme.onSurface else Color.Unspecified,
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
    val textColor = if (LocalExpressive.current) MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
        else if (enabled) Color.Unspecified else MiuixTheme.colorScheme.disabledOnSurface
    val style = if (LocalExpressive.current) MaterialTheme.typography.bodyMedium else MiuixTheme.textStyles.body2
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(end = 8.dp), color = textColor, style = style)
        Text(valueText, color = textColor, style = style)
    }
    AppSlider(
        value = value.toFloat(),
        onValueChange = { onValueChange(it.roundToInt()) },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = (range.last - range.first) / step - 1,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).semantics { contentDescription = title },
    )
}

internal val LocalStreamSidebarCardOpacity = compositionLocalOf<Float?> { null }

@Composable
internal fun StreamSidebar(
    modifier: Modifier,
    insets: WindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End),
    backgroundColor: Color = MiuixTheme.colorScheme.surface,
    cardOpacity: Float? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxHeight()
            .background(backgroundColor)
            .windowInsetsPadding(insets)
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
    val action: StreamAction,
    @param:StringRes val label: Int,
    val icon: VariableSymbol,
    val active: Boolean? = null,
    val combo: List<Int>? = null,
) {
    val orderKey get() = combo?.joinToString(",") ?: action.name
}

@Composable
internal fun StreamActionCard(
    tile: StreamMenuTile,
    modifier: Modifier,
    trailing: (@Composable () -> Unit)? = null,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val interactive = modifier.onFocusChanged { focused = it.hasFocus }.onKeyEvent {
            if (it.key != Key.ButtonA || onClick == null) return@onKeyEvent false
            if (it.type == KeyEventType.KeyUp) onClick()
            true
        }
    if (LocalExpressive.current) {
        return ExpressiveStreamTile(tile, interactive, focused, trailing, onClick, compact)
    }
    Card(
        modifier = interactive,
        colors = streamSidebarCardColors(focused || tile.active == true),
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(horizontal = if (compact) 4.dp else 10.dp, vertical = 8.dp),
        showIndication = onClick != null,
        onClick = onClick,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!compact) Icon(rememberSymbolPainter(tile.icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                tile.combo?.let(::comboLabel) ?: stringResource(tile.label),
                style = MiuixTheme.textStyles.footnote1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
    }
}


internal fun comboTile(codes: List<Int>) = StreamMenuTile(
    StreamAction.ComboKeys, R.string.miuix_stream_combo_keys, MiuixIcons.Symbol.Keyboard, combo = codes,
)
