package com.limelight

import android.app.Activity
import android.content.Intent
import android.preference.PreferenceManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK
import android.view.KeyEvent
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.computers.ComputerDatabaseManager
import com.limelight.nvstream.http.NvHTTP
import com.limelight.preferences.AddComputerManually
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.preferences.StreamSettings
import com.limelight.ui.miuix.*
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
        it.isVisibleToUser && (it.text?.toString()?.trim() == text || it.contentDescription?.toString()?.trim() == text)
    }

    private fun await(label: String, condition: () -> Boolean) {
        repeat(60) {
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

    private fun streamValues() = PreferenceConfiguration.readPreferences(context).run {
        listOf(width, height, fps, bitrate, mobileBitrate, separateMobileBitrate, adaptiveBitrate, hdrMode)
    }

    private fun hosts() = ComputerDatabaseManager(context).let { db ->
        try { db.allComputers.associateBy { it.uuid } } finally { db.close() }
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
        await("resolution picker") { find(settings.getString(R.string.miuix_custom_resolution)) != null }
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
            click(label(R.string.miuix_stream_menu_appearance))
            await("menu opacity") { find(label(R.string.miuix_stream_menu_transparency)) != null }
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            await("main menu") { find(label(R.string.miuix_stream_edit_order)) != null }
        } finally {
            instrumentation.runOnMainSync { screen.finish() }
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
                val add = open(AddComputerManually::class.java, settings)
                await("add PC") { find(add.getString(R.string.title_add_pc)) != null }
                Thread.sleep(400)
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
