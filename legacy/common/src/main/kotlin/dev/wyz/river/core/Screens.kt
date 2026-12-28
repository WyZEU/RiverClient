package dev.wyz.river.core

/** Right Shift: every module with its switch; click a name for its settings. */
class MenuScreen(private var open: Module? = null) : RiverScreen() {
    private class Hit(val x: Int, val y: Int, val w: Int, val h: Int, val run: () -> Unit)

    private val hits = ArrayList<Hit>()
    private var binding: Setting.Keybind? = null
    private var scroll = 0
    private var maxScroll = 0

    override fun draw(d: Draw, mouseX: Int, mouseY: Int) {
        hits.clear()
        val w = minOf(360, d.width - 16)
        val h = minOf(220, d.height - 16)
        val x = (d.width - w) / 2
        val y = (d.height - h) / 2

        d.fill(0, 0, d.width, d.height, Theme.SCRIM)
        d.fill(x - 1, y - 1, w + 2, h + 2, Theme.BORDER)
        d.fill(x, y, w, h, Theme.PANEL)

        val module = open
        d.text(module?.title ?: "River", x + 10, y + 9, if (module == null) Theme.ACCENT else Theme.TEXT)
        val action = if (module == null) "Edit HUD" else "Back"
        button(d, x + w - d.textWidth(action) - 22, y + 5, d.textWidth(action) + 14, 16, action, mouseX, mouseY) {
            if (module == null) River.platform.open(HudEditorScreen()) else show(null)
        }
        d.fill(x, y + HEADER - 1, w, 1, Theme.BORDER)

        val top = y + HEADER + 6
        val visible = (h - HEADER - 12) / (ROW + GAP)
        if (module == null) modules(d, x, top, w, visible, mouseX, mouseY) else settings(d, module, x, top, w, visible, mouseX, mouseY)
    }

    private fun modules(d: Draw, x: Int, top: Int, w: Int, visible: Int, mouseX: Int, mouseY: Int) {
        val columns = if (w >= 280) 2 else 1
        val cell = (w - 12 - (columns - 1) * GAP) / columns
        val rows = (River.modules.size + columns - 1) / columns
        maxScroll = maxOf(0, rows - visible)
        scroll = scroll.coerceIn(0, maxScroll)
        River.modules.forEachIndexed { i, module ->
            val row = i / columns - scroll
            if (row < 0 || row >= visible) return@forEachIndexed
            val cx = x + 6 + i % columns * (cell + GAP)
            val cy = top + row * (ROW + GAP)
            row(d, cx, cy, cell, mouseX, mouseY)
            d.text(module.title, cx + 8, cy + 6, if (module.enabled) Theme.TEXT else Theme.MUTED)
            // The switch is hit-tested first, so it wins over the row under it.
            if (module.settings.isNotEmpty()) hits.add(Hit(cx, cy, cell - 34, ROW) { show(module) })
            else hits.add(Hit(cx, cy, cell - 34, ROW) { toggle(module) })
            switch(d, cx + cell - 28, cy + 5, module.enabled)
            hits.add(Hit(cx + cell - 34, cy, 34, ROW) { toggle(module) })
        }
    }

    private fun settings(d: Draw, module: Module, x: Int, top: Int, w: Int, visible: Int, mouseX: Int, mouseY: Int) {
        maxScroll = maxOf(0, module.settings.size - visible)
        scroll = scroll.coerceIn(0, maxScroll)
        module.settings.drop(scroll).take(visible).forEachIndexed { i, setting ->
            val cy = top + i * (ROW + GAP)
            val cx = x + 6
            val cw = w - 12
            row(d, cx, cy, cw, mouseX, mouseY)
            d.text(setting.label, cx + 8, cy + 6, Theme.TEXT)
            fun value(text: String, color: Int = Theme.MUTED) = d.text(text, cx + cw - 8 - d.textWidth(text), cy + 6, color)
            when (setting) {
                is Setting.Toggle -> switch(d, cx + cw - 28, cy + 5, module.on(setting))
                is Setting.Choice -> value(setting.options[module.choice(setting)])
                is Setting.Keybind -> if (binding === setting) value("Press a key", Theme.ACCENT)
                else value(River.platform.keyName(codeOf(module, setting)))
            }
            hits.add(Hit(cx, cy, cw, ROW) { change(module, setting) })
        }
    }

    /** A key setting of 0 means the version's default key, which only the platform knows. */
    private fun codeOf(module: Module, setting: Setting.Keybind): Int {
        val saved = module.data.get(setting.key)?.asInt
        if (saved != null) return saved
        return if (module === River.zoomModule) River.platform.zoomKey else setting.default
    }

    private fun change(module: Module, setting: Setting) {
        when (setting) {
            is Setting.Toggle -> module.data.addProperty(setting.key, !module.on(setting))
            is Setting.Choice -> module.data.addProperty(setting.key, (module.choice(setting) + 1) % setting.options.size)
            is Setting.Keybind -> binding = setting
        }
        River.save()
    }

    private fun toggle(module: Module) {
        module.enabled = !module.enabled
        River.save()
    }

    private fun show(module: Module?) {
        open = module
        binding = null
        scroll = 0
    }

    private fun row(d: Draw, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int) {
        val hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + ROW
        d.fill(x, y, w, ROW, if (hover) Theme.ROW_HOVER else Theme.ROW)
    }

    private fun switch(d: Draw, x: Int, y: Int, on: Boolean) {
        d.fill(x, y, 20, 10, if (on) Theme.ACCENT else Theme.OFF)
        d.fill(if (on) x + 11 else x + 1, y + 1, 8, 8, Theme.TEXT)
    }

    private fun button(d: Draw, x: Int, y: Int, w: Int, h: Int, label: String, mouseX: Int, mouseY: Int, run: () -> Unit) {
        val hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h
        d.fill(x, y, w, h, if (hover) Theme.OFF else Theme.ROW)
        d.text(label, x + (w - d.textWidth(label)) / 2, y + 4, Theme.TEXT)
        hits.add(Hit(x, y, w, h, run))
    }

    override fun click(mouseX: Int, mouseY: Int, button: Int) {
        if (button != 0) return
        hits.lastOrNull { mouseX >= it.x && mouseX < it.x + it.w && mouseY >= it.y && mouseY < it.y + it.h }?.run?.invoke()
    }

    override fun scroll(mouseX: Int, mouseY: Int, direction: Int) {
        scroll = (scroll - direction).coerceIn(0, maxScroll)
    }

    override fun key(code: Int, escape: Boolean): Boolean {
        val waiting = binding
        val module = open
        if (waiting != null && module != null) {
            // Escape while waiting clears the key; -1 is never reported by keyDown.
            module.data.addProperty(waiting.key, if (escape) -1 else code)
            binding = null
            River.save()
            return true
        }
        if (escape && module != null) {
            show(null)
            return true
        }
        return false
    }

    override fun closed() = River.save()

    private companion object {
        const val HEADER = 26
        const val ROW = 20
        const val GAP = 4
    }
}

/** Drag the HUD boxes; the wheel resizes the one under the mouse. */
class HudEditorScreen : RiverScreen() {
    private class Box(val module: HudModule, val x: Float, val y: Float, val w: Float, val h: Float)

    private var boxes = emptyList<Box>()
    private var dragging: HudModule? = null
    private var grabX = 0f
    private var grabY = 0f
    private var screenWidth = 0
    private var screenHeight = 0

    init {
        showing = true
    }

    override fun draw(d: Draw, mouseX: Int, mouseY: Int) {
        showing = true
        screenWidth = d.width
        screenHeight = d.height
        d.fill(0, 0, d.width, d.height, 0x60000000)
        boxes = River.hudModules.filter { it.enabled }.mapNotNull { module ->
            val (w, h) = module.size(River.platform, d, true) ?: return@mapNotNull null
            Box(module, module.left(d, w), module.top(d, h), w * module.scale, h * module.scale)
        }
        River.drawHud(d, sample = true)
        boxes.forEach { box ->
            val color = if (box.module === dragging || box.contains(mouseX, mouseY)) Theme.ACCENT else 0x60FFFFFF
            outline(d, box.x.toInt() - 1, box.y.toInt() - 1, box.w.toInt() + 2, box.h.toInt() + 2, color)
        }
        val hint = "Drag to move, scroll to resize, right-click to reset"
        d.text(hint, (d.width - d.textWidth(hint)) / 2, d.height / 2 - 4, Theme.TEXT)
    }

    private fun Box.contains(mouseX: Int, mouseY: Int) = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h

    private fun outline(d: Draw, x: Int, y: Int, w: Int, h: Int, color: Int) {
        d.fill(x, y, w, 1, color)
        d.fill(x, y + h - 1, w, 1, color)
        d.fill(x, y + 1, 1, h - 2, color)
        d.fill(x + w - 1, y + 1, 1, h - 2, color)
    }

    private fun boxAt(mouseX: Int, mouseY: Int) = boxes.lastOrNull { it.contains(mouseX, mouseY) }

    override fun click(mouseX: Int, mouseY: Int, button: Int) {
        val box = boxAt(mouseX, mouseY) ?: return
        if (button == 1) {
            box.module.resetPosition()
            River.save()
            return
        }
        dragging = box.module
        grabX = mouseX - box.x
        grabY = mouseY - box.y
    }

    override fun drag(mouseX: Int, mouseY: Int) {
        val module = dragging ?: return
        val box = boxes.firstOrNull { it.module === module } ?: return
        val freeX = screenWidth - box.w
        val freeY = screenHeight - box.h
        if (freeX > 0) module.fx = (mouseX - grabX) / freeX
        if (freeY > 0) module.fy = (mouseY - grabY) / freeY
    }

    override fun release() {
        dragging = null
        River.save()
    }

    override fun scroll(mouseX: Int, mouseY: Int, direction: Int) {
        val module = boxAt(mouseX, mouseY)?.module ?: return
        module.scale = module.scale + direction * 0.1f
        River.save()
    }

    override fun key(code: Int, escape: Boolean): Boolean {
        if (!escape) return false
        River.platform.open(MenuScreen())
        return true
    }

    override fun closed() {
        showing = false
        River.save()
    }

    companion object {
        /** Set while the editor is up, so the HUD behind it is not drawn a second time. */
        var showing = false
            private set
    }
}
