package com.limelight.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.ui.expressive.LocalDark
import com.limelight.ui.expressive.LocalExpressive
import com.limelight.ui.miuix.pagePadding
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSearchList(
    title: String,
    onBack: () -> Unit,
    label: String,
    search: TextFieldState,
    itemSpacing: Dp,
    content: LazyListScope.() -> Unit,
    dialogs: @Composable () -> Unit,
) {
    val expressive = LocalExpressive.current
    val background = when {
        !expressive -> MiuixTheme.colorScheme.surface
        LocalDark.current -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surface
    }
    val pageState = rememberSaveableStateHolder()
    // The shared bounds transition owns the motion, including interrupted transitions.
    val searchBar = rememberSearchBarState(animationSpecForExpand = snap(), animationSpecForCollapse = snap())
    val expanded = searchBar.targetValue == SearchBarValue.Expanded
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val close: () -> Unit = {
        focusManager.clearFocus()
        scope.launch { searchBar.animateToCollapsed() }
        search.clearText()
    }
    // The Miuix SearchBar handles system back itself.
    BackHandler(enabled = expressive && expanded, onBack = close)
    SharedTransitionLayout(Modifier.fillMaxSize().background(background)) {
        AnimatedContent(
            targetState = expanded,
            transitionSpec = { fadeIn(tween(210, 65)) togetherWith fadeOut(tween(170)) },
            label = "Settings search",
        ) { searching ->
            val bar: @Composable () -> Unit = {
                val shared = Modifier.sharedBounds(
                    sharedContentState = rememberSharedContentState("settings-search-field"),
                    animatedVisibilityScope = this,
                    resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                    boundsTransform = { _, _ -> tween(if (searching) 320 else 280) },
                )
                AppSearchBar(
                    label, search, searchBar, searching, shared,
                    closeModifier = Modifier.animateEnterExit(
                        enter = fadeIn(tween(110, 175)) + scaleIn(tween(140, 165), initialScale = 0.7f),
                        exit = fadeOut(tween(90)) + scaleOut(tween(110), targetScale = 0.7f),
                    ),
                    onOpen = { scope.launch { searchBar.animateToExpanded() } },
                    onClose = close,
                )
            }
            if (!searching) {
                // Preserve both the collapsing title and the list position while searching.
                pageState.SaveableStateProvider("settings") {
                    AppPage(title = title, onBack = onBack, scrollHaptics = true) { insets ->
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().consumeWindowInsets(insets),
                            contentPadding = pagePadding(insets),
                            verticalArrangement = Arrangement.spacedBy(itemSpacing),
                        ) {
                            item(key = "search") { bar() }
                            content()
                        }
                        dialogs()
                    }
                }
            } else {
                val results: @Composable () -> Unit = {
                    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(top = 6.dp)) {
                        Box(Modifier.padding(horizontal = if (expressive) 8.dp else 12.dp)) { bar() }
                        if (search.text.isNotBlank()) {
                            val list = rememberLazyListState()
                            LaunchedEffect(search.text) { list.scrollToItem(0) }
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                state = list,
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(itemSpacing),
                                content = content,
                            )
                        }
                    }
                    dialogs()
                }
                // OverlayDialog and choice popups need the Miuix scaffold's popup host.
                if (expressive) androidx.compose.material3.Surface(color = background) { results() }
                else Scaffold { results() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppSearchBar(
    label: String,
    search: TextFieldState,
    searchBar: SearchBarState,
    expanded: Boolean,
    fieldModifier: Modifier,
    closeModifier: Modifier,
    onOpen: () -> Unit,
    onClose: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val field = fieldModifier.fillMaxWidth().focusRequester(requester)
    val back = stringResource(R.string.miuix_back)
    LaunchedEffect(expanded) {
        if (expanded) requester.requestFocus()
    }
    if (LocalExpressive.current) {
        val colors = MaterialTheme.colorScheme
        val container = if (expanded) colors.surfaceContainerHigh else colors.surfaceContainerHighest
        SearchBarDefaults.InputField(
            textFieldState = search,
            searchBarState = searchBar,
            onSearch = { focusManager.clearFocus() },
            modifier = field,
            placeholder = { Text(label) },
            leadingIcon = {
                if (expanded) {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ms_arrow_back), back, Modifier.size(24.dp))
                    }
                } else {
                    SearchGlyph(colors.onSurfaceVariant, Modifier.size(24.dp))
                }
            },
            trailingIcon = if (search.text.isEmpty()) null else ({
                IconButton(onClick = { search.clearText() }) {
                    Icon(painterResource(R.drawable.ms_close), stringResource(R.string.search_clear))
                }
            }),
            colors = SearchBarDefaults.inputFieldColors(
                focusedContainerColor = container, unfocusedContainerColor = container,
            ),
        )
        return
    }
    val colors = MiuixTheme.colorScheme
    val container = if (expanded) lerp(colors.surface, colors.surfaceContainerHigh, 0.7f) else colors.surfaceContainerHigh
    val border = if (expanded) Modifier.border(0.5.dp, colors.onSurface.copy(alpha = 0.12f), CircleShape) else Modifier
    SearchBar(
        inputField = {
            InputField(
                query = search.text.toString(),
                onQueryChange = { search.setTextAndPlaceCursorAtEnd(it) },
                onSearch = { focusManager.clearFocus() },
                // Keep the placeholder visible with an empty focused field.
                expanded = false,
                onExpandedChange = { if (it) onOpen() },
                modifier = field.then(border),
                label = label,
                color = container,
                leadingIcon = {
                    SearchGlyph(colors.onSurfaceContainerHigh, Modifier.padding(start = 16.dp, end = 6.dp).size(28.dp))
                },
            )
        },
        expanded = expanded,
        onExpandedChange = { if (!it) onClose() },
        insideMargin = DpSize.Zero,
        outsideEndAction = {
            MiuixIconButton(
                onClick = onClose,
                modifier = Modifier.padding(start = 10.dp).then(closeModifier).size(44.dp).then(border),
                backgroundColor = container,
            ) {
                MiuixIcon(rememberSymbolPainter(MiuixIcons.Symbol.Close1), back, Modifier.size(28.dp))
            }
        },
    ) {}
}

@Composable
private fun SearchGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        val stroke = 2.dp.toPx()
        drawCircle(color, 6.5f * unit, Offset(10f, 10f) * unit, style = Stroke(stroke))
        drawLine(color, Offset(14.6f, 14.6f) * unit, Offset(20f, 20f) * unit, stroke, StrokeCap.Round)
    }
}
