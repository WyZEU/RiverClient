package dev.globalphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
//? if >=1.21.6 {
import com.mojang.blaze3d.buffers.GpuBufferSlice;
//?}
import dev.globalphone.client.ui.PhoneScreen;
import dev.globalphone.core.Phone;
import dev.globalphone.core.call.CallManager;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
//? if >=1.21.6 {
import net.minecraft.client.gui.render.GuiRenderer;
//?}
//? if >=1.21.6 {
import net.minecraft.client.gui.render.state.GuiRenderState;
//?}
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//?}
//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
//?}
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Quaternionf;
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
import net.minecraft.client.renderer.rendertype.RenderTypes;
//? if >=26.4 {
/*import net.minecraft.client.renderer.texture.TextureHandle;
*///?} else {
import net.minecraft.client.renderer.texture.AbstractTexture;
//?}
import net.minecraft.resources.Identifier;

/**
 * The phone held in the player's hand. The ordinary phone screen is drawn into an off-screen
 * picture each frame, and that picture is put on a slab held by the player's own hand.
 */
@Environment(EnvType.CLIENT)
public final class PhoneHand {
   /* The picture's size in phone units: the body and its side buttons. */
   private static final float W = 208.0F;
   private static final float H = 426.0F;
   private static final float HEIGHT = 0.56F;
   /** How far the arm is raised to hold the phone, seen from outside. */
   public static final float HOLD_PITCH = -0.95F;
   private static final int FULL_BRIGHT = 15728880;
   /** How often the picture is redrawn. Every frame cost more than the whole open phone. */
   private static final long REDRAW_MS = 30L;
   private static final Identifier ID = Identifier.fromNamespaceAndPath("globalphone", "hand");
   private static final Gfx GFX = new Gfx();
   private static final Canvas CANVAS = new Canvas();

   /** Set by the key that takes the phone out between calls. */
   private static boolean out;
   private static boolean showing;
   private static RenderTarget target;
   static RenderTarget drawing;
//? if >=1.21.6 {
   private static GuiRenderState state;
   private static GuiRenderer renderer;
//?}
   private static float usedU;
   private static long drawnAt;
   private static String lastError;

   private PhoneHand() {
   }

   public static void toggle() {
      out = !out;
   }

   /** The arm of your own character that holds the phone: the chosen one, else the game's main arm. */
   public static HumanoidArm arm(HumanoidArm main) {
      Phone phone = GlobalPhoneClient.phone;
      int hand = phone == null ? 0 : phone.config.phoneHand;
      return hand == 1 ? HumanoidArm.RIGHT : (hand == 2 ? HumanoidArm.LEFT : main);
   }

   /** The hand setting as the menus show it: 0 right, 1 left. */
   public static int shownHand() {
      Minecraft mc = Minecraft.getInstance();
      HumanoidArm main = mc.player != null ? mc.player.getMainArm() : mc.options.mainHand().get();
      return arm(main) == HumanoidArm.LEFT ? 1 : 0;
   }

   // A friend's choice, if their game said one.
   private static HumanoidArm friendArm(Entity friend, HumanoidArm main) {
      Phone phone = GlobalPhoneClient.phone;
      String hand = phone == null || friend == null ? "" : phone.friendHand(friend.getUUID().toString());
      return hand.equals("right") ? HumanoidArm.RIGHT : (hand.equals("left") ? HumanoidArm.LEFT : main);
   }

   /** Whether this frame's hand holds the phone. */
   public static boolean showing() {
      return showing;
   }

//? if <1.21.8 && >=1.21.6 {
/*   private static GuiRenderer game;

   public static void borrow(GuiRenderer renderer) {
      game = renderer;
   }

   static GuiRenderer borrowed() {
      return game;
   }
*///?}

   /** Where the game's GUI renderer should draw: the phone's picture while it is being made. */
   public static RenderTarget target(RenderTarget usual) {
      return drawing != null ? drawing : usual;
   }

   /** Whether the player has the phone in their hand, however they are looked at. */
   static boolean holding(Minecraft mc, Phone phone) {
      if (phone == null || !phone.config.phoneInHand || mc.player == null || mc.level == null || mc.player.isSpectator()) {
         return false;
      }

      CallManager.Phase call = phone.calls.phase();
      boolean onCall = phone.config.showCallPip && call != CallManager.Phase.IDLE && call != CallManager.Phase.INCOMING;
      return onCall || out && phone.config.betaNoticeAccepted;
   }

//? if >=1.21.2 {
   // Whether this character has a phone out: your own, or a friend's who says so.
   public static boolean heldBy(HumanoidRenderState drawn) {
      Minecraft mc = Minecraft.getInstance();
      Phone phone = GlobalPhoneClient.phone;
      if (!(drawn instanceof AvatarRenderState avatar) || phone == null || mc.player == null || mc.level == null) {
         return false;
      }

      if (avatar.id == mc.player.getId()) {
         return holding(mc, phone);
      }

      Entity other = mc.level.getEntity(avatar.id);
      return other != null && !phone.friendPhone(other.getUUID().toString()).isEmpty();
   }

   public static HumanoidArm armOf(AvatarRenderState drawn) {
      Minecraft mc = Minecraft.getInstance();
      if (own(drawn)) {
         return arm(drawn.mainArm);
      }

      return friendArm(mc.level == null ? null : mc.level.getEntity(drawn.id), drawn.mainArm);
   }

   // Whether this is the player's own character.
   public static boolean own(AvatarRenderState drawn) {
      Minecraft mc = Minecraft.getInstance();
      return mc.player != null && drawn.id == mc.player.getId();
   }
//?} else {
/*   public static boolean heldBy(net.minecraft.world.entity.LivingEntity drawn) {
      Minecraft mc = Minecraft.getInstance();
      Phone phone = GlobalPhoneClient.phone;
      if (!(drawn instanceof AbstractClientPlayer player) || phone == null || mc.player == null || mc.level == null) {
         return false;
      }

      if (player == mc.player) {
         return holding(mc, phone);
      }

      return !phone.friendPhone(player.getUUID().toString()).isEmpty();
   }

   public static boolean own(AbstractClientPlayer drawn) {
      return drawn == Minecraft.getInstance().player;
   }

   public static HumanoidArm armOf(AbstractClientPlayer drawn) {
      return own(drawn) ? arm(drawn.getMainArm()) : friendArm(drawn, drawn.getMainArm());
   }
*///?}

   /** Draws the picture, before the frame starts. */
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
      showing = false;
      if (!holding(mc, phone) || PhoneScreen.isOpen()) {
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

//? if >=26.3 {
/*            target = new TextureTarget("globalphone hand", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
*///?} elif >=26.2 {
/*            target = new TextureTarget("globalphone hand", width, height, true, GpuFormat.RGBA8_UNORM);
*///?} else {
            target = new TextureTarget("globalphone hand", width, height, true);
//?}
            CANVAS.use(target);
//? if >=26.4 {
/*            mc.getTextureManager().registerProvider(ID,
               new net.minecraft.client.renderer.texture.ExternalTextureProvider(CANVAS, (id, folder) -> {}));
*///?} else {
            mc.getTextureManager().register(ID, CANVAS);
//?}
            drawnAt = 0L;
         }

//? if >=1.21.6 {
         if (renderer == null) {
            state = new GuiRenderState();
//? if >=26.2 {
/*            renderer = new GuiRenderer(state, features, List.of());
*///?} elif >=1.21.9 {
            renderer = new GuiRenderer(state, buffers, nodes, features, List.of());
//?} elif >=1.21.8 {
/*            renderer = new GuiRenderer(state, buffers, List.of());
*///?} else {
/*            renderer = game;
*///?}
         }
//?}

         long now = System.currentTimeMillis();
         if (now - drawnAt >= REDRAW_MS) {
            float guiScale = mc.getWindow().getGuiScale();
            float scale = height / guiScale / H;
            usedU = W * scale * guiScale / width;
//? if >=1.21.6 {
            state.reset();
//? if >=1.21.11 {
            PhoneScreen.renderHeld(new GuiGraphics(mc, state, 0, 0), phone, GFX, 9.0F * scale, 8.0F * scale, scale);
//?} else {
/*            PhoneScreen.renderHeld(new GuiGraphics(mc, state), phone, GFX, 9.0F * scale, 8.0F * scale, scale);
*///?}
            RenderSystem.getDevice().createCommandEncoder()
//? if >=26.2 {
/*               .clearColorAndDepthTextures(target.getColorTexture(), new Vector4f(), target.getDepthTexture(), 0.0);
*///?} else {
               .clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
//?}
            drawInto(target, renderer, state, fog);
//?} else {
/*            OffScreen.draw(buffers, target, 0, g -> PhoneScreen.renderHeld(g, phone, GFX, 9.0F * scale, 8.0F * scale, scale));
*///?}
            drawnAt = now;
         }

         showing = !mc.options.hideGui && mc.options.getCameraType().isFirstPerson();
      } catch (RuntimeException error) {
         if (!String.valueOf(error).equals(lastError)) {
            lastError = String.valueOf(error);
            System.err.println("[GlobalPhone] Could not draw the phone in hand: " + error);
            error.printStackTrace();
         }
      }
   }

//? if >=1.21.6 {
   /** Runs a GUI renderer with {@code what} to draw and its picture going into {@code into}. */
   static void drawInto(RenderTarget into, GuiRenderer with, GuiRenderState what, GpuBufferSlice fog) {
      drawing = into;
//? if <1.21.8 {
/*      GuiRenderState usual = ((BorrowedGui)with).globalphone$swapState(what);
*///?}

      try {
//? if >=26.2 {
/*         RenderSystem.setShaderFog(fog);
         with.render();
         with.endFrame();
*///?} else {
         with.render(fog);
//?}
//? if <1.21.9 && >=1.21.8 {
/*         with.incrementFrameNumber();
*///?}
      } finally {
         drawing = null;
//? if <1.21.8 {
/*         ((BorrowedGui)with).globalphone$swapState(usual);
*///?}
      }
   }
//?}

   /** Puts the phone in the hand; {@code side} is 1 for the right hand and -1 for the left. */
   public static void draw(PoseStack pose, SubmitNodeCollector nodes, int light, int side, float equip, float swing) {
      float swung = (float)Math.sin(Math.sqrt(swing) * Math.PI);
      pose.pushPose();
      pose.translate(side * (0.45F - 0.12F * swung), -0.12F - 0.6F * equip, -0.80F - 0.08F * swung);
      pose.mulPose(Axis.YP.rotationDegrees(side * -19.0F));
      pose.mulPose(Axis.XP.rotationDegrees(-5.0F - 18.0F * swung));
      pose.mulPose(Axis.ZP.rotationDegrees(side * 4.0F));
      float halfH = HEIGHT / 2.0F;
      float halfW = halfH * W / H;
      slab(pose, nodes, light, halfW, halfH, FULL_BRIGHT);
      arm(pose, nodes, light, side, halfH);
      pose.popPose();
   }

//? if <1.21.9 {
/*   static void quad(MultiBufferSource buffers, PoseStack pose, net.minecraft.client.renderer.RenderType type,
      java.util.function.BiConsumer<PoseStack.Pose, com.mojang.blaze3d.vertex.VertexConsumer> draw) {
      draw.accept(pose.last(), buffers.getBuffer(type));
   }
*///?}

   /** A friend's phone, as seen in their hand. */
   static void drawOther(PoseStack pose, SubmitNodeCollector nodes, int light) {
      float halfH = 0.2F;
      float halfW = halfH * W / H;
      Identifier picture = Textures.prop();
      for (int face = 0; face < 2; face++) {
         // The lit screen towards them, the dark back towards everyone else.
         float z = face == 0 ? 0.0F : -0.02F;
         float x = face == 0 ? halfW : -halfW;
         int color = face == 0 ? -1 : 0xFF202024;
         int lit = face == 0 ? FULL_BRIGHT : light;
         nodes.submitCustomGeometry(pose, RenderTypes.text(picture), (matrix, buffer) -> {
            buffer.addVertex(matrix, -x, halfH, z).setColor(color).setUv(0.0F, 0.0F).setLight(lit);
            buffer.addVertex(matrix, -x, -halfH, z).setColor(color).setUv(0.0F, 1.0F).setLight(lit);
            buffer.addVertex(matrix, x, -halfH, z).setColor(color).setUv(1.0F, 1.0F).setLight(lit);
            buffer.addVertex(matrix, x, halfH, z).setColor(color).setUv(1.0F, 0.0F).setLight(lit);
         });
      }
   }

   /** The phone alone, at the size it has in a character's hand. */
   static void drawSmall(PoseStack pose, SubmitNodeCollector nodes, int light) {
      float halfH = 0.2F;
      float halfW = halfH * W / H;
      slab(pose, nodes, light, halfW, halfH, FULL_BRIGHT);
      // Its back, for whoever looks from the other side.
      float u = usedU;
      nodes.submitCustomGeometry(pose, RenderTypes.text(ID), (matrix, buffer) -> {
         buffer.addVertex(matrix, halfW, halfH, -0.02F).setColor(0xFF101014).setUv(u, 1.0F).setLight(light);
         buffer.addVertex(matrix, halfW, -halfH, -0.02F).setColor(0xFF101014).setUv(u, 0.0F).setLight(light);
         buffer.addVertex(matrix, -halfW, -halfH, -0.02F).setColor(0xFF101014).setUv(0.0F, 0.0F).setLight(light);
         buffer.addVertex(matrix, -halfW, halfH, -0.02F).setColor(0xFF101014).setUv(0.0F, 1.0F).setLight(light);
      });
   }

   private static void slab(PoseStack pose, SubmitNodeCollector nodes, int light, float halfW, float halfH, int screenLight) {
      float u = usedU;
      // Layers behind the screen give the phone its edge; the rounded outline comes with the picture.
      for (int layer = 5; layer >= 0; layer--) {
         float z = -layer * 0.0036F;
         int color = layer == 0 ? -1 : (layer == 5 ? 0xFF26262A : 0xFF55555C);
         int lit = layer == 0 ? screenLight : light;
         nodes.submitCustomGeometry(pose, RenderTypes.text(ID), (matrix, buffer) -> {
            buffer.addVertex(matrix, -halfW, halfH, z).setColor(color).setUv(0.0F, 1.0F).setLight(lit);
            buffer.addVertex(matrix, -halfW, -halfH, z).setColor(color).setUv(0.0F, 0.0F).setLight(lit);
            buffer.addVertex(matrix, halfW, -halfH, z).setColor(color).setUv(u, 0.0F).setLight(lit);
            buffer.addVertex(matrix, halfW, halfH, z).setColor(color).setUv(u, 1.0F).setLight(lit);
         });
      }
   }

   /** The player's own arm, with the phone resting in its hand. */
   private static void arm(PoseStack pose, SubmitNodeCollector nodes, int light, int side, float halfH) {
      Minecraft mc = Minecraft.getInstance();
      AbstractClientPlayer player = mc.player;
//? if >=26.3 {
/*      @SuppressWarnings("unchecked")
      AvatarRenderer<AbstractClientPlayer> model = (AvatarRenderer<AbstractClientPlayer>)(Object)mc.getEntityRenderDispatcher().getRenderer(player);
*///?} else {
      AvatarRenderer<AbstractClientPlayer> model = mc.getEntityRenderDispatcher().getPlayerRenderer(player);
//?}
      Identifier skin = player.getSkin().body().texturePath();
      pose.pushPose();
      pose.translate(side * 0.02F, -halfH + 0.13F, -0.17F);
      pose.mulPose(new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, side * -0.35F, 0.9F, -0.25F));
      // The end of the arm model, which is the hand, goes to the point above.
      pose.translate(side * 0.437F, -0.741F, 0.0F);
      if (side > 0) {
//? if >=26.4 {
/*         model.submitRightHand(pose, nodes, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
*///?} elif >=1.21.2 {
         model.renderRightHand(pose, nodes, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
//?} else {
/*         model.renderRightHand(pose, nodes, light, player);
*///?}
      } else {
//? if >=26.4 {
/*         model.submitLeftHand(pose, nodes, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
*///?} elif >=1.21.2 {
         model.renderLeftHand(pose, nodes, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
//?} else {
/*         model.renderLeftHand(pose, nodes, light, player);
*///?}
      }

      pose.popPose();
   }

//? if >=26.4 {
/*   // The off-screen picture, as a texture the hand can use.
   private static final class Canvas implements TextureHandle {
      private com.mojang.renderpearl.api.textures.GpuTextureView view;

      void use(RenderTarget from) {
         this.view = from.getColorTextureView();
      }

      @Override
      public com.mojang.renderpearl.api.textures.GpuTextureView textureView() {
         return this.view;
      }

      @Override
      public com.mojang.renderpearl.api.textures.GpuSampler sampler() {
         return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
      }
   }
*///?} elif >=1.21.6 {
   // The off-screen picture, as a texture the hand can use.
   private static final class Canvas extends AbstractTexture {
      void use(RenderTarget from) {
         this.texture = from.getColorTexture();
         this.textureView = from.getColorTextureView();
//? if >=1.21.11 {
         this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
//?} else {
/*         this.setFilter(true, false);
*///?}
      }

      @Override
      public void close() {
         // The render target owns the texture.
      }
   }
//?} else {
/*   // The off-screen picture, as a texture the hand can use.
   private static final class Canvas extends AbstractTexture {
      private RenderTarget from;

      void use(RenderTarget from) {
         this.from = from;
//? if >=1.21.5 {
         this.texture = from.getColorTexture();
//?}
         this.setFilter(true, false);
      }

//? if <1.21.5 {
/^      @Override
      public int getId() {
         return this.from.getColorTextureId();
      }
^///?}

//? if <1.21.4 {
/^      @Override
      public void load(net.minecraft.server.packs.resources.ResourceManager resources) {
      }
^///?}

      @Override
      public void close() {
         // The render target owns the texture.
      }

//? if <1.21.5 {
/^      @Override
      public void releaseId() {
      }
^///?}
   }
*///?}
}
