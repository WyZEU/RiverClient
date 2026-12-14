package dev.wyz.clientcore.module

import dev.wyz.clientcore.config.SharedHudStyle
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.ColorSetting
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.ui.ClientUi

/** Both editors rebuild this list each frame. Hiding a row leaves its profile value intact. */
fun addHudPanelSettings(
    list: MutableList<Setting>,
    style: () -> SharedHudStyle,
    glassAvailable: Boolean,
    padding: Boolean,
    border: Boolean,
    usesAccent: Boolean
) {
    // Older profiles can have a checked but completely invisible panel.
    fun hasFill() = style().showBackground && style().backgroundOpacity > 0
    fun hasBorder() = style().showBorder && style().borderOpacity > 0

    list.add(SectionSetting("Background"))
    list.add(BoolSetting("Background", ::hasFill, { on ->
        val st = style()
        st.showBackground = on
        if (on && st.backgroundOpacity <= 0) st.backgroundOpacity = SharedHudStyle().backgroundOpacity
    }))
    if (hasFill()) {
        if (glassAvailable) list.add(BoolSetting("Glass", { style().glass }, { style().glass = it }))
        list.add(ColorSetting("Color", false, {
            style().backgroundColor.takeIf { it >= 0 } ?: (ClientUi.PANEL_SOFT and 0xFFFFFF)
        }, { style().backgroundColor = it and 0xFFFFFF }))
        list.add(IntSetting("Opacity", 1, 255, { style().backgroundOpacity }, { style().backgroundOpacity = it }))
        list.add(IntSetting("Rounded corners", 0, 8, { style().cornerRadius }, { style().cornerRadius = it }, "px"))
        if (padding) list.add(IntSetting("Padding", 2, 20, { style().padding }, { style().padding = it }, "px"))
    }

    // Outline-only is a supported style, so Border stays independent of Background.
    if (!border) return
    list.add(SectionSetting("Border"))
    list.add(BoolSetting("Border", ::hasBorder, { on ->
        val st = style()
        st.showBorder = on
        if (on && st.borderOpacity <= 0) st.borderOpacity = SharedHudStyle().borderOpacity
    }))
    if (hasBorder()) {
        list.add(IntSetting("Border opacity", 1, 255, { style().borderOpacity }, { style().borderOpacity = it }))
        if (!usesAccent) list.add(ColorSetting("Border color", false, {
            style().accentColor.takeIf { it >= 0 } ?: (ClientUi.BORDER and 0xFFFFFF)
        }, { style().accentColor = it and 0xFFFFFF }))
    }
}
