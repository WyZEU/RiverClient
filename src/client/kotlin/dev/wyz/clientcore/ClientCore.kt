package dev.wyz.clientcore

import net.fabricmc.api.ClientModInitializer

object ClientCore : ClientModInitializer {
    const val MOD_ID = "clientcore"
    const val DISPLAY_NAME = "River Client"

    val config
        get() = RiverRuntime.config

    override fun onInitializeClient() {
        // Network channels belong to mod startup, before any connection.
        dev.wyz.clientcore.safety.FreelookOptOut.register()
        dev.wyz.clientcore.cosmetic.WingRenderLayer.register()
        dev.wyz.clientcore.cosmetic.WingGuiRenderer.register()
        dev.wyz.clientcore.cosmetic.PetGuiRenderer.register()
        RiverRuntime.initialize()
        // Global Phone is compiled into beta builds only (river.phone in gradle.properties).
        runCatching { Class.forName("dev.wyz.clientcore.phone.RiverPhone") }.getOrNull()?.getMethod("init")?.invoke(null)
    }
}
