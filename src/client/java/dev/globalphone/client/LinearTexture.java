package dev.globalphone.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.DynamicTexture;

@Environment(EnvType.CLIENT)
public final class LinearTexture extends DynamicTexture {
   public LinearTexture(String name, NativeImage image) {
      super(() -> name, image);
//? if >=1.21.11 {
      this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
//?} else {
/*      this.setFilter(true, false);
*///?}
   }
}
