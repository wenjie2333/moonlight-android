package com.limelight.ui.miuix

import com.limelight.ui.expressive.GroupItem

import com.limelight.ui.expressive.LocalExpressive
import androidx.compose.material3.MaterialTheme
import android.app.Application
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.limelight.PcView
import com.limelight.R
import com.limelight.backup.*
import com.limelight.computers.ComputerManagerService
import com.limelight.ui.components.*
import com.limelight.utils.LocalizedActivity
import kotlinx.coroutines.*
import com.limelight.ui.components.SettingText as Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.ByteArrayOutputStream

private const val MAX_BYTES = 16 * 1024 * 1024

class BackupActivity : LocalizedActivity() {
    private val model by viewModels<BackupModel>()
    private val service = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            model.manager = binder as ComputerManagerService.ComputerManagerBinder
        }
        override fun onServiceDisconnected(name: ComponentName) { model.manager = null }
    }
    private var bound = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bound = bindService(Intent(this, ComputerManagerService::class.java), service, BIND_AUTO_CREATE)
        showPage(onBackWithoutPreview = ::finish, previewPreviousPage = true, canPreviewBack = { !model.blockBack }) {
            BackupPage(model) { finish() }
            LaunchedEffect(model.restored) {
                if (model.restored) startActivity(Intent(this@BackupActivity, PcView::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            }
        }
    }

    override fun onDestroy() {
        if (bound) unbindService(service)
        super.onDestroy()
    }
}

internal class BackupModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    var manager: ComputerManagerService.ComputerManagerBinder? by mutableStateOf(null)
    var busy by mutableStateOf(false)
        private set
    var restored by mutableStateOf(false)
        private set
    var creatingPassword by mutableStateOf(false)
    var encrypted by mutableStateOf<ByteArray?>(null)
    var settings by mutableStateOf<PreferencesMap?>(null)
    var pairing by mutableStateOf<PairingBackup?>(null)
    var menu by mutableStateOf<MenuLayout?>(null)
    data class Export(val bytes: ByteArray, val hosts: Boolean)
    var export by mutableStateOf<Export?>(null)
    val blockBack get() = busy || creatingPassword || encrypted != null || settings != null || pairing != null || menu != null

    private fun notifyUser(message: Int) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    private fun <T> work(failure: Int = R.string.backup_failed, task: () -> T, done: (T) -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                done(withContext(Dispatchers.IO) { task() })
            } catch (e: CancellationException) {
                throw e
            } catch (_: PairingBackup.NoHosts) {
                notifyUser(R.string.backup_empty)
            } catch (_: Exception) {
                notifyUser(failure)
            } finally {
                busy = false
            }
        }
    }

    private fun readBytes(uri: Uri): ByteArray {
        val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                require(out.size() + count <= MAX_BYTES)
                out.write(buffer, 0, count)
            }
            out.toByteArray().also { require(it.isNotEmpty()) }
        }
        return bytes
    }

    fun read(uri: Uri, hosts: Boolean) = work(R.string.backup_invalid, {
        val bytes = readBytes(uri)
        if (hosts) bytes to null else null to SettingsBackup.readImport(bytes)
    }) { (bytes, imported) ->
        when (imported) {
            is SettingsBackup.Import.Settings -> settings = imported.values
            is SettingsBackup.Import.LegacyMenu -> menu = imported.layout
            null -> encrypted = bytes
        }
    }

    fun prepare(password: CharArray? = null) = work(task = {
        val bytes = if (password == null) {
            SettingsBackup.encode(SettingsBackup.snapshot(context)).also { SettingsBackup.decode(it) }
        } else try {
            PairingBackup.snapshot(context).encrypt(password)
        } finally { password.fill('0') }
        bytes.also { require(it.size <= MAX_BYTES) }
    }) { export = Export(it, password != null) }

    fun write(uri: Uri?) {
        val data = export
        export = null
        if (uri == null) return
        if (data == null) return notifyUser(R.string.backup_failed)
        work(task = { requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(data.bytes) } }) {
            notifyUser(R.string.backup_saved)
        }
    }

    fun decrypt(password: CharArray) = work(R.string.backup_wrong, {
        try { PairingBackup.decrypt(requireNotNull(encrypted), password) } finally { password.fill('0') }
    }) { encrypted = null; pairing = it }

    fun restore() {
        menu?.let { layout ->
            work(task = { layout.applyTo(context) }) {
                menu = null
                notifyUser(R.string.backup_restored)
            }
            return
        }
        val prefs = settings
        val hosts = pairing
        val binder = manager
        work(task = {
            if (prefs != null) SettingsBackup.restore(context, prefs)
            else requireNotNull(binder).restorePairing(requireNotNull(hosts))
        }) {
            settings = null
            pairing = null
            restored = true
            notifyUser(R.string.backup_restored)
        }
    }
}

@Composable
private fun BackupPage(model: BackupModel, back: () -> Unit) {
    val createSettings = rememberLauncherForActivityResult(CreateDocument("application/json"), model::write)
    val createHosts = rememberLauncherForActivityResult(CreateDocument("application/octet-stream"), model::write)
    val openSettings = rememberLauncherForActivityResult(OpenDocument()) { it?.let { model.read(it, false) } }
    val openHosts = rememberLauncherForActivityResult(OpenDocument()) { it?.let { model.read(it, true) } }
    var launched by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(model.export) {
        val data = model.export
        if (data == null) launched = false
        else if (!launched) {
            launched = true
            if (!data.hosts) createSettings.launch("Moonlight-settings.json")
            else createHosts.launch("Moonlight-hosts.mlpair")
        }
    }
    AppPage(stringResource(R.string.backup_title), onBack = { if (!model.blockBack) back() }) { insets ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pagePadding(insets)),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppSection(stringResource(R.string.backup_settings)) {
                GroupItem(0, 2) {
                    AppSetting(stringResource(R.string.backup_export), stringResource(R.string.backup_scope)) { model.prepare() }
                }
                GroupItem(1, 2) { AppSetting(stringResource(R.string.backup_import)) { openSettings.launch(arrayOf("*/*")) } }
            }
            AppSection(stringResource(R.string.backup_hosts)) {
                GroupItem(0, 2) {
                    AppSetting(stringResource(R.string.backup_save_hosts), stringResource(R.string.backup_scope_hosts)) {
                        model.creatingPassword = true
                    }
                }
                GroupItem(1, 2) { AppSetting(stringResource(R.string.backup_load_hosts)) { openHosts.launch(arrayOf("*/*")) } }
            }
        }
        when {
            model.busy -> AppDialog(stringResource(R.string.backup_busy), onDismissRequest = {}) {}
            model.creatingPassword || model.encrypted != null -> PasswordDialog(model.creatingPassword, {
                model.creatingPassword = false
                model.encrypted = null
            }) { password ->
                if (model.creatingPassword) {
                    model.creatingPassword = false
                    model.prepare(password)
                } else model.decrypt(password)
            }
            model.menu != null -> {
                val cancel = { model.menu = null }
                AppDialog(stringResource(R.string.menu_import), cancel, summary = stringResource(R.string.menu_confirm)) {
                    DialogButtons(stringResource(R.string.menu_import), model::restore, stringResource(android.R.string.cancel), cancel)
                }
            }
            model.settings != null || model.pairing != null -> {
                val hosts = model.pairing?.hosts
                val title = stringResource(if (hosts == null) R.string.backup_import else R.string.backup_load_hosts)
                val cancel = { model.settings = null; model.pairing = null }
                AppDialog(title, cancel) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(if (hosts == null) stringResource(R.string.backup_confirm_settings)
                            else stringResource(R.string.backup_confirm_hosts, hosts.size, hosts.joinToString("\n") { it.name }),
                            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
                        DialogButtons(title, model::restore, stringResource(android.R.string.cancel), cancel,
                            enabled = hosts == null || model.manager != null)
                    }
                }
            }
        }
    }
    BackHandler(enabled = model.busy) {}
}

@Composable
private fun PasswordDialog(create: Boolean, cancel: () -> Unit, submit: (CharArray) -> Unit) {
    val password = remember { TextFieldState() }
    val repeated = remember { TextFieldState() }
    val title = stringResource(if (create) R.string.backup_save_hosts else R.string.backup_load_hosts)
    AppDialog(title, cancel) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (create) Text(stringResource(R.string.backup_hint))
            PasswordField(password, stringResource(R.string.backup_password))
            if (create) PasswordField(repeated, stringResource(R.string.backup_repeat))
            DialogButtons(stringResource(android.R.string.ok), { submit(password.text.toString().toCharArray()) },
                stringResource(android.R.string.cancel), cancel, enabled = password.text.length >= 8 && (!create || repeated.text.contentEquals(password.text)))
        }
    }
}

@Composable
private fun PasswordField(state: TextFieldState, label: String) {
    val expressive = LocalExpressive.current
    val colors = MiuixTheme.colorScheme
    val foreground = if (expressive) MaterialTheme.colorScheme.onSurface else colors.onSurface
    val cursor = if (expressive) MaterialTheme.colorScheme.primary else colors.primary
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MiuixTheme.textStyles.body2)
        BasicSecureTextField(
            state = state,
            modifier = Modifier.fillMaxWidth().background(foreground.copy(alpha = 0.07f),
                androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(16.dp),
            textStyle = (if (expressive) MaterialTheme.typography.bodyLarge else MiuixTheme.textStyles.body1).copy(color = foreground),
            cursorBrush = SolidColor(cursor),
        )
    }
}
