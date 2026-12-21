package dev.globalphone.client;

//? if >=1.21.6 {
import com.mojang.blaze3d.buffers.GpuBufferSlice;
//?}
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import dev.globalphone.core.Phone;
import dev.globalphone.core.rtc.RtcSession;
import java.nio.ByteBuffer;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
//? if >=1.21.6 {
import net.minecraft.client.gui.render.GuiRenderer;
//?}
//? if >=1.21.6 {
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
//?}
//? if >=1.21.6 {
import net.minecraft.client.gui.render.state.GuiRenderState;
//?}
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
//? if >=26.2 {
/*import com.mojang.blaze3d.GpuFormat;
import org.joml.Vector4f;
*///?} else {
import net.minecraft.client.renderer.MultiBufferSource;
//?}
import net.minecraft.client.renderer.SubmitNodeCollector;
//? if >=1.21.9 {
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
//?}
import org.lwjgl.system.MemoryUtil;

/**
 * The flipped view in a video call: your character, facing the camera, over what you see.
 * The character is drawn off screen on a key colour and laid over the frame that is sent.
 */
@Environment(EnvType.CLIENT)
public final class Selfie {
   /* A colour nothing in the picture will be: everything else is character. */
   private static final int KEY = 0xFF01FE02;
   /* The same colour as it reads back: red in the lowest byte. */
   private static final int KEY_PIXEL = 0x02FE01;
   private static TextureTarget target;
//? if >=1.21.6 {
   private static GuiRenderState state;
   private static GuiRenderer renderer;
//?}
   private static final FrameGrab grab = new FrameGrab("globalphone selfie picture");
   private static ByteBuffer latest;
   private static long drawnAt;
   private static String lastError;
   private static boolean drawing;

   private Selfie() {
   }

   /** Lays the last drawn character over a frame of the same size. */
   static void over(ByteBuffer frame, int w, int h) {
      if (latest == null || latest.capacity() != frame.capacity()) {
         return;
      }

      long to = MemoryUtil.memAddress(frame);
      long from = MemoryUtil.memAddress(latest);

      for (long p = 0, end = w * h * 4L; p < end; p += 4) {
         int own = MemoryUtil.memGetInt(from + p);
         int behind = MemoryUtil.memGetInt(to + p);
         // The view behind is dimmed a little, so the character stands out from it.
         int dimmed = (behind >>> 1 & 0x7F7F7F) + (behind >>> 2 & 0x3F3F3F) | 0xFF000000;
         MemoryUtil.memPutInt(to + p, (own & 0xFFFFFF) == KEY_PIXEL ? dimmed : own | 0xFF000000);
      }
   }

   /** Whether the character being drawn right now is the one in the selfie. */
   public static boolean drawing() {
      return drawing;
   }

   private static boolean wanted(Phone phone) {
      // The camera app turned towards you needs the same picture as a flipped call.
      if (phone != null && Camera.selfieWanted()) {
         return true;
      }

      if (phone == null || !phone.calls.selfie()) {
         return false;
      }

      RtcSession session = phone.calls.session();
      return session != null && !session.closed() && session.videoMode() == RtcSession.VideoMode.MINECRAFT;
   }

   private static void keep(ByteBuffer picture) {
      if (latest == null || latest.capacity() != picture.capacity()) {
         if (latest != null) {
            MemoryUtil.memFree(latest);
         }

         latest = MemoryUtil.memAlloc(picture.capacity());
      }

      MemoryUtil.memCopy(MemoryUtil.memAddress(picture), MemoryUtil.memAddress(latest), picture.capacity());
   }

   /** Draws the character, before the frame starts. */
//? if >=26.2 {
/*   public static void prepare(GpuBufferSlice fog, FeatureRenderDispatcher features) {
*///?} elif >=1.21.9 {
   public static void prepare(GpuBufferSlice fog, MultiBufferSource.BufferSource buffers, SubmitNodeCollector nodes,
      FeatureRenderDispatcher features) {
//?} elif >=1.21.6 {
/*   public static void prepare(GpuBufferSlice fog, MultiBufferSource.BufferSource buffers) {
*///?} else {
/*   public static void prepare(MultiBufferSource.BufferSource buffers) {
*///?}
      Minecraft mc = Minecraft.getInstance();
      Phone phone = GlobalPhoneClient.phone;
      if (!wanted(phone) || mc.player == null || mc.level == null) {
         if (latest != null && !grab.pending()) {
            MemoryUtil.memFree(latest);
            latest = null;
            grab.close();
         }

         return;
      }

      long now = System.currentTimeMillis();
      if (grab.pending() || now - drawnAt < 1000L / Math.max(5, phone.config.videoFps)) {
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

//? if >=26.3 {
/*            target = new TextureTarget("globalphone selfie", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
*///?} elif >=26.2 {
/*            target = new TextureTarget("globalphone selfie", width, height, true, GpuFormat.RGBA8_UNORM);
*///?} else {
            target = new TextureTarget("globalphone selfie", width, height, true);
//?}
         }

//? if >=1.21.6 {
         if (renderer == null) {
            state = new GuiRenderState();
//? if >=26.2 {
/*            renderer = new GuiRenderer(state, features,
               List.of(new GuiEntityRenderer(mc.getEntityRenderDispatcher())));
*///?} elif >=1.21.9 {
/*            renderer = new GuiRenderer(state, buffers, nodes, features,
               List.of(new GuiEntityRenderer(buffers, mc.getEntityRenderDispatcher())));
*///?} elif >=1.21.8 {
/*            renderer = new GuiRenderer(state, buffers,
               List.of(new GuiEntityRenderer(buffers, mc.getEntityRenderDispatcher())));
*///?} else {
/*            renderer = PhoneHand.borrowed();
*///?}
         }

         int gw = mc.getWindow().getGuiScaledWidth();
         int gh = mc.getWindow().getGuiScaledHeight();
         state.reset();
         // Head and shoulders: the box reaches well below the screen, so the legs are out of frame.
//? if >=26.4 {
/*         var selfState = mc.getEntityRenderDispatcher().getRenderer(mc.player).createRenderState(mc.player, 1.0F);
         if (selfState instanceof net.minecraft.client.renderer.entity.state.LivingEntityRenderState living) {
            living.bodyRot = 180.0F;
            living.yRot = 0.0F;
            living.xRot = 0.0F;
            living.nameTag = null;
            living.lightCoords = 0xF000F0;
         }
         new GuiGraphicsExtractor(mc, state, 0, 0).entity(selfState, gh * 0.8F,
            new org.joml.Vector3f(0.0F, mc.player.getBbHeight() / 2.0F, 0.0F),
            new org.joml.Quaternionf().rotateZ((float)Math.PI), new org.joml.Quaternionf(), 0, 0, gw, gh * 2);
*///?} else {
//? if >=1.21.11 {
         InventoryScreen.renderEntityInInventoryFollowsMouse(new GuiGraphics(mc, state, 0, 0), 0, 0, gw, gh * 2,
//?} else {
/*         InventoryScreen.renderEntityInInventoryFollowsMouse(new GuiGraphics(mc, state), 0, 0, gw, gh * 2,
*///?}
            (int)(gh * 0.8F), 0.0F, gw / 2.0F, gh, mc.player);
//?}
         RenderSystem.getDevice().createCommandEncoder()
//? if >=26.2 {
/*            .clearColorAndDepthTextures(target.getColorTexture(),
               new Vector4f((KEY >> 16 & 0xFF) / 255.0F, (KEY >> 8 & 0xFF) / 255.0F, (KEY & 0xFF) / 255.0F, 1.0F),
               target.getDepthTexture(), 0.0);
*///?} else {
            .clearColorAndDepthTextures(target.getColorTexture(), KEY, target.getDepthTexture(), 1.0);
//?}
         drawing = true;
         try {
            PhoneHand.drawInto(target, renderer, state, fog);
         } finally {
            drawing = false;
         }
         int[] size = Camera.selfieWanted() ? Camera.size(phone) : GameCapture.size(phone);
         if (size != null) {
            // Nearest, so the key colour is not blended into the edges of the character.
            grab.grab(target.getColorTextureView(), size[0], size[1], FilterMode.NEAREST, Selfie::keep);
         }
//?} else {
/*         int gw = mc.getWindow().getGuiScaledWidth();
         int gh = mc.getWindow().getGuiScaledHeight();
         drawing = true;
         try {
            // Head and shoulders: the box reaches well below the screen, so the legs are out of frame.
            OffScreen.draw(buffers, target, KEY, g -> InventoryScreen.renderEntityInInventoryFollowsMouse(g, 0, 0, gw, gh * 2,
               (int)(gh * 0.8F), 0.0F, gw / 2.0F, gh, mc.player));
         } finally {
            drawing = false;
         }
         int[] size = Camera.selfieWanted() ? Camera.size(phone) : GameCapture.size(phone);
         if (size != null) {
            grab.grab(target, size[0], size[1], Selfie::keep);
         }
*///?}
      } catch (RuntimeException error) {
         if (!String.valueOf(error).equals(lastError)) {
            lastError = String.valueOf(error);
            System.err.println("[GlobalPhone] Could not draw the selfie: " + error);
            error.printStackTrace();
         }
      }
   }
}
