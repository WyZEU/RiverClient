package dev.wyz.clientcore.module

import dev.wyz.clientcore.mixin.OptionInstanceAccessor
import net.minecraft.client.OptionInstance
import net.minecraft.client.Options

/**
 * A vanilla option a module sets for as long as it is on (brightness, damage tilt).
 * options.txt always gets the player's own value (OptionsSaveMixin), so closing the game
 * with the module on does not lose it.
 */
class BorrowedOption(private val option: (Options) -> OptionInstance<Double>) {
    private var original: Double? = null
    private var held = 0.0

    init {
        all.add(this)
    }

    fun set(options: Options, value: Double) {
        if (original == null) original = option(options).get()
        write(options, value)
    }

    fun release(options: Options) {
        write(options, original ?: return)
        original = null
    }

    private fun write(options: Options, value: Double) {
        @Suppress("CAST_NEVER_SUCCEEDS")
        (option(options) as OptionInstanceAccessor).setRawValue(value)
    }

    companion object {
        private val all = ArrayList<BorrowedOption>()

        @JvmStatic
        fun beforeSave(options: Options) = all.forEach { borrowed ->
            val original = borrowed.original ?: return@forEach
            borrowed.held = borrowed.option(options).get()
            borrowed.write(options, original)
        }

        @JvmStatic
        fun afterSave(options: Options) = all.forEach { borrowed ->
            if (borrowed.original != null) borrowed.write(options, borrowed.held)
        }
    }
}
