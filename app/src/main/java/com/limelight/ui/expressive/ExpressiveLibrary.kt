package com.limelight.ui.expressive

import com.limelight.preferences.StreamSettings
import com.limelight.ui.miuix.BackupActivity
import com.limelight.ui.miuix.CapabilityReportActivity
import com.limelight.ui.miuix.AboutActivity
import android.app.Activity
import android.graphics.BitmapFactory
import java.io.StringReader
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.limelight.AppView
import com.limelight.Game
import com.limelight.PcView
import com.limelight.ShortcutTrampoline
import com.limelight.R
import com.limelight.preferences.AddComputerManually
import com.limelight.ui.miuix.LocalInterfaceOptions
import com.limelight.ui.miuix.MenuAction
import com.limelight.ui.state.HostEntry
import com.limelight.grid.assets.DiskAssetLoader
import com.limelight.grid.assets.MemoryAssetLoader
import com.limelight.binding.PlatformBinding
import com.limelight.nvstream.http.NvApp
import com.limelight.nvstream.http.NvHTTP
import com.limelight.utils.ServerHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter

@Composable
internal fun LibraryTheme(activity: Activity, content: @Composable () -> Unit) {
    if (activity is Game || activity is ShortcutTrampoline || activity is PcView || activity is AppView ||
        activity is AddComputerManually ||
        activity is StreamSettings || activity is BackupActivity || activity is CapabilityReportActivity ||
        activity is AboutActivity || activity is com.limelight.ui.miuix.KeyboardLayoutEditorActivity
    ) {
        val options = LocalInterfaceOptions.current
        InterfaceTheme(options, options.mode.fixedDark ?: isSystemInDarkTheme(), content)
    } else content()
}

@Composable
internal fun ExpressiveHost(host: HostEntry, status: String) {
    val shape = MaterialTheme.shapes.large
    Card(
        onClick = host::open,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HostArtwork(host.details, Modifier.width(148.dp).aspectRatio(16f / 9f))
            Column(
                Modifier.weight(1f).padding(start = 16.dp, end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(host.name, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text(status, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = host::more) {
                Icon(rememberSymbolPainter(MiuixIcons.Symbol.More), stringResource(R.string.miuix_more), Modifier.size(24.dp))
            }
        }
    }
}

@Composable
internal fun HostArtwork(host: com.limelight.nvstream.http.ComputerDetails, modifier: Modifier = Modifier) {
    val uuid = host.uuid
    val context = LocalContext.current.applicationContext
    val desktopId by produceState<Int?>(null, host.rawAppList) {
        withContext(Dispatchers.Default) {
            try {
                val apps = host.rawAppList?.let { NvHTTP.getAppListByReader(StringReader(it)) }
                value = apps?.firstOrNull { it.getAppName().equals("Desktop", ignoreCase = true) }?.getAppId()
            } catch (_: Exception) { }
        }
    }
    val cached = remember(uuid, desktopId) {
        desktopId?.let { MemoryAssetLoader.peekCover(uuid, it)?.bitmap?.asImageBitmap() }
    }
    val artwork by produceState(cached, uuid, desktopId, host.rawAppList) {
        if (value != null) return@produceState
        withContext(Dispatchers.IO) {
            val appId = desktopId ?: return@withContext
            DiskAssetLoader(context).loadConnectionCover(uuid, appId)?.bitmap?.let { value = it.asImageBitmap() }
            if (value == null && host.activeAddress != null && !host.clientUniqueId.isNullOrBlank()) {
                try {
                    val http = NvHTTP(ServerHelper.getCurrentAddressFromComputer(host), host.httpsPort,
                        host.clientUniqueId, host.serverCert, PlatformBinding.getCryptoProvider(context))
                    http.getBoxArt(NvApp("Desktop", appId, false)).use { stream ->
                        BitmapFactory.decodeStream(stream)?.let { value = it.asImageBitmap() }
                    }
                } catch (_: Exception) { }
            }
        }
    }
    artwork?.let {
        Box(modifier) {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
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
            items.forEachIndexed { index, item ->
                GroupItem(index, items.size) {
                    ExpressiveRow(item.title, null, onClick = { close(); select(item) })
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveProgress(title: String, message: String) {
    LibraryPanel(title, null, actions = {}) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LoadingIndicator(
                modifier = Modifier.size(48.dp),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
