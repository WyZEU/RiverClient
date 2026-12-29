package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.ClientCore
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.ActionSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.module.settings.hint
import dev.wyz.clientcore.ui.screen.RiverListScreen
import net.minecraft.client.Minecraft
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?}

/**
 * Shows a made-up name instead of yours in everything drawn on your screen, for recording
 * and streaming. Only the drawing changes: the server, and everyone on it, sees your name.
 */
class NickHiderModule : Module("nick_hider", "Nick Hider", "Hide your name on screen", ModuleCategory.UTILITY, "item:minecraft:paper", 8, 8, false) {

    companion object {
        /** Read by StringDecomposerMixin for every string drawn, so it holds them ready. */
        @Volatile @JvmStatic var realName: String? = null
        @Volatile @JvmStatic var shownName: String = "Player"

        @JvmStatic
        fun apply(text: String): String {
            val real = realName ?: return text
            var at = text.indexOf(real)
            if (at < 0) return text
            // A name of plain letters can also be part of a word ("Red" in "Redstone").
            val wholeWord = real.all { it.isLetter() }
            val out = StringBuilder(text.length)
            var from = 0
            while (at >= 0) {
                val end = at + real.length
                val afterColor = at >= 2 && text[at - 2] == '\u00A7'
                val alone = !wholeWord || ((at == 0 || afterColor || !isNameChar(text[at - 1])) && (end == text.length || !isNameChar(text[end])))
                out.append(text, from, at).append(if (alone) shownName else real)
                from = end
                at = text.indexOf(real, from)
            }
            return out.append(text, from, text.length).toString()
        }

        private fun isNameChar(c: Char) = c.isLetterOrDigit() || c == '_'
    }

    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    private fun names(): MutableList<String> = ClientCore.config.nickList()

    /** Runs every tick, on or off, so switching the module off brings the real name back. */
    fun sync(client: Minecraft) {
        shownName = names().firstOrNull() ?: "Player"
        // Names under three letters would also be found inside ordinary words.
        realName = if (active) client.user.name.takeIf { it.length >= 3 } else null
    }

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Name"))
        list.add(
            ActionSetting("Shown name", "Edit") {
                val client = Minecraft.getInstance()
                client.setScreen(
                    RiverListScreen(
                        client.screen, "Nick Hider", "edit", "Name to show instead of yours", 16, 1,
                        items = { names() }, isChecked = null, onToggle = {},
                        onAdd = { names().add(it) }, onRemove = { names().removeAt(it) }
                    )
                )
            }.hint("Player if empty")
        )
    }
}
