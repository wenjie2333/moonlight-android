package com.limelight

import android.app.Activity
import android.content.Intent
import android.preference.PreferenceManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK
import android.view.KeyEvent
import android.view.inspector.WindowInspector
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.computers.ComputerDatabaseManager
import com.limelight.binding.audio.AudioSettings
import com.limelight.nvstream.http.NvHTTP
import com.limelight.preferences.AddComputerManually
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.preferences.StreamDisplaySettings
import com.limelight.preferences.StreamSettings
import com.limelight.streaming.StreamSessionSettings
import com.limelight.ui.miuix.*
import com.limelight.utils.SpinnerDialog
import org.junit.Assert.*
import org.junit.Test
import java.io.File

@Suppress("DEPRECATION")
class InterfaceParityDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val ui = instrumentation.uiAutomation
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

    private fun nodes(node: AccessibilityNodeInfo?): Sequence<AccessibilityNodeInfo> = sequence {
        if (node != null) {
            yield(node)
            for (i in 0 until node.childCount) yieldAll(nodes(node.getChild(i)))
        }
    }

    private fun find(text: String) = nodes(ui.rootInActiveWindow).firstOrNull {
        it.isVisibleToUser && !it.isEditable && (it.text?.toString()?.trim() == text || it.contentDescription?.toString()?.trim() == text)
    }

    private fun await(label: String, condition: () -> Boolean) {
        repeat(95) {
            if (condition()) return
            Thread.sleep(100)
        }
        error("Timed out waiting for $label")
    }

    private fun click(label: String) {
        await(label) {
            var node = find(label)
            while (node != null && !node.isClickable) node = node.parent
            node?.performAction(ACTION_CLICK) == true
        }
    }

    private fun open(type: Class<out Activity>, parent: Activity? = null, extras: Intent.() -> Unit = {}): Activity {
        val intent = Intent(context, type).apply(extras)
        if (parent == null) return instrumentation.startActivitySync(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val monitor = instrumentation.addMonitor(type.name, null, false)
        return try {
            instrumentation.runOnMainSync { parent.startActivity(intent) }
            checkNotNull(monitor.waitForActivityWithTimeout(6000)) { type.name }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun back(parent: Activity) {
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        await("return to ${parent.javaClass.simpleName}") { parent.hasWindowFocus() && !parent.isFinishing }
    }

    private fun checkHostLookup(add: AddComputerManually) {
        val title = add.getString(R.string.title_add_pc)
        val message = add.getString(R.string.msg_add_pc)
        await("add PC") { find(title) != null }
        // Both windows have the same title. Wait for focus to return before sending Back.
        val form = WindowInspector.getGlobalWindowViews().toList()
        fun formFocused() = form.any { it.hasWindowFocus() }
        await("host form focus") { formFocused() }
        val progress = SpinnerDialog.displayDialog(add, title, message)
        try {
            await("lookup progress focus") { !formFocused() && find(message) != null }
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            ui.waitForIdle(200, 1500)
            assertNotNull("Back must not cancel a pending host lookup", find(message))
        } finally {
            progress.dismiss()
        }
        await("return to add PC") { formFocused() && find(message) == null && find(title) != null }
    }

    private fun streamValues() = PreferenceConfiguration.readPreferences(context).run {
        listOf(width, height, fps, bitrate, mobileBitrate, separateMobileBitrate, adaptiveBitrate, hdrMode)
    }

    private fun hosts() = ComputerDatabaseManager(context).let { db ->
        try { db.allComputers.associateBy { it.uuid } } finally { db.close() }
    }

    private fun scrollForward() {
        for (node in nodes(ui.rootInActiveWindow)) {
            if (node.isVisibleToUser && node.isScrollable &&
                node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) break
        }
        Thread.sleep(330)
    }

    private fun search(settings: Activity) {
        val query = settings.getString(R.string.title_resolution_list).trim()
        fun setQuery(value: String) {
            val args = android.os.Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
            }
            await("search field") {
                nodes(ui.rootInActiveWindow).firstOrNull { it.isEditable }
                    ?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) == true
            }
        }
        setQuery(query)
        await("resolution result") { find(query) != null }
        click(query)
        ui.waitForIdle(200, 1500)
        await("resolution picker") {
            (find(settings.getString(R.string.miuix_custom_resolution)) != null).also { if (!it) scrollForward() }
        }
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        await("dismiss picker") { find(settings.getString(R.string.miuix_custom_resolution)) == null }
        setQuery("")
    }

    private fun streamMenu() {
        val screen = open(StreamMenuTestActivity::class.java)
        fun label(id: Int) = screen.getString(id)
        try {
            click(label(R.string.miuix_stream_menu_open))
            click(label(R.string.miuix_stream_display))
            await("stream display") { find(label(R.string.title_fps_list)) != null }
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            click(label(R.string.miuix_stream_edit_order))
            await("order editor") { find(label(R.string.miuix_stream_save_order)) != null }
            click(label(android.R.string.cancel))
            await("back from sorting") { find(label(R.string.miuix_stream_edit_order)) != null }
            ui.waitForIdle(250, 1500)
            await("scroll appearance") {
                (find(label(R.string.miuix_stream_menu_appearance)) != null).also { if (!it) scrollForward() }
            }
            click(label(R.string.miuix_stream_menu_appearance))
            await("menu opacity") { find(label(R.string.miuix_stream_menu_transparency)) != null }
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            await("main menu") { find(label(R.string.miuix_stream_edit_order)) != null }
        } finally {
            instrumentation.runOnMainSync { screen.finish() }
        }
    }

    @Test fun audioControlsInBothStyles() {
        val keys = listOf("ui_style", "list_audio_config", AudioSettings.PASSTHROUGH, AudioSettings.FORMAT,
            AudioSettings.SPATIAL, AudioSettings.BUFFER, AudioSettings.IEC, "checkbox_enable_audiofx")
        val before = prefs.all
        try {
            for (style in listOf("Miuix", "Expressive")) {
                check(prefs.edit().putString("ui_style", style).putString("list_audio_config", "2")
                    .putBoolean(AudioSettings.PASSTHROUGH, false).putString(AudioSettings.FORMAT, "auto")
                    .putBoolean(AudioSettings.SPATIAL, false).commit())
                val screen = open(StreamSettings::class.java)
                fun label(id: Int) = screen.getString(id).trim()
                try {
                    val query = android.os.Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                            label(R.string.category_audio_settings))
                    }
                    await("audio search") {
                        nodes(ui.rootInActiveWindow).firstOrNull { it.isEditable }
                            ?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, query) == true
                    }
                    click(label(R.string.title_audio_config_list))
                    click(label(R.string.audioconf_714surround))
                    await("7.1.4") { PreferenceConfiguration.readPreferences(context).audioConfiguration.channelCount == 12 }
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        click(label(R.string.audio_spatial))
                        await("spatial") { AudioSettings.read(prefs).spatial }
                    }
                    click(label(R.string.audio_passthrough))
                    await("passthrough controls") { find(label(R.string.audio_codec)) != null }
                    click(label(R.string.audio_codec))
                    click("AC-3")
                    await("AC-3") { AudioSettings.read(prefs).format == "ac3" }
                    await("IEC output") { find(label(R.string.audio_iec)) != null }
                    click(label(R.string.audio_passthrough))
                    await("restore local playback") { find(label(R.string.audio_codec)) == null }
                    assertEquals(android.os.Build.VERSION.SDK_INT >= 33, AudioSettings.read(prefs).spatial)
                } finally {
                    instrumentation.runOnMainSync { screen.finish() }
                    instrumentation.waitForIdleSync()
                }
            }
        } finally {
            val restore = prefs.edit()
            for (key in keys) when (val value = before[key]) {
                is String -> restore.putString(key, value)
                is Boolean -> restore.putBoolean(key, value)
                null -> restore.remove(key)
            }
            check(restore.commit())
        }
    }

    @Test fun appListRetainsStreamSettingsUntilReturningToHostList() {
        val existing = hosts().values.firstOrNull()
        val host = existing ?: com.limelight.nvstream.http.ComputerDetails().apply {
            uuid = java.util.UUID.randomUUID().toString()
            name = "Local test computer"
            manualAddress = com.limelight.nvstream.http.ComputerDetails.AddressTuple("127.0.0.1", 47989)
        }
        if (existing == null) {
            val db = ComputerDatabaseManager(context)
            try { check(db.updateComputer(host)) } finally { db.close() }
        }
        try {
            verifyAppListRetention(host)
        } finally {
            if (existing == null) {
                val db = ComputerDatabaseManager(context)
                try { db.deleteComputer(host) } finally { db.close() }
            }
        }
    }

    private fun verifyAppListRetention(host: com.limelight.nvstream.http.ComputerDetails) {
        val id = host.uuid
        val global = PreferenceConfiguration.readPreferences(context)
        val temporary = StreamDisplaySettings(1600, 900, 73, 29_500, PreferenceConfiguration.ResolutionSource.CUSTOM)
        val home = open(PcView::class.java)
        try {
            val apps = open(AppView::class.java, home) {
                putExtra(AppView.UUID_EXTRA, id)
                putExtra(AppView.NAME_EXTRA, host.name)
            }
            await("app list") { apps.hasWindowFocus() }
            // Put AppView through a real pause/resume cycle without starting anything on the PC.
            val stream = open(StreamMenuTestActivity::class.java, apps)
            await("simulated stream") { stream.hasWindowFocus() }
            instrumentation.runOnMainSync {
                val current = StreamSessionSettings.restore(context, null, id).preferences
                temporary.applyTo(current, mobile = false)
                current.absoluteMouseMode = !global.absoluteMouseMode
                stream.finish()
            }
            await("back to app list") { apps.hasWindowFocus() }
            instrumentation.runOnMainSync {
                val next = StreamSessionSettings.restore(context, null, id).preferences
                assertEquals(temporary, StreamDisplaySettings(next, next.bitrate))
                assertEquals(!global.absoluteMouseMode, next.absoluteMouseMode)
            }
            back(home)
            instrumentation.runOnMainSync {
                val fresh = StreamSessionSettings.restore(context, null, id).preferences
                assertEquals(StreamDisplaySettings(global, global.bitrate), StreamDisplaySettings(fresh, fresh.bitrate))
                assertEquals(global.absoluteMouseMode, fresh.absoluteMouseMode)
            }
        } finally {
            instrumentation.runOnMainSync {
                StreamSessionSettings.clear()
                home.finishAffinity()
            }
        }
    }

    @Test fun roundTrip() {
        val original = prefs.getString("ui_style", null)
        val initial = original ?: "Miuix"
        val streams = streamValues()
        val savedHosts = hosts()
        val hidden = context.getSharedPreferences(AppView.HIDDEN_APPS_PREF_FILENAME, 0)
        val originalHidden = hidden.all
        val sample = savedHosts.keys.firstNotNullOfOrNull { id ->
            val file = File(context.cacheDir, "applist/$id")
            if (!file.isFile) return@firstNotNullOfOrNull null
            val games = file.reader().use { NvHTTP.getAppListByReader(it) }
                .filterNot { it.appId.toString() in hidden.getStringSet(id, emptySet()).orEmpty() }
                .sortedBy { it.appName.lowercase() }
            if (games.size >= 2) id to games.first() else null
        }
        val home = open(PcView::class.java)
        try {
            sample?.let { (id, game) ->
                val before = hidden.getStringSet(id, emptySet()).orEmpty()
                check(hidden.edit().putStringSet(id, before + game.appId.toString()).commit())
            }
            val expectedHidden = hidden.all
            val settings = open(StreamSettings::class.java, home)
            val pages = listOf(
                BackupActivity::class.java to R.string.backup_title,
                CapabilityReportActivity::class.java to R.string.miuix_capability_report,
                AboutActivity::class.java to R.string.miuix_about_app_name,
                KeyboardLayoutEditorActivity::class.java to R.string.miuix_keys_edit_layout,
            )
            for (style in listOf(if (initial == "Expressive") "Miuix" else "Expressive", initial)) {
                val appearance = open(InterfaceSettingsActivity::class.java, settings)
                val styleLabel = appearance.getString(R.string.interface_style)
                click(styleLabel)
                click(if (style == "Miuix") "Miuix" else "Material 3 Expressive")
                await("style $style") { prefs.getString("ui_style", null) == style }
                Thread.sleep(550)
                back(settings)
                await("settings") { find(settings.getString(R.string.miuix_search_settings)) != null }
                assertEquals(streams, streamValues())
                search(settings)
                for ((type, id) in pages) {
                    val page = open(type, settings)
                    await(type.simpleName) { find(page.getString(id).trim()) != null }
                    if (type == KeyboardLayoutEditorActivity::class.java) {
                        click(page.getString(id))
                        await("keyboard canvas") { find(page.getString(R.string.miuix_keys_editor_tools)) != null }
                        Thread.sleep(500)
                        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                        await("layouts") { find(page.getString(id)) != null }
                    }
                    Thread.sleep(350)
                    back(settings)
                    android.util.Log.i("AuraParity", "$style ${type.simpleName} OK")
                }
                checkHostLookup(open(AddComputerManually::class.java, settings) as AddComputerManually)
                back(settings)
                val current = hosts()
                assertEquals(savedHosts.keys, current.keys)
                assertEquals(expectedHidden, hidden.all)
                for ((id, host) in savedHosts) {
                    assertEquals(host.name, current.getValue(id).name)
                    assertEquals(host.serverCert, current.getValue(id).serverCert)
                    val cache = File(context.cacheDir, "applist/$id")
                    if (!cache.isFile) continue
                    val apps = cache.reader().use { NvHTTP.getAppListByReader(it) }
                    val excluded = hidden.getStringSet(id, emptySet()).orEmpty()
                    val game = apps.filterNot { it.appId.toString() in excluded }.minByOrNull { it.appName.lowercase() } ?: continue
                    open(AppView::class.java, settings) {
                        putExtra(AppView.UUID_EXTRA, id)
                        putExtra(AppView.NAME_EXTRA, host.name)
                    }
                    await("cached game") { find(game.appName) != null }
                    if (sample != null && sample.first == id) {
                        assertNull(find(sample.second.appName))
                        android.util.Log.i("AuraParity", "$style hidden game filtered")
                    }
                    back(settings)
                    android.util.Log.i("AuraParity", "$style game list OK")
                }
                streamMenu()
                await("settings resumed") { find(settings.getString(R.string.miuix_search_settings)) != null }
                assertEquals(streams, streamValues())
            }
            back(home)
            await("host list") { find(home.getString(R.string.miuix_hosts)) != null }
        } finally {
            sample?.let { (id, _) ->
                @Suppress("UNCHECKED_CAST")
                val previous = originalHidden[id] as Set<String>?
                hidden.edit().putStringSet(id, previous).commit()
            }
            prefs.edit().putString("ui_style", original).commit()
            instrumentation.runOnMainSync { home.finishAffinity() }
        }
    }
}
