package com.limelight.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.limelight.ui.expressive.ExpressivePage
import com.limelight.ui.expressive.LocalExpressive
import com.limelight.ui.miuix.MiuixPage
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog

@Composable
internal fun AppPage(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    scrollHaptics: Boolean = false,
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    if (LocalExpressive.current) ExpressivePage(title, onBack, actions, floatingActionButton, content)
    else MiuixPage(title, onBack, actions, scrollHaptics, floatingActionButton, content)
}

@Composable
internal fun AppDialog(
    title: String?,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    show: Boolean = true,
    summary: String? = null,
    content: @Composable () -> Unit,
) {
    OverlayDialog(show = show, title = title, summary = summary, modifier = modifier, onDismissRequest = onDismissRequest) {
        content()
    }
}

@Composable
internal fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dialogAction: Boolean = false,
    primary: Boolean = false,
) {
    when {
        primary -> TextButton(text, onClick = onClick, modifier = modifier, enabled = enabled,
            minHeight = 48.dp, colors = ButtonDefaults.textButtonColorsPrimary())
        dialogAction -> TextButton(text, onClick = onClick, modifier = modifier, enabled = enabled, minHeight = 48.dp)
        else -> TextButton(text, onClick = onClick, modifier = modifier, enabled = enabled)
    }
}

@Composable
internal fun DialogButtons(
    positive: String,
    onPositive: () -> Unit,
    negative: String? = null,
    onNegative: () -> Unit = {},
    enabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (negative != null) AppButton(negative, onNegative, Modifier.weight(1f), dialogAction = true)
        AppButton(positive, onPositive, Modifier.weight(1f), enabled = enabled, primary = true)
    }
}
