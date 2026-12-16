package com.limelight.ui.miuix

import com.limelight.ui.components.AppDialog
import com.limelight.ui.components.DialogButtons

import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import com.limelight.R
import com.limelight.binding.input.virtual_keyboard.KeyboardDraftStore
import com.limelight.binding.input.virtual_keyboard.KeyboardLayoutStore
import com.limelight.binding.input.virtual_keyboard.VirtualKeyboardOverlay

class StreamKeyboardEditor(
    private val frame: FrameLayout,
    private val keys: VirtualKeyboardOverlay,
    private val onClosed: java.util.function.Consumer<Boolean>,
) {
    private val context = frame.context
    private val store = KeyboardLayoutStore(context)
    private val original = keys.currentLayout()
    private val originalVisibility = keys.currentLayerVisibility()
    private val draftStore = KeyboardDraftStore(context, "stream")
    private var layout by mutableStateOf(draftStore.read(original.id) ?: original)
    private var confirmExit by mutableStateOf(false)
    private val session = KeyboardEditorSession(readLayout = { layout }, writeLayout = {
        keys.editLayout(it)
        layout = it
    })
    private val view = ComposeView(context)

    init {
        keys.setEditingMode(true)
        keys.editLayout(layout)
        session.selectLayer(keys.editableKeys().firstOrNull()?.first ?: layout.layers.first().id)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        view.setContent {
            MoonlightTheme {
                BackHandler(onBack = ::back)
                StreamMenuTheme {
                    session.Content(liveKeys = keys, modal = { ConfirmExitDialog() }, onSave = ::save)
                }
            }
        }
        frame.addView(view, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
        ))
    }

    @Composable
    private fun ConfirmExitDialog() {
        AppDialog(
            show = confirmExit,
            title = stringResource(R.string.miuix_keys_discard_title),
            onDismissRequest = { confirmExit = false },
        ) {
            DialogButtons(
                positive = stringResource(R.string.miuix_keys_discard),
                onPositive = ::discard,
                negative = stringResource(android.R.string.cancel),
                onNegative = { confirmExit = false },
            )
        }
    }

    private fun back() {
        when {
            confirmExit -> confirmExit = false
            session.panel != null -> session.backPanel()
            layout == original -> discard()
            else -> confirmExit = true
        }
    }

    fun suspendEditing() {
        if (layout != original) draftStore.write(layout) else draftStore.remove(layout.id)
        close(saved = false)
    }

    private fun discard() {
        draftStore.remove(layout.id)
        close(saved = false)
    }

    private fun save() {
        if (!store.save(layout)) {
            Toast.makeText(context, R.string.miuix_keys_store_unreadable, Toast.LENGTH_SHORT).show()
            return
        }
        draftStore.remove(layout.id)
        Toast.makeText(context, R.string.miuix_keys_saved, Toast.LENGTH_SHORT).show()
        close(saved = true)
    }

    private fun close(saved: Boolean) {
        if (view.parent != frame) return
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
        frame.removeView(view)
        val visibility = if (saved) keys.currentLayerVisibility() else originalVisibility
        keys.finishEditing(if (saved) layout else original, visibility)
        onClosed.accept(saved)
    }
}
