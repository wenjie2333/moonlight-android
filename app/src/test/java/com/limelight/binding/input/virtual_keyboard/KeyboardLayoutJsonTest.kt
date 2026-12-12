package com.limelight.binding.input.virtual_keyboard

import org.junit.Assert.*
import org.junit.Test

class KeyboardLayoutJsonTest {
    private val extra = KeyboardLayer(name = "副层", visible = false)
    private val key = VirtualKey(label = "左键", keys = listOf(VirtualMouseBinding.Left.code),
        layerBindings = listOf(LayerBinding(extra.id)))
    private val main = KeyboardLayer(name = "主层", keys = listOf(key))
    private val layout = KeyboardLayout(name = "测试", layers = listOf(main, extra))

    @Test fun roundTripWithUtf8Bom() {
        val text = "\uFEFF" + KeyboardLayoutJson.encode(layout)
        assertEquals(layout, KeyboardLayoutJson.read(text.byteInputStream()))
    }

    @Test fun deletedLayerBindingsAreDiscarded() {
        val json = KeyboardLayoutJson.encode(layout.copy(layers = listOf(main)))
        assertTrue(KeyboardLayoutJson.decodeMoonlight(json).layers.single().keys.single().layerBindings.isEmpty())
    }

    @Test fun duplicateLayerOrControlIdsAreRejected() {
        for (other in listOf(main.copy(keys = emptyList()), extra.copy(keys = listOf(key)))) {
            val json = KeyboardLayoutJson.encode(layout.copy(layers = listOf(main, other)))
            assertThrows(IllegalArgumentException::class.java) { KeyboardLayoutJson.decodeMoonlight(json) }
        }
    }

    @Test fun futureVersionIsRejected() {
        val json = KeyboardLayoutJson.encode(layout).put("version", 999)
        assertThrows(IllegalArgumentException::class.java) { KeyboardLayoutJson.decodeMoonlight(json) }
    }

    @Test fun oversizedImportIsRejectedBeforeParsing() {
        val bytes = ByteArray(2 * 1024 * 1024 + 1)
        assertThrows(IllegalArgumentException::class.java) { KeyboardLayoutJson.read(bytes.inputStream()) }
    }
}
