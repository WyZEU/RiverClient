package dev.wyz.clientcore.module

import dev.wyz.clientcore.module.impl.ArmorHudModule
import dev.wyz.clientcore.module.impl.AutoGGModule
import dev.wyz.clientcore.module.impl.AutoReconnectModule
import dev.wyz.clientcore.module.impl.ChatTweaksModule
import dev.wyz.clientcore.module.impl.BlockOutlineModule
import dev.wyz.clientcore.module.impl.CapeModule
import dev.wyz.clientcore.module.impl.CombatVisualsModule
import dev.wyz.clientcore.module.impl.CosmeticsModule
import dev.wyz.clientcore.module.impl.CountersModule
import dev.wyz.clientcore.module.impl.CoordinatesModule
import dev.wyz.clientcore.module.impl.StatsModule
import dev.wyz.clientcore.module.impl.TimeModule
import dev.wyz.clientcore.module.impl.TpsModule
import dev.wyz.clientcore.module.impl.ServerAddressModule
import dev.wyz.clientcore.module.impl.SaturationModule
import dev.wyz.clientcore.module.impl.DayCounterModule
import dev.wyz.clientcore.module.impl.PackDisplayModule
import dev.wyz.clientcore.module.impl.ParticlesModule
import dev.wyz.clientcore.module.impl.StopwatchModule
import dev.wyz.clientcore.module.impl.CrosshairModule
import dev.wyz.clientcore.module.impl.EnabledModulesModule
import dev.wyz.clientcore.module.impl.FreelookModule
import dev.wyz.clientcore.module.impl.LyricsModule
import dev.wyz.clientcore.module.impl.SkyEffectsModule
import dev.wyz.clientcore.module.impl.ContainerPreviewModule
import dev.wyz.clientcore.module.impl.FullbrightModule
import dev.wyz.clientcore.module.impl.HurtCamModule
import dev.wyz.clientcore.module.impl.MacrosModule
import dev.wyz.clientcore.module.impl.InventoryHudModule
import dev.wyz.clientcore.module.impl.KeystrokesModule
import dev.wyz.clientcore.module.impl.NameTagModule
import dev.wyz.clientcore.module.impl.PerformanceModule
import dev.wyz.clientcore.module.impl.PerspectiveModule
import dev.wyz.clientcore.module.impl.NowPlayingModule
import dev.wyz.clientcore.module.impl.PotionHudModule
import dev.wyz.clientcore.module.impl.ReachDisplayModule
import dev.wyz.clientcore.module.impl.ChatWindowModule
import dev.wyz.clientcore.module.impl.InventoryToolsModule
import dev.wyz.clientcore.module.impl.GameHudModule
import dev.wyz.clientcore.module.impl.TodoModule
import dev.wyz.clientcore.module.impl.CustomTextModule
import dev.wyz.clientcore.module.impl.ScoreboardModule
import dev.wyz.clientcore.module.impl.TiersModule
import dev.wyz.clientcore.module.impl.TotemCounterModule
import dev.wyz.clientcore.module.impl.CooldownHudModule
import dev.wyz.clientcore.module.impl.HitColorModule
import dev.wyz.clientcore.module.impl.FlySpeedModule
import dev.wyz.clientcore.module.impl.NickHiderModule
import dev.wyz.clientcore.module.impl.HeightLimitModule
import dev.wyz.clientcore.module.impl.LightOverlayModule
import dev.wyz.clientcore.module.impl.TntCountdownModule
import dev.wyz.clientcore.module.impl.ShortsModule
import dev.wyz.clientcore.module.impl.FogModule
import dev.wyz.clientcore.module.impl.TimeChangerModule
import dev.wyz.clientcore.module.impl.ToggleSprintModule
import dev.wyz.clientcore.module.impl.ViewModelModule
import dev.wyz.clientcore.module.impl.WatermarkModule
import dev.wyz.clientcore.module.impl.WaypointsModule
import dev.wyz.clientcore.module.impl.ZoomModule
import net.minecraft.client.Minecraft
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}

object ModuleRegistry {
    private val modulesById = LinkedHashMap<String, Module>()

    /** Registration only happens in [bootstrap], so the list is built once and reused
     *  (the old getter allocated a fresh copy on every access, every frame). */
    private var cachedAll: List<Module> = emptyList()

    val all: List<Module>
        get() = cachedAll

    fun bootstrap() {
        if (modulesById.isNotEmpty()) return

        // HUD
        register(NowPlayingModule())
        register(ShortsModule())
        register(StatsModule())
        register(TimeModule())
        register(TpsModule())
        register(ServerAddressModule())
        register(SaturationModule())
        register(DayCounterModule())
        register(PackDisplayModule())
        register(StopwatchModule())
        register(CoordinatesModule())
        register(KeystrokesModule())
        register(ArmorHudModule())
        register(PotionHudModule())
        register(InventoryHudModule())
        register(EnabledModulesModule())
        // Performance + Perf Stats removed: the default-on entity occlusion culling ran a
        // per-tick raycast over every entity on the render thread, which tanked FPS and
        // added input lag on weaker CPUs. Unregistering (rather than deleting the classes)
        // makes every perf mixin's ModuleRegistry.get("performance") null-check revert to
        // vanilla, with no risk of a mixin/startup break.
        register(CountersModule())
        register(TotemCounterModule())
        register(CooldownHudModule())
        register(ReachDisplayModule())

        // Visual
        register(CrosshairModule())
        register(ZoomModule())
        register(FullbrightModule())
        register(HurtCamModule())
        register(ContainerPreviewModule())
        register(BlockOutlineModule())
        register(HitColorModule())
        register(FogModule())
//? if >=1.21.6 {
        register(dev.wyz.clientcore.module.impl.MotionBlurModule())
//?}
        register(CombatVisualsModule())
        register(ParticlesModule())
        register(ScoreboardModule())
        register(GameHudModule())
        register(TodoModule())
        register(CustomTextModule())
        register(ChatWindowModule())
        register(InventoryToolsModule())

        // Gameplay
        register(ToggleSprintModule())
        register(FreelookModule())
        register(FlySpeedModule())
        register(PerspectiveModule())
        register(ViewModelModule())

        // Utility
        register(WaypointsModule())
        register(ChatTweaksModule())
        register(MacrosModule())
        register(NickHiderModule())
        register(HeightLimitModule())
        register(LightOverlayModule())
        register(TntCountdownModule())
        register(TiersModule())
        register(TimeChangerModule())
        register(AutoReconnectModule())
        register(AutoGGModule())

        // Cosmetics
        register(NameTagModule())
        register(WatermarkModule())
        register(CapeModule())
        register(CosmeticsModule())
        register(LyricsModule())
        register(SkyEffectsModule())

        cachedAll = modulesById.values.toList()
    }

    /** For parts compiled into only some builds (the phone), added after [bootstrap]. */
    fun add(module: Module) {
        register(module)
        cachedAll = modulesById.values.toList()
    }

    fun byCategory(category: ModuleCategory): List<Module> = all.filter { it.category == category && it.showInMenu }

    // The menu caches results per query. Re-read setting labels on a new search
    // because toggles and profiles change which controls are available.
    fun search(query: String): List<Module> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all.filter { it.showInMenu }
        return all.filter {
            it.showInMenu && (
                it.displayName.lowercase().contains(q) ||
                    it.description.lowercase().contains(q) ||
                    it.id.replace('_', ' ').contains(q) ||
                    // A setting's name finds the module it belongs to ("opacity", "font").
                    (q.length >= 3 && it.settings().any { row -> row.label.contains(q, ignoreCase = true) })
                )
        }
    }

    /**
     * Whether the Performance module's entity and block-entity culling is on, worked out once a
     * tick. The render hooks ask for every entity and block entity on every frame, so they read
     * this instead of looking the module up each time.
     */
    @JvmField
    var performanceCulling = false

    fun tick(client: Minecraft) {
        performanceCulling = get<dev.wyz.clientcore.module.impl.PerformanceModule>("performance")?.active == true
        val modules = cachedAll
        for (i in modules.indices) {
            val module = modules[i]
            if (module.active) {
                try {
                    module.tick(client)
                } catch (e: Throwable) {
                    module.stopAfter(e)
                }
            }
        }
        // These keep vanilla state consistent, so they run even while inactive.
        get<FullbrightModule>("fullbright")?.sync(client)
        get<HurtCamModule>("hurt_cam")?.sync(client)
        get<ToggleSprintModule>("toggle_sprint")?.sync(client)
        get<FreelookModule>("freelook")?.sync(client)
        get<FlySpeedModule>("fly_speed")?.sync(client)
        get<NickHiderModule>("nick_hider")?.sync(client)
    }

    fun render(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        // Indexed loop with the scale transform inlined: no iterator or closure
        // allocations in the per-frame HUD path.
        val modules = cachedAll
        val only = dev.wyz.clientcore.dev.DevShot.hudOnly
        for (i in modules.indices) {
            val module = modules[i]
            if (!module.active) continue
            if (only != null && module.id != only) continue
            val scale = module.scaleFactor()
            if (scale == 1f) {
                draw(module, client, graphics, tickDelta)
            } else {
                val pose = graphics.pose()
//? if >=1.21.6 {
                pose.pushMatrix()
                pose.translate(module.x.toFloat(), module.y.toFloat())
                pose.scale(scale, scale)
                pose.translate(-module.x.toFloat(), -module.y.toFloat())
//?} else {
/*                pose.pushPose()
                pose.translate(module.x.toFloat(), module.y.toFloat(), 0f)
                pose.scale(scale, scale, 1f)
                pose.translate(-module.x.toFloat(), -module.y.toFloat(), 0f)
*///?}
                draw(module, client, graphics, tickDelta)
//? if >=1.21.6 {
                pose.popMatrix()
//?} else {
/*                pose.popPose()
*///?}
            }
        }
    }

    private fun draw(module: Module, client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        try {
            module.withTextStyle { module.render(client, graphics, tickDelta) }
        } catch (e: Throwable) {
            module.stopAfter(e)
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Module> get(id: String): T? = modulesById[id] as? T

    private fun register(module: Module) {
        modulesById[module.id] = module
    }
}
