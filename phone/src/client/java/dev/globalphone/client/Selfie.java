package dev.globalphone.client;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.globalphone.core.Phone;
import dev.globalphone.core.rtc.RtcSession;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;

/**
 * The flipped view in a video call: your character, facing the camera, over what you see.
 * The character is drawn off screen on a key colour and laid over the frame that is sent.
 */
@Environment(EnvType.CLIENT)
public final class Selfie {
   /* A colour nothing in the picture will be: everything else is character. */
   static final int KEY = 0xFF01FE02;
   private static TextureTarget target;
   private static GuiRenderState state;
   private static GuiRenderer renderer;
   private static NativeImage latest;
   private static boolean reading;
   private static long drawnAt;
   private static String lastError;
   private static boolean drawing;

   private Selfie() {
   }

   /** The character on {@link #KEY}; null until one has been drawn. */
   static NativeImage image() {
      return latest;
   }

   /** Whether the character being drawn right now is the one in the selfie. */
   public static boolean drawing() {
      return drawing;
   }

   private static boolean wanted(Phone phone) {
      if (phone == null || !phone.calls.selfie()) {
         return false;
      }

      RtcSession session = phone.calls.session();
      return session != null && !session.closed() && session.videoMode() == RtcSession.VideoMode.MINECRAFT;
   }

   /** Draws the character, before the frame starts. */
   public static void prepare(GpuBufferSlice fog, MultiBufferSource.BufferSource buffers, SubmitNodeCollector nodes,
      FeatureRenderDispatcher features) {
      Minecraft mc = Minecraft.getInstance();
      Phone phone = GlobalPhoneClient.phone;
      if (!wanted(phone) || mc.player == null || mc.level == null) {
         if (latest != null && !reading) {
            latest.close();
            latest = null;
         }

         return;
      }

      long now = System.currentTimeMillis();
      if (reading || now - drawnAt < 1000L / Math.max(5, phone.config.videoFps)) {
         return;
      }

      drawnAt = now;

      try {
         int width = mc.getWindow().getWidth();
         int height = mc.getWindow().getHeight();
         if (width <= 0 || height <= 0) {
            return;
         }

         if (target == null || target.width != width || target.height != height) {
            if (target != null) {
               target.destroyBuffers();
            }

            target = new TextureTarget("globalphone selfie", width, height, true);
         }

         if (renderer == null) {
            state = new GuiRenderState();
            renderer = new GuiRenderer(state, buffers, nodes, features,
               List.of(new GuiEntityRenderer(buffers, mc.getEntityRenderDispatcher())));
         }

         int gw = mc.getWindow().getGuiScaledWidth();
         int gh = mc.getWindow().getGuiScaledHeight();
         state.reset();
         // Head and shoulders: the box reaches well below the screen, so the legs are out of frame.
         InventoryScreen.renderEntityInInventoryFollowsMouse(new GuiGraphics(mc, state, 0, 0), 0, 0, gw, gh * 2,
            (int)(gh * 0.8F), 0.0F, gw / 2.0F, gh, mc.player);
         RenderSystem.getDevice().createCommandEncoder()
            .clearColorAndDepthTextures(target.getColorTexture(), KEY, target.getDepthTexture(), 1.0);
         drawing = true;
         try {
            PhoneHand.drawInto(target, renderer, fog);
         } finally {
            drawing = false;
         }
         reading = true;
         Screenshot.takeScreenshot(target, 1, image -> {
            if (latest != null) {
               latest.close();
            }

            latest = image;
            reading = false;
         });
      } catch (RuntimeException error) {
         reading = false;
         if (!String.valueOf(error).equals(lastError)) {
            lastError = String.valueOf(error);
            System.err.println("[GlobalPhone] Could not draw the selfie: " + error);
            error.printStackTrace();
         }
      }
   }
}
