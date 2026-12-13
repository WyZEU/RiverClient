package dev.wyz.clientcore.privacy

import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component

/** Whether a friend's live video is on screen, during which River takes no screenshots. */
object PrivacyGuard {
    private const val LINGER_MS = 500L

    @Volatile private var shownAt = 0L

    @JvmStatic
    val faceOnScreen: Boolean get() = System.currentTimeMillis() - shownAt < LINGER_MS

    /** Call every time the video is drawn. */
    fun faceShown() {
        shownAt = System.currentTimeMillis()
    }

    @JvmStatic
    fun refuseScreenshot() {
        val message = Component.literal("Screenshots are off while a friend's video is on screen.")
//? if >=26.1 {
/*        Minecraft.getInstance().player?.sendSystemMessage(message)
*///?} else {
        Minecraft.getInstance().player?.displayClientMessage(message, true)
//?}
    }
}
