package com.limelight.streaming

import android.os.Build
import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.binding.audio.AudioCodec
import com.limelight.binding.audio.AudioSettings
import com.limelight.binding.audio.AndroidAudioRenderer
import com.limelight.binding.input.virtual_controller.VirtualController
import com.limelight.binding.input.virtual_keyboard.*
import com.limelight.nvstream.mdns.*
import com.limelight.nvstream.jni.MoonBridge
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.backup.SettingsBackup
import java.net.InetAddress
import java.net.Inet4Address
import java.net.Inet6Address
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class StreamRegressionDeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val prefix = "aura-test-" + UUID.randomUUID() + "-"
    private val opened = mutableSetOf<String>()
    private val ctx = object : android.content.ContextWrapper(inst.targetContext) {
        override fun getSharedPreferences(name: String, mode: Int): android.content.SharedPreferences {
            opened.add(prefix + name)
            return super.getSharedPreferences(prefix + name, mode)
        }
    }

    @org.junit.After fun removeTestPreferences() {
        opened.forEach { inst.targetContext.deleteSharedPreferences(it) }
    }

    @Test fun f13CombosSurviveReloadEvenWithAnInvalidNeighbor() {
        val saved = listOf(listOf(29), listOf(113, 326))
        assertEquals(saved, com.limelight.ui.state.StreamCombos.decode("29;bad;113,326"))
    }

    @Test fun repeatedDiscoveryAfterFailedInitialLookup() {
        var count=0
        val listener=object: MdnsDiscoveryListener {
            override fun notifyComputerAdded(computer: MdnsComputer): Boolean = ++count > 1
            override fun notifyDiscoveryFailure(e: Exception) = Unit
        }
        val agent = if(Build.VERSION.SDK_INT>=34) NsdManagerDiscoveryAgent(ctx,listener) else JmDNSDiscoveryAgent(ctx,listener)
        val method=MdnsDiscoveryAgent::class.java.getDeclaredMethod("reportNewComputer", String::class.java, Integer.TYPE, Array<Inet4Address>::class.java, Array<Inet6Address>::class.java)
        method.isAccessible=true
        fun announce()=method.invoke(agent, "TEST", 47989, arrayOf(InetAddress.getByName("127.0.0.1") as Inet4Address), emptyArray<Inet6Address>())
        announce()
        check(count==1)
        announce()
        announce()
        assertEquals(2,count)
        agent.stopDiscovery()
        announce()
        assertEquals(3,count)
    }

    @Test fun importedControllerFitsNewDisplay() {
        var outside=false
        inst.runOnMainSync {
            val frame=FrameLayout(ctx)
            frame.layout(0,0,1920,1080)
            val pad=VirtualController(null,frame,ctx)
            pad.refreshLayout(PreferenceConfiguration.readPreferences(ctx))
            for (mode in listOf(VirtualController.ControllerMode.MoveButtons, VirtualController.ControllerMode.ResizeButtons)) {
                pad.controllerMode = mode
                pad.hide()
                assertEquals(VirtualController.ControllerMode.Active, pad.controllerMode)
                pad.show()
            }
            val element=pad.elements.first()
            val config=element.configuration
            config.put("LEFT",2900).put("TOP",1200).put("WIDTH",100).put("HEIGHT",100)
            config.put("CANVAS_WIDTH",3200).put("CANVAS_HEIGHT",1440)
            element.loadConfiguration(config)
            val params=element.layoutParams as FrameLayout.LayoutParams
            assertEquals(1740, params.leftMargin)
            assertEquals(900, params.topMargin)
            config.remove("CANVAS_WIDTH")
            config.remove("CANVAS_HEIGHT")
            element.loadConfiguration(config)
            outside=params.leftMargin+params.width>frame.width || params.topMargin+params.height>frame.height
            pad.removeElements()
        }
        assertFalse("Large-display layout can put the control fully outside the new display",outside)
    }

    @Test fun settingsRestoreMustNotReapplyEarlierDraft() {
        val original=SettingsBackup.snapshot(ctx)
        val layout=KeyboardLayoutStore(ctx).active().copy(id=UUID.randomUUID().toString(),name="imported")
        val draft=KeyboardDraftStore(ctx,"stream")
        try {
            draft.write(layout.copy(name="older-edit"))
            val kv=mapOf("active" to layout.id, "layouts" to org.json.JSONArray().put(KeyboardLayoutJson.encode(layout)).toString())
            val toImport = original.toMutableMap().also {
                it["virtual-keyboard"] = kv
                it["settings"] = original.getValue("settings") + ("list_fps" to "60")
            }
            SettingsBackup.restore(ctx,SettingsBackup.decode(SettingsBackup.encode(toImport)))
            val saved=KeyboardLayoutStore(ctx).active()
            assertEquals("imported",saved.name)
            val editor=draft.read(saved.id)?:saved
            assertEquals(saved.name, editor.name)
            val settings = KeyboardDraftStore(ctx, "settings")
            val copy = settings.readAll().values.single { it.name.endsWith("older-edit") }
            assertNotEquals(layout.id, copy.id)
            assertTrue(copy.id.startsWith("recovered-"))
            SettingsBackup.restore(ctx, toImport)
            assertEquals(setOf(copy.id), settings.readAll().keys)
            assertNull(draft.read(layout.id))
        } finally {
            draft.remove(layout.id)
            SettingsBackup.restore(ctx,original)
        }
    }

    @Test fun restoreBadComboThenReadMenu() {
        val store = ctx.getSharedPreferences("stream_menu", 0)
        val before = store.getString("key_combos", null)
        val width = store.getInt(com.limelight.ui.state.MENU_WIDTH_KEY, -1)
        try {
            store.edit().putStringSet("key_combos", setOf("Ctrl+Z")).apply()
            val menu = com.limelight.ui.state.StreamMenuPreferences(ctx, null)
            assertFalse(menu.combos.isEmpty())
            assertFalse(store.contains("key_combos"))
            assertEquals(width,store.getInt(com.limelight.ui.state.MENU_WIDTH_KEY, -1))
        } finally {
            store.edit().putString("key_combos", before).apply()
        }
    }

    @Test fun lostTrackMustRecoverLocally() {
        var retries=0
        val renderer=AndroidAudioRenderer(ctx,false,AudioSettings(),false,{retries++}) {}
        val stereo=MoonBridge.AUDIO_CONFIGURATION_STEREO
        try {
            renderer.prepare(stereo,true)
            assertEquals(0,renderer.setup(stereo,48000,240,AudioCodec.OPUS.id))
            renderer.start()
            val track=renderer.javaClass.getDeclaredField("track").apply { isAccessible=true }
            val old=track.get(renderer) as android.media.AudioTrack
            old.release()
            repeat(5) { renderer.playDecodedAudio(ShortArray(480)) }
            assertNotSame(old,track.get(renderer))
            assertEquals(0,retries)
        } finally { renderer.cleanup() }
    }
}
