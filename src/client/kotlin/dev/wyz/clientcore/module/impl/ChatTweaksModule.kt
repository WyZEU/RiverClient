package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.PlayerInfo
//? if >=1.21.10 {
import net.minecraft.network.chat.contents.objects.PlayerSprite
import net.minecraft.world.item.component.ResolvableProfile
//?}
import net.minecraft.network.chat.Component
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvents
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?}

/**
 * Chat quality of life: timestamps on every message, a ping sound when your
 * name is mentioned, and a longer scrollback. Nothing is sent or automated.
 */
class ChatTweaksModule : Module("chat_tweaks", "Chat Tweaks", "Timestamps, mention sound, history, filters", ModuleCategory.UTILITY, "item:minecraft:oak_hanging_sign", 8, 388, false) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    private companion object {
        const val SPAM_WINDOW_MS = 30_000L
        const val SPAM_MEMORY = 64

        /** Invite links, web addresses and server IPs. */
        val ADVERT = Regex(
            "discord\\.gg/|discord(?:app)?\\.com/invite|https?://|www\\.|" +
                "\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b|" +
                "\\b[a-z0-9-]{3,}\\.(?:net|com|gg|xyz|org|io|club|fun|pro)\\b",
            RegexOption.IGNORE_CASE
        )

        private val TOXIC_WORDS = listOf(
            "fuck", "motherfucker", "shit", "bullshit", "bitch", "bastard", "asshole", "dumbass", "jackass",
            "dick", "dickhead", "cunt", "pussy", "whore", "slut", "retard", "retarded",
            "faggot", "fag", "nigger", "nigga", "kys", "stfu", "kill yourself", "kill urself"
        )

        /**
         * Whole words only, so "class" and "Scunthorpe" pass. A letter typed several times still
         * matches ("fuuuck"), but a doubled letter must stay doubled, so "Niger" is not "nigger".
         */
        val TOXIC: Regex = TOXIC_WORDS.joinToString("|", "(?<![a-z])(?:", ")(?:s|es|ed|ing|er|ers|y)?(?![a-z])") { word ->
            word.split(' ').joinToString("\\s+") { part ->
                Regex("(.)\\1*").findAll(part).joinToString("") { run ->
                    val letter = run.value[0]
                    if (run.value.length >= 2) "$letter{2,}" else "$letter+"
                }
            }
        }.toRegex()
    }

    private var lastMentionAt = 0L
    private var lastSentText = ""
    private var lastSentAt = 0L

    /** Last line that made it to chat, for both repeat-hiding and the copy key. */
    private var lastIncomingText = ""

    override val keybindLabel: String = "Copy last message"

    fun timestamps(): Boolean = active && effectiveChatTweaks().timestamps

    fun longerHistory(): Boolean = active && effectiveChatTweaks().longerHistory

    fun stackRepeats(): Boolean = active && effectiveChatTweaks().stackRepeats
    fun keepChatBetweenServers(): Boolean = active && effectiveChatTweaks().keepBetweenServers

    fun chatHeads(): Boolean = active && effectiveChatTweaks().chatHeads

    /**
     * The sender's face for a chat line, or null.
     *
     * 1.21.10 gave text a way to carry a player head (an object component), so from there
     * the head is part of the line itself - it wraps, scrolls, fades and stacks with the
     * message and needed no rendering code of ours. Before 1.21.10 there is no such thing,
     * and a face is a live skin texture that a font glyph cannot point at, so older
     * versions simply do not get heads.
     */
    fun chatHead(message: Component): Component? {
//? if >=1.21.10 {
        if (!chatHeads()) return null
        val sender = senderOf(message.string) ?: return null
        return Component.`object`(PlayerSprite(ResolvableProfile.createResolved(sender.profile), true))
//?} else {
/*        return null
*///?}
    }

    /**
     * Who a line is from, going by the player list. Big servers send chat as plain system
     * text in their own format ("[MVP+] Name: gg", "Name » gg"), so there is no sender
     * field to read - the name is found in the text instead. The earliest whole-word
     * match in the opening characters wins, and the longest name breaks a tie, so "Ann"
     * does not claim a line from "Anna".
     */
    private fun senderOf(text: String): PlayerInfo? {
        val players = Minecraft.getInstance().connection?.onlinePlayers ?: return null
        val opening = text.take(64)
        var best: PlayerInfo? = null
        var bestAt = Int.MAX_VALUE
        var bestLength = 0
        for (info in players) {
            val name = info.profile.name ?: continue
            if (name.length < 3) continue
            val at = wordIndex(opening, name)
            if (at < 0) continue
            if (at < bestAt || (at == bestAt && name.length > bestLength)) {
                best = info
                bestAt = at
                bestLength = name.length
            }
        }
        return best
    }

    private fun wordIndex(text: String, word: String): Int {
        var from = 0
        while (true) {
            val i = text.indexOf(word, from, ignoreCase = true)
            if (i < 0) return -1
            if (!isNameChar(text.getOrNull(i - 1)) && !isNameChar(text.getOrNull(i + word.length))) return i
            from = i + 1
        }
    }

    private fun isNameChar(c: Char?): Boolean = c != null && (c.isLetterOrDigit() || c == '_')

    /**
     * A message reduced to what decides "same message again": the timestamp is stripped,
     * because with timestamps on, two identical lines a minute apart are different
     * strings, and stacking the same second would miss the point.
     */
    fun normalize(text: String): String = stripTimestamp(text).trim()

    private fun stripTimestamp(text: String): String =
        text.removePrefix("[").let { rest ->
            val close = rest.indexOf("] ")
            if (close == 5 && rest.getOrNull(2) == ':') rest.substring(close + 2) else text
        }

    /** When each line was last shown, for [hideSpam]. Bounded by [SPAM_WINDOW_MS] and [SPAM_MEMORY]. */
    private val recentLines = LinkedHashMap<String, Long>()

    /**
     * Whether an incoming line should be left out of chat, per the filters that are on.
     *
     * [repeatOfPrevious] is true when the line equals the one just shown. With stacking on,
     * that case belongs to stacking ("gg [2x]"), so the spam filter leaves it alone; the other
     * filters still apply. River's own lines and the echo of what you just sent are never hidden.
     */
    fun shouldHide(raw: String, repeatOfPrevious: Boolean): Boolean {
        if (!active) return false
        val cfg = effectiveChatTweaks()
        if (!cfg.hideSpam && !cfg.hideAds && !cfg.hideToxic) return false
        val line = normalize(raw)
        if (line.isEmpty() || line.startsWith("[River]")) return false
        val now = System.currentTimeMillis()
        if (lastSentText.isNotEmpty() && now - lastSentAt < 3000 && line.contains(lastSentText, ignoreCase = true)) return false

        if (cfg.hideToxic && TOXIC.containsMatchIn(leetToLetters(line))) return true
        if (cfg.hideAds && ADVERT.containsMatchIn(line)) return true
        if (!cfg.hideSpam) return false

        recentLines.entries.removeIf { now - it.value > SPAM_WINDOW_MS }
        val seenAt = recentLines.put(line, now)
        while (recentLines.size > SPAM_MEMORY) recentLines.remove(recentLines.keys.first())
        if (seenAt == null) return false
        return !(repeatOfPrevious && cfg.stackRepeats)
    }

    private fun leetToLetters(text: String): String = buildString(text.length) {
        for (c in text.lowercase()) {
            append(
                when (c) {
                    '0' -> 'o'
                    '1' -> 'i'
                    '3' -> 'e'
                    '4', '@' -> 'a'
                    '5', '$' -> 's'
                    else -> c
                }
            )
        }
    }

    override fun onKeybindPressed(client: Minecraft): Boolean {
        if (!active) return true
        if (lastIncomingText.isEmpty()) return true
        client.keyboardHandler.clipboard = lastIncomingText
        client.gui.chat.addMessage(
            Component.literal("[River] ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal("Copied the last message").withStyle(ChatFormatting.GRAY))
        )
        return true
    }

    /** Called from the outgoing-chat mixin so we never ding on our own messages. */
    fun onOutgoingMessage(raw: String) {
        lastSentText = raw.trim()
        lastSentAt = System.currentTimeMillis()
    }

    /** Called from the chat mixin for every incoming message. */
    fun onIncomingMessage(raw: String) {
        normalize(raw).takeIf { it.isNotEmpty() }?.let { lastIncomingText = it }
        if (!active || !effectiveChatTweaks().mentionSound) return
        val client = Minecraft.getInstance()
        val name = client.user?.name ?: return
        if (!raw.contains(name, ignoreCase = true)) return

        val now = System.currentTimeMillis()
        // Suppress our own message echoing back: it carries our name as the sender.
        if (lastSentText.isNotEmpty() && now - lastSentAt < 3000 && raw.contains(lastSentText, ignoreCase = true)) {
            return
        }
        // Also skip the classic "<Name> ..." / "Name: ..." self-sender prefixes.
        val trimmed = raw.trimStart()
        if (trimmed.startsWith("<$name>", ignoreCase = true) || trimmed.startsWith("$name:", ignoreCase = true)) {
            return
        }
        if (now - lastMentionAt < 800) return
        lastMentionAt = now
        client.soundManager.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.4f))
    }

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Chat"))
        list.add(BoolSetting("Timestamps", { mutableChatTweaks().timestamps }, { mutableChatTweaks().timestamps = it }))
        list.add(BoolSetting("Mention sound", { mutableChatTweaks().mentionSound }, { mutableChatTweaks().mentionSound = it }))
        list.add(BoolSetting("Longer history", { mutableChatTweaks().longerHistory }, { mutableChatTweaks().longerHistory = it }))
        list.add(BoolSetting("Stack repeated messages", { mutableChatTweaks().stackRepeats }, { mutableChatTweaks().stackRepeats = it }))
        list.add(BoolSetting("Keep chat when changing servers", { mutableChatTweaks().keepBetweenServers }, { mutableChatTweaks().keepBetweenServers = it }))
//? if >=1.21.10 {
        list.add(BoolSetting("Chat heads", { mutableChatTweaks().chatHeads }, { mutableChatTweaks().chatHeads = it }))
//?}
        list.add(SectionSetting("Filter"))
        list.add(BoolSetting("Hide spam", { mutableChatTweaks().hideSpam }, { mutableChatTweaks().hideSpam = it }))
        list.add(BoolSetting("Hide advertising", { mutableChatTweaks().hideAds }, { mutableChatTweaks().hideAds = it }))
        list.add(BoolSetting("Hide toxic messages", { mutableChatTweaks().hideToxic }, { mutableChatTweaks().hideToxic = it }))
    }
}
