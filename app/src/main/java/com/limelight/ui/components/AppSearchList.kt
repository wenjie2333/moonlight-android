package com.limelight.ui.components

import com.limelight.ui.expressive.LocalExpressive
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.MaterialTheme
import com.limelight.ui.miuix.pagePadding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun AppSearchList(
    insets: PaddingValues,
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    itemSpacing: Dp,
    content: LazyListScope.() -> Unit,
) {
    val expressive = LocalExpressive.current
    var expanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val setExpanded: (Boolean) -> Unit = { active ->
        expanded = active
        if (!active) {
            onQueryChange("")
            focusManager.clearFocus()
        }
    }
    val listState = rememberLazyListState()
    val searchScrolledAway by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }
    BackHandler(enabled = (expressive && (expanded || query.isNotEmpty())) || (expanded && searchScrolledAway)) {
        setExpanded(false)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().consumeWindowInsets(insets).imePadding(),
        state = listState,
        contentPadding = pagePadding(insets),
        verticalArrangement = Arrangement.spacedBy(itemSpacing),
    ) {
        item(key = "search") {
            AppSearchBar(label, query, onQueryChange, expanded, setExpanded)
        }
        content()
    }
}

@Composable
private fun AppSearchBar(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    expanded: Boolean,
    setExpanded: (Boolean) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    if (LocalExpressive.current) {
        val colors = MaterialTheme.colorScheme
        androidx.compose.material3.TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) setExpanded(true) },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            placeholder = { androidx.compose.material3.Text(label) },
            trailingIcon = if (expanded || query.isNotEmpty()) {
                { androidx.compose.material3.TextButton(onClick = { setExpanded(false) }) {
                    androidx.compose.material3.Text(stringResource(android.R.string.cancel))
                } }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            colors = androidx.compose.material3.TextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceContainerHighest,
                unfocusedContainerColor = colors.surfaceContainerHighest,
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ),
        )
        return
    }
    SearchBar(
        inputField = {
            InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { focusManager.clearFocus() },
                expanded = expanded,
                onExpandedChange = setExpanded,
                label = label,
            )
        },
        expanded = expanded,
        onExpandedChange = setExpanded,
        insideMargin = DpSize.Zero,
        outsideEndAction = {
            Text(
                text = stringResource(android.R.string.cancel),
                modifier = Modifier.padding(start = 12.dp).clickable { setExpanded(false) }.padding(vertical = 10.dp),
                style = MiuixTheme.textStyles.main,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.primary,
            )
        },
    ) {}
}
