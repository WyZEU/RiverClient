package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.settings.ChoiceSetting
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.module.settings.hint
import net.minecraft.client.Minecraft

/**
 * Auto GG: says gg in chat when a game ends on a server. It reads the end-of-game lines the
 * big minigame servers print (Hypixel's "Reward Summary", "1st Killer", "WINNER!" and the
 * like), waits the delay you set, and sends once per game. Never in singleplayer.
 */
class AutoGGModule : Module("autogg", "Auto GG", "Says gg when a game ends", ModuleCategory.UTILITY, "item:minecraft:cake", 8, 520, false) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    fun message(): String = MESSAGES.getOrElse(scalar("message", 0)) { MESSAGES[0] }
    fun delaySeconds(): Int = scalar("delay", 1).coerceIn(0, 5)

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Message"))
        list.add(ChoiceSetting("Say", MESSAGES, { message() }, { setScalar("message", MESSAGES.indexOf(it).coerceAtLeast(0)) }))
        list.add(IntSetting("Delay", 0, 5, { delaySeconds() }, { setScalar("delay", it) }, "s")
            .hint("Only on servers, once per game."))
    }

    /** When the pending gg goes out (System.currentTimeMillis), or 0 when none is waiting. */
    private var sendAt = 0L

    override fun tick(client: Minecraft) {
        if (sendAt == 0L || System.currentTimeMillis() < sendAt) return
        sendAt = 0L
        client.player?.connection?.sendChat(message())
    }

    companion object {
        val MESSAGES = listOf("gg", "GG", "Good game", "gg wp")

        /** Exact pieces of the lines servers print when a game ends. Case matters on purpose. */
        private val TRIGGERS = listOf(
            "Reward Summary", "1st Killer - ", "WINNER!", "VICTORY!", "Winner: ", "Winner - ",
            "won the game!", "GAME OVER!", "You won!", "You lost!", "Match Results"
        )
        /** A title that means the game is over: the whole title, not a piece of it. */
        private val TITLES = setOf("VICTORY!", "VICTORY", "DEFEAT!", "DEFEAT", "GAME OVER!", "GAME OVER", "YOU WIN!", "YOU LOSE!")
        private const val COOLDOWN_MS = 20_000L
        private var lastTrigger = 0L

        /** Whether [line] is a server's end of game line, and not a player saying the same words. */
        fun endsGame(line: String, players: Collection<String>): Boolean {
            if (TRIGGERS.none { line.contains(it) }) return false
            return speaker(line, players) == null
        }

        /** The player who typed [line], for "<name> text", "name: text" and "name » text". */
        fun speaker(line: String, players: Collection<String>): String? {
            val trimmed = line.trimStart()
            if (trimmed.startsWith("<")) return trimmed.substringAfter('<').substringBefore('>')
            val cut = line.indexOfFirst { it == ':' || it == '\u00bb' }
            if (cut <= 0) return null
            // Only the word right before the separator: a winner line can carry names earlier on.
            val word = line.substring(0, cut).split(Regex("[^A-Za-z0-9_]+")).lastOrNull { it.isNotEmpty() } ?: return null
            return players.firstOrNull { it == word }
        }

        private fun module(client: Minecraft): AutoGGModule? {
            val module = ModuleRegistry.get<AutoGGModule>("autogg") ?: return null
            if (!module.active || client.currentServer == null || client.isLocalServer) return null
            return module
        }

        private fun arm(module: AutoGGModule) {
            val now = System.currentTimeMillis()
            if (now - lastTrigger < COOLDOWN_MS) return
            lastTrigger = now
            module.sendAt = now + module.delaySeconds() * 1000L
        }

        /** Called with every chat line as it arrives (ChatComponentMixin). */
        @JvmStatic
        fun onChatMessage(text: String) {
            val client = Minecraft.getInstance()
            val module = module(client) ?: return
            val players = client.connection?.onlinePlayers?.mapNotNull { nameOf(it) } ?: emptyList()
            // Your own gg already in chat (typed, or sent by the server) means there is nothing left to say.
            val own = client.user.name
            if (module.sendAt != 0L && speaker(text, players) == own && text.substringAfterLast(own).trim(' ', ':', '>', '\u00bb').equals("gg", true)) {
                module.sendAt = 0L
                return
            }
            if (endsGame(text, players)) arm(module)
        }

        /** Called with every title the server puts up (GuiMixin). */
        @JvmStatic
        fun onTitle(text: String) {
            val module = module(Minecraft.getInstance()) ?: return
            if (text.trim() in TITLES) arm(module)
        }

        private fun nameOf(info: net.minecraft.client.multiplayer.PlayerInfo): String? =
//? if >=1.21.9 {
            info.profile.name()
//?} else {
/*            info.profile.name
*///?}
    }
}
