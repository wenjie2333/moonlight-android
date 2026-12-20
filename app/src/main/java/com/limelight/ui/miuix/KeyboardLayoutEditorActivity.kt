package com.limelight.ui.miuix
import com.limelight.ui.expressive.GroupItem

import com.limelight.ui.components.AppButton
import com.limelight.ui.components.AppSection
import com.limelight.ui.components.AppChoice
import com.limelight.ui.components.AppDialog
import com.limelight.ui.components.AppPage
import com.limelight.ui.components.AppSetting
import com.limelight.ui.components.DialogButtons

import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import com.limelight.utils.LocalizedActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.limelight.R
import com.limelight.binding.input.virtual_keyboard.KeyboardDraftStore
import com.limelight.binding.input.virtual_keyboard.KeyboardLayer
import com.limelight.binding.input.virtual_keyboard.KeyboardLayout
import com.limelight.binding.input.virtual_keyboard.KeyboardLayoutJson
import com.limelight.binding.input.virtual_keyboard.KeyboardLayoutStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Save
import java.io.IOException
import java.util.UUID

class KeyboardLayoutEditorActivity : LocalizedActivity() {
    private lateinit var store: KeyboardLayoutStore
    private val draftStore by lazy { KeyboardDraftStore(this, "settings") }
    private var savedLayouts by mutableStateOf(emptyList<KeyboardLayout>())
    private val recovered = mutableStateMapOf<String, KeyboardLayout>()
    private val layouts: List<KeyboardLayout>
        get() = (savedLayouts + recovered.values + drafts.values).distinctBy { it.id }
    private val drafts = mutableStateMapOf<String, KeyboardLayout>()
    private var layoutId by mutableStateOf("")
    private val editor = KeyboardEditorSession(readLayout = { layout }, writeLayout = ::changeLayout)
    private var canvasOpen by mutableStateOf(false)
    private var originalOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var confirmExit by mutableStateOf(false)
    private var confirmRemoval by mutableStateOf(false)

    private val layout: KeyboardLayout
        get() = drafts[layoutId] ?: layouts.first { it.id == layoutId }

    private val importJson = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch { importLayout(uri) }
    }
    private val exportJson = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) lifecycleScope.launch { exportLayout(uri, layout) }
    }

    private fun createLayout(name: String) {
        val created = KeyboardLayout(
            name = name,
            layers = listOf(KeyboardLayer(name = getString(R.string.miuix_keys_main_layer))),
        )
        drafts[created.id] = created
        draftStore.write(created)
        selectLayout(created)
        showCanvas(true)
        editor.panel = KeyboardEditorPanel.Layers
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = KeyboardLayoutStore(this)
        savedLayouts = store.layouts()
        // Detached copies are available in the picker, but are not edits made in this session.
        for ((id, entry) in draftStore.readAll()) {
            if (id.startsWith("recovered-") && savedLayouts.none { it.id == id }) recovered[id] = entry
            else drafts[id] = entry
        }
        val selectedId = savedInstanceState?.getString("layout") ?: drafts.keys.firstOrNull()
        selectLayout(layouts.firstOrNull { it.id == selectedId } ?: store.active())
        layout.layers.firstOrNull { it.id == savedInstanceState?.getString("layer") }?.let { layer ->
            editor.selectLayer(layer.id, savedInstanceState?.getString("control")?.takeIf { id -> layer.keys.any { it.id == id } })
        }
        originalOrientation = savedInstanceState?.getInt("originalOrientation", requestedOrientation) ?: requestedOrientation
        if (savedInstanceState?.getBoolean("canvasOpen") == true) {
            showCanvas(true)
            editor.panel = KeyboardEditorPanel.entries.firstOrNull { it.name == savedInstanceState.getString("panel") }
        }
        showPage(
            onBackWithoutPreview = ::closeEditor,
            previewPreviousPage = true,
            canPreviewBack = { !canvasOpen && drafts.isEmpty() },
        ) {
            if (canvasOpen) editor.Content(onSave = ::saveLayout) else LayoutsPage()
        }
    }

    override fun onPause() {
        drafts.values.forEach(draftStore::write)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("layout", layoutId)
        outState.putString("layer", editor.layerId)
        outState.putString("control", editor.keyId)
        outState.putBoolean("canvasOpen", canvasOpen)
        outState.putString("panel", editor.panel?.name)
        outState.putInt("originalOrientation", originalOrientation)
    }

    private fun showCanvas(open: Boolean) {
        canvasOpen = open
        editor.panel = null
        requestedOrientation = if (open) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else originalOrientation
        WindowCompat.getInsetsController(window, window.decorView).apply {
            val bars = WindowInsetsCompat.Type.systemBars()
            systemBarsBehavior = if (open) WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                else WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            if (open) hide(bars) else show(bars)
        }
    }

    private suspend fun importLayout(uri: Uri) {
        var skipped = false
        val imported = withContext(Dispatchers.IO) {
            runCatching {
                contentResolver.openInputStream(uri)?.use { input -> KeyboardLayoutJson.read(input) { skipped = true } }
                    ?: throw IOException("No input stream")
            }
        }.getOrElse {
            report(R.string.miuix_keys_import_failed)
            return
        }
        val entry = imported.copy(id = UUID.randomUUID().toString())
        if (!store.save(entry)) {
            report(R.string.miuix_keys_store_unreadable)
            return
        }
        savedLayouts = store.layouts()
        selectLayout(entry)
        report(if (skipped) R.string.miuix_keys_import_partial else R.string.miuix_keys_imported)
    }

    private suspend fun exportLayout(uri: Uri, entry: KeyboardLayout) {
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                val json = KeyboardLayoutJson.encode(entry).toString()
                contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(json) }
                    ?: throw IOException("No output stream")
            }.isSuccess
        }
        report(if (saved) R.string.miuix_keys_exported else R.string.miuix_keys_export_failed)
    }

    private fun report(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun selectLayout(selected: KeyboardLayout) {
        layoutId = selected.id
        editor.selectLayer(layout.layers.first().id)
    }

    private fun changeLayout(next: KeyboardLayout) {
        if (next == recovered[next.id]) {
            drafts.remove(next.id)
            draftStore.write(next)
        } else if (next == savedLayouts.firstOrNull { it.id == next.id }) {
            drafts.remove(next.id)
            draftStore.remove(next.id)
        } else {
            drafts[next.id] = next
        }
    }

    private fun closeEditor() {
        when {
            editor.panel != null -> editor.backPanel()
            canvasOpen -> showCanvas(false)
            drafts.isEmpty() -> finish()
            else -> confirmExit = true
        }
    }

    @Composable
    private fun LayoutsPage() {
        val current = layout
        AppPage(
            title = stringResource(R.string.miuix_keys_title),
            onBack = ::closeEditor,
            actions = { MenuIconButton(MiuixIcons.Symbol.Save, R.drawable.ms_check, stringResource(R.string.miuix_keys_save), action = ::saveLayout) },
        ) { insets ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().consumeWindowInsets(insets).imePadding(),
                contentPadding = pagePadding(insets),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item("layouts") {
                    AppSection(stringResource(R.string.miuix_keys_layout)) {
                        GroupItem(0, 4) {
                            AppChoice(
                                title = stringResource(R.string.miuix_keys_layout),
                                items = layouts.map { drafts[it.id]?.name ?: it.name },
                                selectedIndex = layouts.indexOfFirst { it.id == current.id },
                                onSelectedIndexChange = { selectLayout(layouts[it]) },
                            )
                        }
                        GroupItem(1, 4) {
                            AppSetting(
                                title = stringResource(R.string.miuix_keys_edit_layout),
                                onClick = { showCanvas(true) },
                            )
                            KeyboardTextPreference(
                                title = stringResource(R.string.miuix_keys_create_layout),
                                value = "",
                                maxLength = 80,
                                inputLabel = stringResource(R.string.miuix_keys_name),
                                confirmLabel = stringResource(R.string.miuix_keys_create),
                                onChange = ::createLayout,
                            )
                        }
                        GroupItem(3, 4) {
                            KeyboardTextPreference(R.string.miuix_keys_name, current.name, maxLength = 80) {
                                changeLayout(layout.copy(name = it))
                            }
                        }
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppButton(
                                text = stringResource(R.string.miuix_keys_import),
                                onClick = { importJson.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                                modifier = Modifier.weight(1f),
                            )
                            AppButton(
                                text = stringResource(R.string.miuix_keys_export),
                                onClick = { exportJson.launch(current.name.replace(Regex("[^\\p{L}\\p{N}_ -]"), "_") + ".json") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (current.id != "default") {
                            AppSetting(title = stringResource(R.string.miuix_keys_remove_layout),
                                onClick = { confirmRemoval = true })
                        }
                    }
                }
            }
            if (confirmExit) AppDialog(show = true, title = stringResource(R.string.miuix_keys_discard_title),
                onDismissRequest = { confirmExit = false }) {
                DialogButtons(stringResource(R.string.miuix_keys_discard), {
                    drafts.keys.forEach { id ->
                        recovered[id]?.let(draftStore::write) ?: draftStore.remove(id)
                    }
                    drafts.clear()
                    selectLayout(store.active())
                    finish()
                },
                    stringResource(android.R.string.cancel), { confirmExit = false })
            }
            if (confirmRemoval) AppDialog(show = true, title = stringResource(R.string.miuix_keys_remove_layout),
                onDismissRequest = { confirmRemoval = false }) {
                DialogButtons(stringResource(R.string.miuix_keys_delete), {
                    val removedId = layoutId
                    if (savedLayouts.any { it.id == removedId } && !store.remove(removedId)) {
                        report(R.string.miuix_keys_store_unreadable)
                        confirmRemoval = false
                        return@DialogButtons
                    }
                    draftStore.remove(removedId)
                    KeyboardDraftStore(this@KeyboardLayoutEditorActivity, "stream").remove(removedId)
                    savedLayouts = store.layouts()
                    recovered.remove(removedId)
                    drafts.remove(removedId)
                    selectLayout(store.active())
                    confirmRemoval = false
                }, stringResource(android.R.string.cancel), { confirmRemoval = false })
            }
        }
    }

    private fun saveLayout() {
        if (!store.save(layout)) {
            report(R.string.miuix_keys_store_unreadable)
            return
        }
        draftStore.remove(layoutId)
        recovered.remove(layoutId)
        savedLayouts = store.layouts()
        drafts.remove(layoutId)
        report(R.string.miuix_keys_saved)
    }

}
