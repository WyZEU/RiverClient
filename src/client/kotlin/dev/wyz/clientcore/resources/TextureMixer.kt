package dev.wyz.clientcore.resources

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.wyz.clientcore.config.ConfigService
import dev.wyz.clientcore.net.RemoteIconCache
import dev.wyz.clientcore.resources.TextureCategories.Category
import dev.wyz.clientcore.resources.TextureCategories.Look
import dev.wyz.clientcore.ui.screen.RiverTexturePickerScreen
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.packs.PackSelectionScreen
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import dev.wyz.clientcore.compat.McId
import net.minecraft.server.packs.PackResources
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.repository.Pack
import net.minecraft.server.packs.repository.PackRepository
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?}

/**
 * The texture picker's engine. Every installed pack (and vanilla) is read for which files it
 * has in each category. Picks say which pack each category comes from, and applying them
 * writes those files, plus the models that draw them ([PickWriter]), into one generated folder
 * pack, "River Picks", which goes on top of everything else so the picks win.
 */
object TextureMixer {
    const val VANILLA = "vanilla"
    private const val OUTPUT_NAME = "River Picks"
    const val OUTPUT_ID = "file/$OUTPUT_NAME"

    /** Raised when what gets written changes, so packs built before that are offered a rebuild. */
    private const val BUILD = 2

    /**
     * One pack as the picker sees it: which files it has, per category. The list is empty when a
     * pack changes only the model. [stamp] tells whether the zip has changed since it was read.
     */
    class Source(val id: String, val name: String, val pack: Pack, val files: Map<String, List<String>>, val stamp: String?)

    data class Preset(val name: String, val picks: Map<String, String>)

    /** The packs that were read, vanilla first. Null until the first read is done. */
    @Volatile var sources: List<Source>? = null
        private set

    /** How many packs have each category. */
    @Volatile var counts: Map<String, Int> = emptyMap()
        private set

    /** The enabled packs, top of the list first: what the game shows where nothing is picked. */
    @Volatile private var enabled: List<Source> = emptyList()

    /** Goes up when a pack changed, so card images from an older read are not reused. */
    @Volatile var generation = 0
        private set

    @Volatile var applying = false
        private set

    /** Category id to pack id, as last applied. */
    val picks = LinkedHashMap<String, String>()
    val favorites = LinkedHashSet<String>()
    val presets = ArrayList<Preset>()
    private var loaded = false
    private var build = 0

    /** Adds the Texture picker button to the vanilla resource pack screen. */
    fun install() {
        ScreenEvents.AFTER_INIT.register { client, screen, width, _ ->
            if (screen !is PackSelectionScreen) return@register
            // The same screen class lists data packs; only the resource pack one gets the button.
            if ((screen.title.contents as? TranslatableContents)?.key != "resourcePack.title") return@register
//? if >=26.1 {
/*            Screens.getWidgets(screen).add(
*///?} else {
            Screens.getButtons(screen).add(
//?}
                Button.builder(Component.literal("Texture picker")) {
                    // Closing commits whatever was changed in the vanilla list first.
                    screen.onClose()
                    client.setScreen(RiverTexturePickerScreen(client.screen))
                }.bounds(width - 112, 6, 104, 20).build()
            )
        }
    }

    // ------------------------------------------------------------------ reading packs

    /** Reads the packs on a background thread. A zip that has not changed is not read twice. */
    fun rescan() {
        load()
        val client = Minecraft.getInstance()
        val repository = client.resourcePackRepository
        val packs = repository.availablePacks.filter { it.id == VANILLA || (it.id.startsWith("file/") && it.id != OUTPUT_ID) }
        val order = repository.selectedIds.reversed()
        val folder = client.resourcePackDirectory
        Thread({ read(packs, order, folder) }, "River-Textures").apply { isDaemon = true }.start()
    }

    @Synchronized
    private fun read(packs: List<Pack>, order: List<String>, folder: Path) {
        // Items, Blocks and Other come from vanilla's own lists, so they match this version.
        if (TextureCategories.perTexture.isEmpty()) {
            packs.firstOrNull { it.id == VANILLA }?.let { vanilla -> runCatching { OpenPack(vanilla).use(TextureCategories::build) } }
        }
        val before = sources.orEmpty().associateBy { it.id }
        val read = packs.mapNotNull { pack ->
            val stamp = stampOf(pack, folder)
            before[pack.id]?.takeIf { stamp != null && it.stamp == stamp } ?: runCatching { readSource(pack, stamp) }.getOrNull()
        }
        val sorted = read.filter { it.id == VANILLA } + read.filter { it.id != VANILLA }.sortedBy { it.name.lowercase() }
        val byId = sorted.associateBy { it.id }
        val tally = HashMap<String, Int>()
        sorted.forEach { source -> source.files.keys.forEach { tally.merge(it, 1, Int::plus) } }
        // Set on the render thread, all together, so no frame sees half of it.
        Minecraft.getInstance().execute {
            if (sorted.any { before[it.id] !== it }) {
                generation++
                previewBytes.clear()
                closePreviews()
            }
            counts = tally
            enabled = order.mapNotNull { byId[it] }
            sources = sorted
        }
    }

    /** What the game shows for [category] where nothing is picked: the top enabled pack that has it. */
    fun inOrder(category: Category): Source? = enabled.firstOrNull { it.files.containsKey(category.id) }

    /** Null for a pack that is a folder: its files can change without the folder showing it. */
    private fun stampOf(pack: Pack, folder: Path): String? {
        if (pack.id == VANILLA) return VANILLA
        val file = folder.resolve(pack.id.removePrefix("file/")).toFile()
        return if (file.isFile) "${file.lastModified()}:${file.length()}" else null
    }

    /** A pack held open, read through plain paths. */
    private class OpenPack(pack: Pack) : PackFiles, AutoCloseable {
        // 26.3 hands a pack over as a stream of layers; the first is the pack itself.
        val resources: PackResources =
//? if >=26.3 {
/*            pack.open().toList().first()
*///?} else {
            pack.open()
//?}

        override fun read(path: String): ByteArray? = runCatching {
            val id = if (':' in path) McId.fromNamespaceAndPath(path.substringBefore(':'), path.substringAfter(':')) else McId.withDefaultNamespace(path)
            resources.getResource(PackType.CLIENT_RESOURCES, id)?.get()?.use { it.readBytes() }
        }.getOrNull()

        override fun list(dir: String): List<String> {
            val out = ArrayList<String>()
            resources.listResources(PackType.CLIENT_RESOURCES, "minecraft", dir) { found, _ -> out += found.path }
            return out
        }

        override fun close() = resources.close()
    }

    private fun readSource(pack: Pack, stamp: String?): Source = OpenPack(pack).use { open ->
        val listed = open.list("textures").toHashSet()
        val shapes = if (pack.id == VANILLA) emptySet() else shapesOf(open)
        val files = LinkedHashMap<String, List<String>>()
        TextureCategories.every().forEach { category ->
            val found = TextureCategories.filesIn(listed, category)
            if (found.isNotEmpty() || TextureCategories.thingsIn(category).any { it in shapes }) files[category.id] = found
        }
        val name = if (pack.id == VANILLA) "Vanilla" else pack.title.string.removeSuffix(".zip")
        Source(pack.id, name, pack, files, stamp)
    }

    /** The items and blocks this pack gives a model of its own. */
    private fun shapesOf(pack: PackFiles): Set<String> {
        val out = HashSet<String>()
        fun names(dir: String) = pack.list(dir).filter { it.endsWith(".json") }.map { it.removePrefix("$dir/").removeSuffix(".json") }
        names("models/item").mapNotNullTo(out) { TextureCategories.ownerOf("item/$it") }
        (names("blockstates") + names("models/block")).mapNotNullTo(out) { TextureCategories.ownerOf("block/$it") }
        // Many item definitions only add looks for a server's custom items. One counts when it changes the plain item.
        names("items").filterTo(ArrayList()) { "item/$it" !in out }.forEach { name ->
            val model = ModelPreview.plainModel(name, pack::read) ?: return@forEach
            if (pack.read(ModelPreview.modelPath(model)) != null) out += "item/$name"
        }
        return out
    }

    // ------------------------------------------------------------------ card images

    /*
      Cards are drawn on one background thread, only when they come into view: with a few
      thousand textures across many packs, drawing them all up front would take seconds and a
      lot of memory. The newest request goes first, so scrolling far down a list shows what is
      there now and not everything that went past. The packs a card reads from stay open on
      that thread until the picker closes or a pack changes.
    */
    private val previewThread = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        object : LinkedBlockingDeque<Runnable>() { override fun offer(task: Runnable): Boolean = offerFirst(task) }
    ) { Thread(it, "River-Previews").apply { isDaemon = true } }
    private val previewBytes = ConcurrentHashMap<String, ByteArray>()
    private val previewQueued = ConcurrentHashMap.newKeySet<String>()
    private val openPacks = HashMap<String, OpenPack>()

    /** The card for [source]'s version of [category] as PNG bytes, or null until it has been drawn. */
    fun preview(source: Source, category: Category): ByteArray? {
        val key = "$generation:${source.id}:${category.id}"
        previewBytes[key]?.let { return it }
        // Queued once: a card that cannot be drawn stays a plain tile instead of being retried every frame.
        if (previewQueued.add(key)) {
            val look = lookFor(source, category)
            previewThread.execute {
                runCatching { ModelPreview.render(look) { path -> readForPreview(source, path) } }
                    .getOrNull()?.let { previewBytes[key] = it }
            }
        }
        return null
    }

    /**
     * The category's own look, unless this pack lacks the texture it is built around (a pack
     * with only a netherite sword under Sword); then the first texture the pack does have.
     */
    private fun lookFor(source: Source, category: Category): Look {
        val files = source.files[category.id].orEmpty()
        val main = when (val look = category.look) {
            is Look.Flat -> look.texture
            is Look.Cube -> look.side
            is Look.Item -> look.fallback
            Look.Crystal -> "textures/entity/end_crystal/end_crystal.png"
            Look.Shield -> return category.look
        }
        if (main in files) return category.look
        return files.firstOrNull { it.endsWith(".png") }?.let { Look.Flat(it) } ?: category.look
    }

    /** Runs on the preview thread: the file from the card's pack, or vanilla's when the pack does not have it. */
    private fun readForPreview(source: Source, path: String): ByteArray? {
        fun from(pack: Source) = runCatching { openPacks.getOrPut(pack.id) { OpenPack(pack.pack) }.read(path) }.getOrNull()
        return from(source) ?: sources?.firstOrNull { it.id == VANILLA && it !== source }?.let(::from)
    }

    /** Lets go of the packs and of the images on the graphics card. Called when the picker closes. */
    fun closePreviews() {
        previewThread.queue.clear()
        previewQueued.clear()
        RemoteIconCache.release("tex:")
        previewThread.execute {
            openPacks.values.forEach { runCatching { it.close() } }
            openPacks.clear()
        }
    }

    // ------------------------------------------------------------------ applying

    /** The picks are saved but the game is not showing them: the pack is off, gone or from an older River. */
    fun needsApply(): Boolean =
        picks.isNotEmpty() && (build != BUILD || OUTPUT_ID !in Minecraft.getInstance().resourcePackRepository.selectedIds)

    /**
     * Writes [newPicks] into the River Picks pack and puts it on top, or removes it when there
     * are no picks. The copying runs off the render thread; [done] gets how many picks had to be
     * left out because their pack is gone, or what went wrong.
     */
    fun apply(newPicks: Map<String, String>, done: (missing: Int, error: String?) -> Unit) {
        val client = Minecraft.getInstance()
        val byId = sources.orEmpty().associateBy { it.id }
        val vanilla = byId[VANILLA] ?: return done(0, "Still reading your packs")
        val chosen = newPicks.mapNotNull { (categoryId, packId) ->
            val category = TextureCategories.byId(categoryId) ?: return@mapNotNull null
            byId[packId]?.let { category to it }
        }
        val meta = runCatching { packMeta(client.resourcePackRepository) }.getOrElse { return done(0, it.message ?: "Could not read River's pack info") }
        val folder = client.resourcePackDirectory.resolve(OUTPUT_NAME)
        applying = true
        Thread({
            val error = runCatching { writePack(folder, chosen, vanilla, meta) }.exceptionOrNull()
            client.execute {
                applying = false
                if (error != null) {
                    done(0, error.message ?: "Could not write the River Picks pack")
                    return@execute
                }
                picks.clear()
                picks.putAll(newPicks)
                build = BUILD
                save()
                select(client, chosen.isNotEmpty())
                done(newPicks.size - chosen.size, null)
            }
        }, "River-Textures-Apply").apply { isDaemon = true }.start()
    }

    private fun writePack(folder: Path, chosen: List<Pair<Category, Source>>, vanilla: Source, meta: String) {
        folder.toFile().deleteRecursively()
        if (chosen.isEmpty()) return
        Files.createDirectories(folder)
        Files.writeString(folder.resolve("pack.mcmeta"), meta)
        val open = HashMap<String, OpenPack>()
        try {
            fun opened(source: Source) = open.getOrPut(source.id) { OpenPack(source.pack) }
            val picks = chosen.map { (category, source) -> PickWriter.Pick(category, opened(source), source.files[category.id].orEmpty()) }
            PickWriter(opened(vanilla)) { path, bytes ->
                val target = folder.resolve(path).normalize()
                // A pack can name any path it likes; nothing gets written outside this one.
                if (!target.startsWith(folder.normalize())) return@PickWriter
                Files.createDirectories(target.parent)
                Files.write(target, bytes)
            }.run(picks)
        } finally {
            open.values.forEach { runCatching { it.close() } }
        }
    }

    /** River's own pack.mcmeta has the right format numbers for this version; only the description changes. */
    private fun packMeta(repository: PackRepository): String {
        val raw = repository.getPack("river_builtin")?.let { OpenPack(it) }?.use { open ->
            open.resources.getRootResource("pack.mcmeta")?.get()?.use { it.readBytes().toString(Charsets.UTF_8) }
        } ?: error("River's own pack.mcmeta could not be read")
        val root = JsonParser.parseString(raw).asJsonObject
        root.getAsJsonObject("pack").addProperty("description", "Textures picked in River")
        return root.toString()
    }

    /** Puts River Picks on top of the stack (or takes it off) and reloads resources. */
    private fun select(client: Minecraft, on: Boolean) {
        val repository = client.resourcePackRepository
        repository.reload()
        val ids = repository.selectedIds.filter { it != OUTPUT_ID }.toMutableList()
        if (on && repository.isAvailable(OUTPUT_ID)) ids += OUTPUT_ID
        repository.setSelected(ids)
        val before = client.options.resourcePacks.toList()
        // Saves, and reloads by itself when the list changed. Same list, new files: reload here.
        client.options.updateResourcePacks(repository)
        if (client.options.resourcePacks == before) client.reloadResourcePacks()
    }

    // ------------------------------------------------------------------ saved state

    private fun file(): Path = ConfigService.riverDirectory().resolve("texture-picks.json")

    private fun load() {
        if (loaded) return
        loaded = true
        runCatching {
            val root = JsonParser.parseString(Files.readString(file())).asJsonObject
            root.getAsJsonObject("picks")?.entrySet()?.forEach { (key, value) -> picks[key] = value.asString }
            build = root.get("build")?.asInt ?: 1
            root.getAsJsonArray("favorites")?.forEach { favorites += it.asString }
            root.getAsJsonArray("presets")?.forEach { element ->
                val obj = element.asJsonObject
                val presetPicks = obj.getAsJsonObject("picks").entrySet().associate { (key, value) -> key to value.asString }
                presets += Preset(obj.get("name").asString, presetPicks)
            }
        }
    }

    /** False when the file could not be written. */
    fun save(): Boolean = runCatching {
        val root = JsonObject()
        root.add("picks", JsonObject().apply { picks.forEach { (key, value) -> addProperty(key, value) } })
        root.addProperty("build", build)
        root.add("favorites", JsonArray().apply { favorites.forEach { add(it) } })
        root.add("presets", JsonArray().apply {
            presets.forEach { preset ->
                add(JsonObject().apply {
                    addProperty("name", preset.name)
                    add("picks", JsonObject().apply { preset.picks.forEach { (key, value) -> addProperty(key, value) } })
                })
            }
        })
        val path = file()
        Files.createDirectories(path.parent)
        Files.writeString(path, root.toString())
    }.isSuccess

    /** A name not taken yet: "Preset 1", "Preset 2", and so on. */
    fun nextPresetName(): String {
        var n = 1
        while (presets.any { it.name == "Preset $n" }) n++
        return "Preset $n"
    }
}
