package dev.wyz.clientcore.phone

import dev.globalphone.client.GlobalPhoneClient

/** Looked up by name from River's entry point: only builds with the phone have this class. */
object RiverPhone {
    @JvmStatic
    fun init() = GlobalPhoneClient.init()
}
