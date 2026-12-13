package com.limelight.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Surface
import androidx.compose.ui.window.DialogProperties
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AppDialog(
    title: String?,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    show: Boolean = true,
    summary: String? = null,
    content: @Composable () -> Unit,
) {
    if (LocalExpressive.current) {
        if (show) BasicAlertDialog(
            onDismissRequest = onDismissRequest,
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = modifier.padding(20.dp).widthIn(max = 480.dp).fillMaxWidth(),
        ) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    title?.let { Text(it, style = MaterialTheme.typography.headlineSmall) }
                    summary?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    content()
                }
            }
        }
        return
    }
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
    if (LocalExpressive.current) {
        if (primary) androidx.compose.material3.Button(onClick, modifier, enabled) { Text(text) }
        else androidx.compose.material3.TextButton(onClick, modifier, enabled) { Text(text) }
        return
    }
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
