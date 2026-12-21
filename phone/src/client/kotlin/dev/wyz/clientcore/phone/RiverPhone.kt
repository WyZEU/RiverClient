package dev.wyz.clientcore.phone

import dev.globalphone.client.GlobalPhoneClient
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.ui.widget.InputNames

/** Looked up by name from River's entry point: only builds with the phone have this class. */
object RiverPhone {
    private val module = PhoneModule()

    @JvmStatic
    fun init() {
        ModuleRegistry.add(module)
        GlobalPhoneClient.init()
    }

    /** Whether the Phone module is on. */
    @JvmStatic
    fun enabled(): Boolean {
        module.defaultKey()
        return module.active
    }

    @JvmStatic
    fun openKey(): Int = module.keybind

    @JvmStatic
    fun openKeyName(): String = if (module.keybind < 0) "your phone key" else InputNames.keyName(module.keybind)
}
