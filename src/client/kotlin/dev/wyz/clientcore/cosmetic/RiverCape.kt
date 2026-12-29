package dev.wyz.clientcore.cosmetic

import com.mojang.blaze3d.platform.NativeImage
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.CapeModule
import dev.wyz.clientcore.nametag.EffectRoster
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.DynamicTexture
/*
  Two different boundaries meet here, so they are two guards rather than one.

  PlayerSkin moved package and grew a Patch API in 1.21.9. The McId to
  Identifier rename did not happen until 1.21.11. Wrapping both in one condition meant
  1.21.9 had to pick a side and was wrong either way.
*/
//? if >=1.21.9 {
import net.minecraft.core.ClientAsset
import net.minecraft.world.entity.player.PlayerSkin
import java.util.Optional
//?} else {
/*import net.minecraft.client.resources.PlayerSkin
*///?}
import dev.wyz.clientcore.compat.McId
import java.util.UUID

/**
 * The River cape cosmetics. Several static pixel-art capes; the chosen one is patched
 * into a player's render state (see AvatarCapeMixin) and vanilla's CapeLayer renders it
 * with the free cloth sway. You pick your style in the Cape module; other River users
 * see your exact style through the presence roster.
 */
object RiverCape {

    /** The built-in styles, in the order released builds saved them (casaeullo is index 6). Only ever append. Ids must be lowercase a-z only (the presence worker strips anything else). */
    private val BUILTIN_STYLES = listOf(
        "river", "axie", "hardcore", "eclipse", "eightball", "halloween", "casaeullo", "plus", "gilded",
        "ember", "forest", "sunset", "storm", "galaxy",
        "royal", "prism", "custom", "fox", "booster", "christmas",
        "koipond", "jellyfish", "newyear"
    )

    private val BUILTIN_LABELS = listOf(
        "River", "Axie", "Hardcore", "Eclipse", "8-Ball", "Halloween", "Casaeullo", "Plus", "Gilded",
        "Ember", "Forest", "Sunset", "Storm", "Galaxy",
        "Royal", "Prism", "My Cape", "Fox", "Booster", "Christmas",
        "Koi Pond", "Jellyfish", "New Year"
    )

    /** How many built-in capes there are; server capes are numbered after them (see CapeModule). */
    val BUILTIN_COUNT: Int get() = BUILTIN_STYLES.size

    /**
     * Every style, aligned by index with [LABELS]: the built-in ones, then the server capes
     * this PC has redeemed. Only appended to, so a saved index keeps pointing at its cape.
     */
    val STYLES: List<String>
        get() = BUILTIN_STYLES + ServerCapes.styleIds()

    /** Display names for the wardrobe UI, aligned by index with [STYLES]. */
    val LABELS: List<String>
        get() = BUILTIN_LABELS + ServerCapes.labels()

    /** River Plus capes: wearable while Plus is on (the server keeps the same list). */
    val PLUS = setOf("plus", "gilded", "royal", "prism", "koipond", "jellyfish")

    /** The capes that play a loop of frames: the Plus ones, the Booster and the New Year cape. */
    private val ANIMATED = PLUS + "booster" + "newyear"

    /**
     * The animated capes are `<id>_0.png` and so on (60 of them if not in [SLOW]), played in a loop. A frame's
     * texture is only loaded once something shows it, so only capes being worn cost memory.
     * The wardrobe cards keep the still `<id>.png`.
     */
    private const val FRAMES = 60
    private const val FRAME_MS = 33L // 30 frames a second: a two-second loop

    /** The pixel art ones are slower and longer: this many frames, 12 a second. Made by scripts/capes/pix.py. */
    private val SLOW = mapOf("koipond" to 96, "jellyfish" to 48, "newyear" to 72)
    private const val SLOW_MS = 83L

    /** The texture to show for this style right now: the current frame for an animated cape. */
    @JvmStatic
    fun frame(style: String): String {
        if (style !in ANIMATED) return style
        val now = dev.wyz.clientcore.dev.DevClock.millis()
        val slow = SLOW[style]
        return "${style}_${if (slow != null) now / SLOW_MS % slow else now / FRAME_MS % FRAMES}"
    }

    /** The player's own picture. It stays on this PC: other players see the River cape. */
    const val CUSTOM = "custom"
    private const val CUSTOM_FILE = "custom_cape.png"
    private var customStamp = -1L
    private var customCheckedAt = 0L

    private fun customPath() = dev.wyz.clientcore.config.ConfigService.riverDirectory().resolve(CUSTOM_FILE)

    /** Starts the player's cape from the River one if there is none yet, and shows them the file. */
    fun openCustomCape() {
        runCatching {
            val path = customPath()
            if (!java.nio.file.Files.exists(path)) {
                RiverCape::class.java.getResourceAsStream("/assets/clientcore/textures/cape/river.png")?.use { java.nio.file.Files.copy(it, path) }
            }
            val os = System.getProperty("os.name", "").lowercase()
            val opener = if ("win" in os) "explorer" else if ("mac" in os) "open" else "xdg-open"
            ProcessBuilder(opener, path.parent.toString()).start()
        }
    }

    /** Loads the player's picture again when the file changes, so edits show while the game runs. */
    private fun ensureCustomTexture() {
        val now = System.currentTimeMillis()
        if (now - customCheckedAt < 1000L) return
        customCheckedAt = now
        runCatching {
            val path = customPath()
            val stamp = if (java.nio.file.Files.exists(path)) java.nio.file.Files.getLastModifiedTime(path).toMillis() else 0L
            if (stamp == customStamp) return
            customStamp = stamp
            var image = if (stamp > 0L) java.nio.file.Files.newInputStream(path).use { NativeImage.read(it) } else null
            // A cape picture is twice as wide as it is tall. Anything else would come out scrambled.
            if (image != null && (image.width != image.height * 2 || image.width > 4096)) {
                image.close()
                image = null
            }
            val shown = image ?: RiverCape::class.java.getResourceAsStream("/assets/clientcore/textures/cape/river.png")!!.use { NativeImage.read(it) }
            sizes[CUSTOM] = intArrayOf(shown.width, shown.height)
//? if >=1.21.5 {
            Minecraft.getInstance().textureManager.register(textureId(CUSTOM), DynamicTexture({ "river-cape-custom" }, shown))
//?} else {
/*            Minecraft.getInstance().textureManager.register(textureId(CUSTOM), DynamicTexture(shown))
*///?}
        }
    }

    /** Capes taken out of River. They keep their slot (saved numbers point at slots), nobody can pick them, and anyone still wearing one is shown the River cape. */
    private val RETIRED = setOf("axie", "eightball", "forest")

    fun retired(style: String): Boolean = style in RETIRED

    /** Capes that only exist during their season (see Seasons): style id to season id. */
    private val SEASONAL = mapOf("halloween" to "halloween", "christmas" to "christmas")

    /**
     * False for a seasonal cape outside its season, unless this player earned it for good
     * (SeasonEvent). It leaves the wardrobe, and someone still wearing it is shown the River
     * cape instead until it is back.
     */
    @JvmStatic
    fun available(style: String): Boolean {
        if (style in RETIRED) return false
        if (style == "newyear") return dev.wyz.clientcore.ui.SeasonEvent.hasNewYearCape()
        val season = SEASONAL[style] ?: return true
        return dev.wyz.clientcore.ui.Seasons.unlocked(season)
    }

//? if >=1.21.9 {
    private val assets = HashMap<String, ClientAsset.ResourceTexture>()
//?} else {
/**///?}
    private val loaded = HashSet<String>()
    private val sizes = HashMap<String, IntArray>()

    private fun textureId(style: String) = McId.fromNamespaceAndPath("clientcore", "textures/cape/$style.png")

/*
  ClientAsset, and the PlayerSkin.Patch API that consumes it, both arrived in 1.21.9,
  so this follows that boundary rather than the rename one.
*/
//? if >=1.21.9 {
    private fun assetFor(style: String): ClientAsset.ResourceTexture =
        assets.getOrPut(style) { val id = textureId(style); ClientAsset.ResourceTexture(id, id) }
//?} else {
/**///?}

    /** Drops what was remembered about a style, so its art is loaded again on the next use. */
    fun forget(style: String) {
        loaded.remove(style)
        sizes.remove(style)
    }

    private fun ensureTexture(style: String) {
        if (style == CUSTOM) return ensureCustomTexture()
        if (!loaded.add(style)) return
        if (style.startsWith(SERVER_WINGS)) return ensureServerWings(style)
        runCatching {
            val stream = if (style.startsWith(ServerCapes.PREFIX)) {
                ServerCapes.open(style) ?: run { loaded.remove(style); return }
            } else {
                RiverCape::class.java.getResourceAsStream("/assets/clientcore/textures/cape/$style.png") ?: return
            }
            val image = stream.use { NativeImage.read(it) }
            sizes[style] = intArrayOf(image.width, image.height)
//? if >=1.21.5 {
            Minecraft.getInstance().textureManager.register(textureId(style), DynamicTexture({ "river-cape-$style" }, image))
//?} else {
/*            Minecraft.getInstance().textureManager.register(textureId(style), DynamicTexture(image))
*///?}
        }
    }

    private val SERVER_WINGS = "elytra_" + ServerCapes.PREFIX

    /**
     * Server capes are uploaded as a cape only, which leaves the wings' part of the picture empty.
     * The wings are cut from the cape's back here: its art in the middle, its edge colours around.
     */
    private fun ensureServerWings(style: String) {
        runCatching {
            val stream = ServerCapes.open(style.removePrefix("elytra_")) ?: run { loaded.remove(style); return }
            stream.use { NativeImage.read(it) }.use { cape ->
                val k = cape.width / 64
                if (k < 1 || cape.height < 32 * k) return
                val wings = NativeImage(cape.width, cape.height, true)
                for (y in 0 until 22 * k) for (x in 22 * k until 46 * k) {
                    if (!onWing(x / k, y / k)) continue
                    val fromX = (x - 34 * k).coerceIn(k, 11 * k - 1)
                    val fromY = (y - 3 * k).coerceIn(k, 17 * k - 1)
//? if >=1.21.2 {
                    wings.setPixel(x, y, cape.getPixel(fromX, fromY))
//?} else {
/*                    wings.setPixelRGBA(x, y, cape.getPixelRGBA(fromX, fromY))
*///?}
                }
//? if >=1.21.5 {
                Minecraft.getInstance().textureManager.register(textureId(style), DynamicTexture({ "river-cape-$style" }, wings))
//?} else {
/*                Minecraft.getInstance().textureManager.register(textureId(style), DynamicTexture(wings))
*///?}
            }
        }
    }

    /** The visible parts of the elytra in the 64 x 32 layout, as scripts/draw-capes.mjs cuts them. */
    private fun onWing(u: Int, v: Int): Boolean {
        if (v == 0 && u in 31 until 40 || v == 1 && u in 32 until 34 || v in 11..21 && u == 22) return true
        if (v < 2) return false
        val left = when { v < 4 -> 34; v < 11 -> 35; v < 16 -> 36; v < 19 -> 37; v < 21 -> 38; else -> 39 }
        val right = when { v < 3 -> 42; v < 4 -> 43; v < 7 -> 44; v < 11 -> 45; else -> 46 }
        return u in left until right
    }

    /** Texture id for UI previews (registers the texture on first use). */
    @JvmStatic
//? if >=1.21.11 {
    fun previewTexture(style: String): McId {
//?} else {
/*    fun previewTexture(style: String): McId {
*///?}
        ensureTexture(style)
        return textureId(style)
    }

    /** Actual pixel size of a cape texture, `[width, height]`. Logical layout is always 64x32. */
    @JvmStatic
    fun textureSize(style: String): IntArray {
        ensureTexture(style)
        return sizes[style] ?: intArrayOf(64, 32)
    }

    /** A cape being tried on in the Cosmetics screen: only on your own screen, never saved or sent. */
    @JvmStatic
    var tryOn: String? = null

    /** The cape style this player should wear, or null for none. Self reads the module;
     *  remote players come from the presence roster. */
    @JvmStatic
    fun capeStyleFor(uuid: UUID): String? {
        val self = Minecraft.getInstance().user.profileId
        if (uuid == self) {
            tryOn?.let { return it }
            val module = ModuleRegistry.get<CapeModule>("cape") ?: return null
            // The Booster cape ends with the boost: once the server stops listing it as yours, you stop
            // seeing it too, rather than keeping it on your own screen.
            return if (module.active) module.selectedStyle().takeIf { available(it) && !(it == "booster" && CapeEntitlements.locked(it)) } ?: STYLES[0] else null
        }
        // The roster knows who earned Halloween. Christmas expires for everyone,
        // even if an older presence server is still advertising the cape.
        if (!dev.wyz.clientcore.module.impl.CosmeticsModule.showOthersCapes()) return null
        return EffectRoster.remoteCapeStyle(uuid)?.takeIf {
            it in STYLES && it !in RETIRED && (it != "christmas" || available(it))
        }
    }

    /**
     * The patched skin per player skin, with the cape frame it was made for. Asked for every
     * player with a River cape on every frame, the copy is only made again when the skin or the
     * cape's frame changes, rather than every time.
     */
    private val patched = HashMap<PlayerSkin, Pair<String, PlayerSkin>>()

    /** Returns a copy of the skin with the given cape style patched in. */
    @JvmStatic
    fun applyCape(skin: PlayerSkin, style: String): PlayerSkin {
        val frame = frame(style)
        patched[skin]?.let { (madeFor, result) -> if (madeFor == frame) return result }
        if (patched.size > 256) patched.clear()
        return patch(skin, style, frame).also { patched[skin] = frame to it }
    }

    private fun patch(skin: PlayerSkin, style: String, frame: String): PlayerSkin {
        ensureTexture(frame)
        // The elytra get their own texture: the cape's art cut into the wing shape. Vanilla
        // would otherwise stretch the cape over the wings.
        val wings = "elytra_$style"
        ensureTexture(wings)
//? if >=1.21.9 {
        val wingAsset = Optional.of(assetFor(wings))
        val patch = PlayerSkin.Patch.create(Optional.empty(), Optional.of(assetFor(frame)), wingAsset, Optional.empty())
        return skin.with(patch)
//?} else {
/*        return PlayerSkin(skin.texture(), skin.textureUrl(), textureId(frame), textureId(wings), skin.model(), skin.secure())
*///?}
    }
}
