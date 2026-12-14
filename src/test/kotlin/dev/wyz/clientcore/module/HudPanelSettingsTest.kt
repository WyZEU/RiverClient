package dev.wyz.clientcore.module

import dev.wyz.clientcore.config.SharedHudStyle
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HudPanelSettingsTest {
    private var style = SharedHudStyle()
    private fun rows(glass: Boolean = true, padding: Boolean = true, accent: Boolean = false) =
        buildList { addHudPanelSettings(this, { style }, glass, padding, border = true, usesAccent = accent) }
            .filterNot { it is SectionSetting }
    private fun toggle(name: String) = rows().filterIsInstance<BoolSetting>().single { it.label == name }

    @Test fun `hiding the fill removes its controls and restores all values on re-enable`() {
        style = SharedHudStyle(backgroundColor = 0x112233, backgroundOpacity = 72, cornerRadius = 7, padding = 12)
        val before = style.copy()
        repeat(3) {
            toggle("Background").set(false)
            assertEquals(listOf("Background", "Border"), rows().map(Setting::label))
            toggle("Background").set(true)
            assertEquals(listOf("Background", "Glass", "Color", "Opacity", "Rounded corners", "Padding", "Border"),
                rows().map(Setting::label))
            assertEquals(before, style)
        }
    }

    @Test fun `outline only keeps its own controls and avoids duplicate accent pickers`() {
        toggle("Border").set(true)
        toggle("Background").set(false)
        assertEquals(listOf("Background", "Border", "Border opacity", "Border color"), rows().map(Setting::label))
        assertFalse(rows(accent = true).any { it.label == "Border color" })
        toggle("Border").set(false)
        assertEquals(listOf("Background", "Border"), rows().map(Setting::label))
    }

    @Test fun `zero opacity in legacy profiles can be switched on again`() {
        style = SharedHudStyle(backgroundOpacity = 0, showBorder = true, borderOpacity = 0)
        assertFalse(toggle("Background").get())
        assertFalse(toggle("Border").get())
        toggle("Background").set(true)
        toggle("Border").set(true)
        assertTrue(style.backgroundOpacity > 0 && style.borderOpacity > 0)
    }

    @Test fun `hide unavailable glass and unsupported padding without editing the profile`() {
        assertEquals(listOf("Background", "Color", "Opacity", "Rounded corners", "Border"),
            rows(glass = false, padding = false).map(Setting::label))
        assertTrue(style.glass)
    }
}
