package dev.globalphone.client;

import com.mojang.blaze3d.platform.NativeImage;
//? if <26.4 {
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
//?}
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
//? if >=26.4 {
/*import dev.wyz.clientcore.compat.DynamicTexture;
*///?} else {
import net.minecraft.client.renderer.texture.DynamicTexture;
//?}

@Environment(EnvType.CLIENT)
public final class LinearTexture extends DynamicTexture {
   public LinearTexture(String name, NativeImage image) {
//? if >=26.4 {
/*      super(() -> name, image, true);
*///?} elif >=1.21.5 {
      super(() -> name, image);
//?} else {
/*      super(image);
*///?}
//? if >=26.4 {
/*      // the filter is set through the constructor
*///?} elif >=1.21.11 {
      this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
//?} else {
/*      this.setFilter(true, false);
*///?}
   }
}
