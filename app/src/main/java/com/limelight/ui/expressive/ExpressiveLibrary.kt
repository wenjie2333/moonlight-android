package com.limelight.ui.expressive

import com.limelight.preferences.StreamSettings
import com.limelight.ui.miuix.BackupActivity
import com.limelight.ui.miuix.CapabilityReportActivity
import com.limelight.ui.miuix.AboutActivity
import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.limelight.AppView
import com.limelight.PcView
import com.limelight.R
import com.limelight.preferences.AddComputerManually
import com.limelight.ui.miuix.LocalInterfaceOptions
import com.limelight.ui.miuix.MenuAction
import com.limelight.ui.state.HostEntry
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter

@Composable
internal fun LibraryTheme(activity: Activity, content: @Composable () -> Unit) {
    if (activity is PcView || activity is AppView || activity is AddComputerManually ||
        activity is StreamSettings || activity is BackupActivity || activity is CapabilityReportActivity ||
        activity is AboutActivity
    ) {
        val options = LocalInterfaceOptions.current
        InterfaceTheme(options, options.mode.fixedDark ?: isSystemInDarkTheme(), content)
    } else content()
}

@Composable
internal fun ExpressiveHost(host: HostEntry, status: String) {
    Surface(onClick = host::open, shape = RoundedCornerShape(20.dp),
        color = if (LocalDark.current) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(host.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = host::more) {
                Icon(rememberSymbolPainter(MiuixIcons.Symbol.More), stringResource(R.string.miuix_more), Modifier.size(24.dp))
            }
        }
    }
}

// Delegate the transition to the platform dialog window, as in the Material catalog.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryPanel(
    title: String, dismiss: (() -> Unit)?, actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    BasicAlertDialog(
        onDismissRequest = { dismiss?.invoke() },
        properties = DialogProperties(
            dismissOnBackPress = dismiss != null,
            dismissOnClickOutside = dismiss != null,
            usePlatformDefaultWidth = false,
        ),
        modifier = Modifier.padding(20.dp).widthIn(max = 480.dp).fillMaxWidth(),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    content()
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
    }
}

@Composable
internal fun ExpressiveAddHost(address: TextFieldState, submit: () -> Unit, cancel: () -> Unit) {
    // Remove the dialog window before finishing its transparent activity.
    val closing = remember { mutableStateOf(false) }
    if (closing.value) {
        LaunchedEffect(Unit) {
            cancel()
        }
        return
    }
    val dismiss = { closing.value = true }
    LibraryPanel(stringResource(R.string.title_add_pc), dismiss, actions = {
        TextButton(onClick = dismiss) { Text(stringResource(android.R.string.cancel)) }
        Button(onClick = submit, enabled = address.text.isNotBlank()) { Text(stringResource(R.string.miuix_add)) }
    }) {
        OutlinedTextField(state = address, modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.miuix_address)) },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            onKeyboardAction = { submit() })
    }
}

@Composable
internal fun ExpressiveActions(title: String, items: List<MenuAction>, close: () -> Unit, select: (MenuAction) -> Unit) {
    LibraryPanel(title, close, actions = {
        TextButton(onClick = close) { Text(stringResource(android.R.string.cancel)) }
    }) {
        ExpressiveCard(Modifier) {
            items.forEach { item ->
                Surface(onClick = { close(); select(item) }, shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surface) {
                    Text(item.title, Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
internal fun ExpressiveMessage(title: String, message: String, dismiss: () -> Unit,
    positive: String, confirm: () -> Unit, negative: String?, cancel: () -> Unit) {
    LibraryPanel(title, dismiss, actions = {
        if (negative != null) TextButton(onClick = cancel) { Text(negative) }
        Button(onClick = confirm) { Text(positive) }
    }) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ExpressiveProgress(title: String, message: String, cancel: (() -> Unit)?) {
    LibraryPanel(title, cancel, actions = {
        if (cancel != null) TextButton(onClick = cancel) { Text(stringResource(android.R.string.cancel)) }
    }) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
