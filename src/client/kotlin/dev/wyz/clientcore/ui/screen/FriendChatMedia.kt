package dev.wyz.clientcore.ui.screen

import com.google.gson.JsonObject
import dev.globalphone.client.Photos
import dev.globalphone.core.audio.VoiceNote
import dev.wyz.clientcore.RiverRuntime
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.config.WaypointData
import dev.wyz.clientcore.module.impl.WaypointsModule
import dev.wyz.clientcore.net.RiverSocial
import net.minecraft.client.Minecraft
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Photos, voice messages and locations for the friends screen. The formats are the phone's. */
object FriendChatMedia {
    /** What River stores for one upload, less the 16 bytes encryption adds. */
    private const val MAX_BYTES = 512 * 1024 - 16

    private val pool = Executors.newSingleThreadExecutor { task -> Thread(task, "River-Media").apply { isDaemon = true } }

    class Picture(val bytes: ByteArray, val width: Int, val height: Int)

    // ------------------------------------------------------------------ downloads

    private val downloaded = object : LinkedHashMap<String, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?) = size > 30
    }
    private val loading = HashSet<String>()
    private val failed = HashSet<String>()

    /** The bytes of a photo or recording, or null while it loads. Render thread only. */
    fun bytes(peer: String, attach: JsonObject): ByteArray? {
        val id = attach.get("media")?.asString ?: return null
        downloaded[id]?.let { return it }
        if (id !in failed && loading.add(id)) {
            RiverSocial.media(peer, attach) { bytes ->
                loading.remove(id)
                if (bytes == null) failed.add(id) else downloaded[id] = bytes
            }
        }
        return null
    }

    fun unavailable(attach: JsonObject): Boolean = attach.get("media")?.asString.let { it == null || it in failed }

    /** A failed download is tried again when a chat is opened. */
    fun retry() = failed.clear()

    // ------------------------------------------------------------------ pictures

    /** A picture file as a JPEG no larger than [side], small enough to send. Slow; not for the render thread. */
    fun jpeg(file: Path, side: Int): Picture? = runCatching {
        if (Files.size(file) > 30L * 1024 * 1024) return null
        val source = Files.newInputStream(file).use { ImageIO.read(it) } ?: return null
        val scale = min(1f, side.toFloat() / max(source.width, source.height))
        val w = max(1, (source.width * scale).roundToInt())
        val h = max(1, (source.height * scale).roundToInt())
        // Halved until close, so a big screenshot does not come out jagged.
        var step: BufferedImage = source
        while (step.width / 2 >= w && step.height / 2 >= h) step = scaled(step, step.width / 2, step.height / 2)
        val small = scaled(step, w, h)
        for (quality in floatArrayOf(0.86f, 0.7f, 0.5f)) {
            val writer = ImageIO.getImageWritersByFormatName("jpg").next()
            val out = ByteArrayOutputStream()
            try {
                ImageIO.createImageOutputStream(out).use { stream ->
                    writer.output = stream
                    val settings = writer.defaultWriteParam
                    settings.compressionMode = ImageWriteParam.MODE_EXPLICIT
                    settings.compressionQuality = quality
                    writer.write(null, IIOImage(small, null, null), settings)
                }
            } finally {
                writer.dispose()
            }
            if (out.size() <= MAX_BYTES) return Picture(out.toByteArray(), w, h)
        }
        null
    }.getOrNull()

    private fun scaled(source: BufferedImage, w: Int, h: Int): BufferedImage {
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(source, 0, 0, w, h, null)
        g.dispose()
        return out
    }

    fun <T> background(work: () -> T, done: (T) -> Unit) {
        pool.submit {
            val result = work()
            Minecraft.getInstance().execute { done(result) }
        }
    }

    /** The newest screenshots, newest first. */
    fun screenshots(limit: Int): List<Path> = runCatching {
        val folder = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots")
        Files.list(folder).use { files ->
            files.filter { it.fileName.toString().lowercase().endsWith(".png") }.toList()
        }.sortedByDescending { Files.getLastModifiedTime(it).toMillis() }.take(limit)
    }.getOrDefault(emptyList())

    fun texture(key: String, bytes: ByteArray): Photos.Photo = Photos.of(key, bytes)

    // ------------------------------------------------------------------ voice

    private var recorder: VoiceNote.Recorder? = null
    private var player: VoiceNote.Player? = null
    var playing = ""
        private set

    val recording: Boolean get() = recorder != null
    val recordedMs: Long get() = recorder?.millis() ?: 0L
    val recordingFailed: Boolean get() = recorder?.failed() == true

    fun startRecording() {
        stopPlaying()
        recorder?.cancel()
        recorder = VoiceNote.Recorder("")
    }

    /** The recording and its length, or null if nothing worth sending was recorded. */
    fun finishRecording(): Pair<ByteArray, Long>? {
        val current = recorder ?: return null
        recorder = null
        val note = current.finish()
        if (note.isEmpty()) return null
        val ms = VoiceNote.millis(note)
        return if (ms >= 500) note to ms else null
    }

    fun cancelRecording() {
        recorder?.cancel()
        recorder = null
    }

    fun play(id: String, note: ByteArray): Boolean {
        stopPlaying()
        player = runCatching { VoiceNote.Player(note, "", 1f) }.getOrNull() ?: return false
        playing = id
        return true
    }

    /** How far through [id] is, or null if it is not the one playing. */
    fun progress(id: String): Float? {
        val current = player ?: return null
        if (current.done()) {
            stopPlaying()
            return null
        }
        return if (id == playing) current.progress() else null
    }

    fun stopPlaying() {
        player?.close()
        player = null
        playing = ""
    }

    fun clock(ms: Long): String = "${ms / 60000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

    // ------------------------------------------------------------------ locations

    private fun waypoints(): WaypointsModule? = ModuleRegistry.get<WaypointsModule>("waypoints")

    fun dimensionName(id: String): String = when (id) {
        "minecraft:overworld" -> "Overworld"
        "minecraft:the_nether" -> "Nether"
        "minecraft:the_end" -> "The End"
        else -> id.substringAfter(':')
    }

    /** Where this player stands, as a location message, or null outside a world. */
    fun here(client: Minecraft): JsonObject? {
        val player = client.player ?: return null
        val waypoints = waypoints() ?: return null
        return JsonObject().apply {
            addProperty("kind", "loc")
            addProperty("x", player.blockPosition().x)
            addProperty("y", player.blockPosition().y)
            addProperty("z", player.blockPosition().z)
            addProperty("dim", waypoints.currentDimension(client))
            addProperty("server", client.currentServer?.ip.orEmpty())
        }
    }

    /** Keeps a shared spot in River's waypoints for this world or server. */
    fun saveWaypoint(name: String, x: Int, y: Int, z: Int, dimension: String): Boolean {
        val client = Minecraft.getInstance()
        val waypoints = waypoints() ?: return false
        if (waypoints.storageKey(client) == null) return false
        val list = waypoints.waypointsHere(client)
        list.add(WaypointData(name = name.take(20), x = x, y = y, z = z, dimension = dimension, color = list.size))
        // A saved spot nobody can see would look like it failed.
        waypoints.enabled = true
        RiverRuntime.saveConfig()
        return true
    }
}
