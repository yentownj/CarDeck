package io.github.cardeck.app.spike

import org.junit.Assert.*
import org.junit.Test

class ShellDisplayWindowTest {
    @Test fun amapCardFullscreenAndReconnectKeepTheRealDisplayDensity() {
        val name = "cardeck-map-amap"
        val card = Triple(836, 392, 192)
        val full = ShellDisplayWindow.resizeTarget(name, card, 1440, 480, 280)
        assertEquals(Triple(1440, 480, 192), full)
        assertNull(ShellDisplayWindow.resizeTarget(name, full, 0, 0, 0))
        assertNull(ShellDisplayWindow.resizeTarget(name, full, 1440, 480, 240))
        assertEquals(card, ShellDisplayWindow.resizeTarget(name, full, 836, 392, 240))
        assertEquals(Triple(1920, 720, 280), ShellDisplayWindow.resizeTarget(name, null, 1920, 720, 280))
    }

    @Test fun onlyAmapPinsDpiAndDetachNeverResizes() {
        val old = Triple(1280, 480, 160)
        for (name in listOf("cardeck-map-baidu", "cardeck-map-google", "cardeck-d1", "hypercar-media-card")) {
            assertEquals(Triple(1280, 480, 240), ShellDisplayWindow.resizeTarget(name, old, 1280, 480, 240))
            assertNull(ShellDisplayWindow.resizeTarget(name, old, 0, 0, 0))
        }
    }
}
