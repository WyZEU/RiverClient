package dev.globalphone.client;

//? if <1.21.6 {
/*import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

// Before 1.21.6 the GUI is drawn as it is asked for, so the phone's pictures are made by pointing
// the game at another target and drawing there.
final class OffScreen {
   private OffScreen() {
   }

   static void draw(MultiBufferSource.BufferSource buffers, RenderTarget into, int argb, Consumer<GuiGraphics> what) {
      Minecraft mc = Minecraft.getInstance();
      float scale = (float)mc.getWindow().getGuiScale();
      buffers.endBatch();
      RenderSystem.backupProjectionMatrix();
      Matrix4f ortho = new Matrix4f().setOrtho(0.0F, into.width / scale, into.height / scale, 0.0F, 1000.0F, 21000.0F);
      Matrix4fStack view = RenderSystem.getModelViewStack();
      view.pushMatrix();
      view.identity();
      view.translate(0.0F, 0.0F, -11000.0F);
//? if >=1.21.2 {
      RenderSystem.setProjectionMatrix(ortho, com.mojang.blaze3d.ProjectionType.ORTHOGRAPHIC);
      RenderSystem.setShaderFog(net.minecraft.client.renderer.FogParameters.NO_FOG);
//?} else {
/^      RenderSystem.setProjectionMatrix(ortho, com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
      RenderSystem.applyModelViewMatrix();
      RenderSystem.setShaderFogStart(Float.MAX_VALUE);
^///?}
      Lighting.setupFor3DItems();
      PhoneHand.drawing = into;

      try {
//? if >=1.21.5 {
         RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(into.getColorTexture(), argb, into.getDepthTexture(), 1.0);
//?} else {
/^         into.setClearColor((argb >> 16 & 0xFF) / 255.0F, (argb >> 8 & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F, (argb >>> 24) / 255.0F);
//? if >=1.21.2 {
         into.clear();
//?} else {
         into.clear(false);
//?}
         into.bindWrite(true);
^///?}
         GuiGraphics g = new GuiGraphics(mc, buffers);
         what.accept(g);
         g.flush();
      } finally {
         PhoneHand.drawing = null;
         view.popMatrix();
//? if <1.21.2 {
/^         RenderSystem.applyModelViewMatrix();
^///?}
         RenderSystem.restoreProjectionMatrix();
//? if <1.21.5 {
/^         mc.getMainRenderTarget().bindWrite(true);
^///?}
      }
   }
}
*///?}
