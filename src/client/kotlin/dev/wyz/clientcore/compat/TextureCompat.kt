package dev.wyz.clientcore.compat

//? if >=26.4 {
/*import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import net.minecraft.client.renderer.texture.ExternalTextureProvider
import net.minecraft.client.renderer.texture.TextureManager
import net.minecraft.client.renderer.texture.TextureResources
import net.minecraft.resources.Identifier
import java.util.function.Supplier

/**
 * 26.4 removed DynamicTexture. This is the part of it River used: a texture made from an image
 * it keeps, which can be edited and uploaded again.
 */
open class DynamicTexture @JvmOverloads constructor(
    private val label: Supplier<String>,
    val pixels: NativeImage,
    private val linear: Boolean = false
) {
    fun resources(): TextureResources = if (linear) {
        TextureResources.from2dImage(label, pixels, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
    } else {
        TextureResources.from2dImage(label, pixels)
    }.also { uploaded = it }

    private var uploaded: TextureResources? = null

    fun upload() {
        val texture = uploaded?.texture() ?: return
        pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture)
    }
}

fun TextureManager.register(id: Identifier, texture: DynamicTexture) {
    registerProvider(id, ExternalTextureProvider(texture.resources()))
}
*///?}
