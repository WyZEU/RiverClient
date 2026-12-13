package dev.globalphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import dev.globalphone.client.ui.PhoneScreen;
import dev.globalphone.core.Phone;
import dev.globalphone.core.call.CallManager;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/**
 * The phone held in the player's hand in first person. The ordinary phone screen is drawn
 * into an off-screen picture each frame, and that picture is put on a slab in the hand.
 */
@Environment(EnvType.CLIENT)
public final class PhoneHand {
   /* The picture's size in phone units: the body and its side buttons. */
   private static final float W = 208.0F;
   private static final float H = 426.0F;
   private static final float HEIGHT = 0.62F;
   private static final int FULL_BRIGHT = 15728880;
   private static final Identifier ID = Identifier.fromNamespaceAndPath("globalphone", "hand");
   private static final Gfx GFX = new Gfx();
   private static final Canvas CANVAS = new Canvas();

   /** Set by the key that takes the phone out between calls. */
   private static boolean out;
   private static boolean showing;
   private static RenderTarget target;
   private static RenderTarget drawing;
   private static GuiRenderState state;
   private static GuiRenderer renderer;
   private static float usedU;
   private static String lastError;

   private PhoneHand() {
   }

   public static void toggle() {
      out = !out;
   }

   /** Whether this frame's hand holds the phone. */
   public static boolean showing() {
      return showing;
   }

   /** Where the game's GUI renderer should draw: the phone's picture while it is being made. */
   public static RenderTarget target(RenderTarget usual) {
      return drawing != null ? drawing : usual;
   }

   private static boolean wanted(Minecraft mc, Phone phone) {
      if (phone == null || !phone.config.phoneInHand || mc.player == null || mc.level == null || mc.options.hideGui
         || !mc.options.getCameraType().isFirstPerson() || mc.player.isSpectator() || PhoneScreen.isOpen()) {
         return false;
      }

      CallManager.Phase call = phone.calls.phase();
      boolean onCall = phone.config.showCallPip && call != CallManager.Phase.IDLE && call != CallManager.Phase.INCOMING;
      return onCall || out && phone.config.betaNoticeAccepted;
   }

   /** Draws the picture, before the frame starts. */
   public static void prepare(GpuBufferSlice fog, MultiBufferSource.BufferSource buffers, SubmitNodeCollector nodes,
      FeatureRenderDispatcher features) {
      Minecraft mc = Minecraft.getInstance();
      Phone phone = GlobalPhoneClient.phone;
      showing = false;
      if (!wanted(mc, phone)) {
         return;
      }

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

            target = new TextureTarget("globalphone hand", width, height, true);
            CANVAS.use(target);
            mc.getTextureManager().register(ID, CANVAS);
         }

         if (renderer == null) {
            state = new GuiRenderState();
            renderer = new GuiRenderer(state, buffers, nodes, features, List.of());
         }

         float guiScale = mc.getWindow().getGuiScale();
         float scale = height / guiScale / H;
         usedU = W * scale * guiScale / width;
         state.reset();
         PhoneScreen.renderHeld(new GuiGraphics(mc, state, 0, 0), phone, GFX, 9.0F * scale, 8.0F * scale, scale);
         RenderSystem.getDevice().createCommandEncoder()
            .clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
         drawInto(target, renderer, fog);
         showing = true;
      } catch (RuntimeException error) {
         if (!String.valueOf(error).equals(lastError)) {
            lastError = String.valueOf(error);
            System.err.println("[GlobalPhone] Could not draw the phone in hand: " + error);
            error.printStackTrace();
         }
      }
   }

   /** Runs a GUI renderer of our own with its picture going into {@code into}. */
   static void drawInto(RenderTarget into, GuiRenderer with, GpuBufferSlice fog) {
      drawing = into;

      try {
         with.render(fog);
      } finally {
         drawing = null;
      }
   }

   /** Puts the phone in the hand; {@code side} is 1 for the right hand and -1 for the left. */
   public static void draw(PoseStack pose, SubmitNodeCollector nodes, int light, int side, float equip, float swing) {
      float swung = (float)Math.sin(Math.sqrt(swing) * Math.PI);
      pose.pushPose();
      pose.translate(side * (0.50F - 0.12F * swung), -0.20F - 0.6F * equip, -0.80F - 0.08F * swung);
      pose.mulPose(Axis.YP.rotationDegrees(side * -19.0F));
      pose.mulPose(Axis.XP.rotationDegrees(-5.0F - 18.0F * swung));
      pose.mulPose(Axis.ZP.rotationDegrees(side * 4.0F));
      float halfH = HEIGHT / 2.0F;
      float halfW = halfH * W / H;
      float u = usedU;
      // Layers behind the screen give the phone its edge; the rounded outline comes with the picture.
      for (int layer = 5; layer >= 0; layer--) {
         float z = -layer * 0.0036F;
         int color = layer == 0 ? -1 : (layer == 5 ? 0xFF26262A : 0xFF55555C);
         int lit = layer == 0 ? FULL_BRIGHT : light;
         nodes.submitCustomGeometry(pose, RenderTypes.text(ID), (matrix, buffer) -> {
            buffer.addVertex(matrix, -halfW, halfH, z).setColor(color).setUv(0.0F, 1.0F).setLight(lit);
            buffer.addVertex(matrix, -halfW, -halfH, z).setColor(color).setUv(0.0F, 0.0F).setLight(lit);
            buffer.addVertex(matrix, halfW, -halfH, z).setColor(color).setUv(u, 0.0F).setLight(lit);
            buffer.addVertex(matrix, halfW, halfH, z).setColor(color).setUv(u, 1.0F).setLight(lit);
         });
      }

      pose.popPose();
   }

   /** The off-screen picture, as a texture the hand can use. */
   private static final class Canvas extends AbstractTexture {
      void use(RenderTarget from) {
         this.texture = from.getColorTexture();
         this.textureView = from.getColorTextureView();
         this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
      }

      @Override
      public void close() {
         // The render target owns the texture.
      }
   }
}
