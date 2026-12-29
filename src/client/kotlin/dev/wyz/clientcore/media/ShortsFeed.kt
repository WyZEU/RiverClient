package dev.wyz.clientcore.media

import com.google.gson.Gson
import dev.globalphone.core.rtc.FrameStore
import dev.wyz.clientcore.bridge.DesktopBridge
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.ShortsModule
import java.io.DataInputStream
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.Executors

/**
 * The game's end of the Shorts feed. The River launcher runs YouTube in a window that is never
 * shown and sends the video over a local socket (launcher/src/shorts.js); keys, clicks and the
 * wheel go back the same way. Nothing here touches the Minecraft server.
 */
object ShortsFeed {
    enum class State { LOADING, NO_LAUNCHER, OFFLINE, PLAYING }
    private class Info { var port = 0; var token = "" }

    private const val OFFLINE = 1
    private const val NEEDS_SIGN_IN = 2
    /** How long without being drawn before the video is paused (F1, title screen). */
    private const val HIDDEN_AFTER_MS = 600L

    val frames = FrameStore()
    @Volatile var state = State.LOADING
        private set
    /** When the page last asked for a sign-in, 0 if it never did. */
    @Volatile var signInAskedAt = 0L
        private set

    @Volatile private var socket: Socket? = null
    @Volatile private var connecting = false
    @Volatile private var retryAt = 0L
    private var drawnAt = 0L
    private var shown = true
    private var sentVolume = -1
    private var signInWanted = false
    private val out = Executors.newSingleThreadExecutor { r -> Thread(r, "River Shorts out").apply { isDaemon = true } }

    /** Called each time the panel is drawn: connects the first time. */
    fun drawn() {
        drawnAt = System.currentTimeMillis()
        if (socket == null && !connecting && drawnAt >= retryAt) connect()
    }

    /** Opens the launcher's sign-in window, as soon as the feed is connected. */
    fun signIn() {
        signInWanted = true
    }

    fun tick() {
        val current = socket ?: return
        val module = ModuleRegistry.get<ShortsModule>("shorts")
        if (module == null || !module.active) {
            // Switched off: closing the socket closes the page, so the sound stops too.
            socket = null
            runCatching { current.close() }
            return
        }
        if (signInWanted) {
            signInWanted = false
            send("signin")
        }
        val visible = System.currentTimeMillis() - drawnAt < HIDDEN_AFTER_MS
        if (visible != shown) {
            shown = visible
            send(if (visible) "show" else "hide")
        }
        val volume = module.volume()
        if (volume != sentVolume) {
            sentVolume = volume
            send("volume $volume")
        }
    }

    fun send(line: String) {
        val current = socket ?: return
        out.execute { runCatching { current.getOutputStream().write("$line\n".toByteArray()) } }
    }

    private fun connect() {
        connecting = true
        Thread({
            var connected = false
            try {
                val file = DesktopBridge.riverDataRoot().resolve("River Client").resolve("bridge").resolve("shorts.json")
                val info = Gson().fromJson(Files.readString(file), Info::class.java)
                Socket("127.0.0.1", info.port).use { s ->
                    s.getOutputStream().write("${info.token}\n".toByteArray())
                    connected = true
                    shown = true
                    sentVolume = -1
                    socket = s
                    state = State.LOADING
                    read(DataInputStream(s.getInputStream().buffered(1 shl 16)))
                }
            } catch (_: Exception) {
                // No launcher, or the feed was closed.
            } finally {
                socket = null
                frames.clear()
                state = if (connected) State.LOADING else State.NO_LAUNCHER
                retryAt = System.currentTimeMillis() + 2000
                connecting = false
            }
        }, "River Shorts").apply { isDaemon = true }.start()
    }

    /** Frames are width, height, then BGRA pixels. A zero width is a message instead. */
    private fun read(input: DataInputStream) {
        var buffer = ByteArray(0)
        while (true) {
            val w = input.readInt()
            val h = input.readInt()
            if (w == 0) {
                if (h == NEEDS_SIGN_IN) signInAskedAt = System.currentTimeMillis()
                if (h == OFFLINE) {
                    frames.clear()
                    state = State.OFFLINE
                }
                continue
            }
            if (w !in 1..1080 || h !in 1..1920) return
            val size = w * h * 4
            if (buffer.size < size) buffer = ByteArray(size)
            input.readFully(buffer, 0, size)
            var i = 0
            while (i < size) {
                val blue = buffer[i]
                buffer[i] = buffer[i + 2]
                buffer[i + 2] = blue
                i += 4
            }
            frames.putRgba(buffer, w, h)
            state = State.PLAYING
        }
    }
}
