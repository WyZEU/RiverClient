package dev.globalphone.client;

import com.mojang.blaze3d.platform.InputConstants.Type;
import dev.globalphone.client.ui.PhoneOS;
import dev.globalphone.client.ui.PhoneScreen;
import dev.globalphone.core.Notifier;
import dev.globalphone.core.Phone;
import dev.globalphone.core.PhoneConfig;
import dev.globalphone.core.audio.ToneSynth;
import dev.globalphone.core.call.CallManager;
import dev.globalphone.core.rtc.MediaEngine;
import dev.wyz.clientcore.phone.PhoneLink;
import java.nio.file.Path;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
//? if >=1.21.9 {
import net.minecraft.client.KeyMapping.Category;
//?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public final class GlobalPhoneClient {
//? if >=1.21.9 {
   private static final Category CATEGORY = Category.register(Identifier.fromNamespaceAndPath("globalphone", "main"));
//?} else {
/*   private static final String CATEGORY = "key.category.globalphone.main";
*///?}
   public static Phone phone;
   public static KeyMapping answerKey;
   public static KeyMapping muteKey;
   public static KeyMapping holdKey;
   private static HudOverlay hud;
   private static boolean inLiveCall;
   private static boolean started;
   private static GameCapture capture;
   private static String phoneState = "";
   private static long phoneStateAt;
   private static long ringAt;

   public static void init() {
      Minecraft mc = Minecraft.getInstance();
      Path dir = FabricLoader.getInstance().getConfigDir();
      PhoneConfig cfg = PhoneConfig.load(dir.resolve("globalphone.json"));
      build(cfg);
      answerKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.globalphone.answer", Type.KEYSYM, com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(), CATEGORY));
      muteKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.globalphone.mute", Type.KEYSYM, com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(), CATEGORY));
      holdKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.globalphone.hold", Type.KEYSYM, com.mojang.blaze3d.platform.InputConstants.KEY_H, CATEGORY));
      ClientLifecycleEvents.CLIENT_STOPPING.register(c -> phone.stop());
      ClientTickEvents.END_CLIENT_TICK.register(GlobalPhoneClient::tick);
      LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
         if (renderer instanceof AvatarRenderer<?> avatar) {
            helper.register(new HeldPhoneLayer(avatar));
         }
      });
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("globalphone", "overlay"), (ctx, tickCounter) -> hud.render(ctx));
      WorldRenderEvents.END_MAIN.register(ctx -> capture.onWorldRendered());
   }

   private static void build(PhoneConfig cfg) {
      Minecraft mc = Minecraft.getInstance();
      Notifier notifier = (k, t, b, s) -> {
         if (hud != null) {
            hud.post(k, t, b, s);
         }
      };
      phone = new Phone(cfg, PhoneLink::new, mc::execute, notifier, new ToneSynth(cfg), new MediaEngine(MediaEngine.AudioMode.DEVICES));
      hud = new HudOverlay(phone);
      capture = new GameCapture(phone);
   }

   /**
    * Runs the phone while the module is on. Nothing is sent anywhere until the player has
    * agreed to the beta notice.
    */
   private static void syncRunning() {
      boolean want = dev.wyz.clientcore.phone.RiverPhone.enabled() && phone.config.betaNoticeAccepted;
      if (want != started) {
         started = want;
         if (want) {
            phone.start();
         } else {
            phone.stop();
         }
      }
   }

   private static void showBetaNotice(Screen back) {
      Minecraft mc = Minecraft.getInstance();
      mc.setScreen(new ConfirmScreen(accept -> {
         PhoneConfig cfg = phone.config;
         cfg.betaNoticeShown = true;
         cfg.betaNoticeAccepted = accept;
         cfg.save();
         mc.setScreen(accept ? new PhoneScreen(phone) : back);
         if (accept) {
            PhoneOS.get(phone).maybeSetup();
         }
      }, Component.literal("Global Phone (beta)"), Component.literal(
         "Your contacts are your River friends, and texts are your River messages.\n\n"
            + "Calls connect your game straight to your friend's, so they can see your IP address. "
            + "Only call people you trust. The microphone and camera are asked for before they are used."
      ), Component.literal("Turn on"), Component.literal("Not now")));
   }

   public static void openPhone() {
      Minecraft mc = Minecraft.getInstance();
      if (!phone.config.betaNoticeAccepted) {
         if (!(mc.screen instanceof ConfirmScreen)) {
            showBetaNotice(mc.screen);
         }
      } else if (!(mc.screen instanceof PhoneScreen)) {
         // Texts sent from the launcher or River's friends screen never came past the phone.
         phone.conversations.values().forEach(c -> c.historyLoaded = false);
         mc.setScreen(new PhoneScreen(phone));
         PhoneOS.get(phone).maybeSetup();
      }
   }

   private static void tick(Minecraft mc) {
      dev.wyz.clientcore.phone.SelfieCamera.check(mc);
      CaptureShield.tick();
      syncRunning();
      while (holdKey.consumeClick()) {
         if (mc.screen == null && phone.config.betaNoticeAccepted) {
            PhoneHand.toggle();
         }
      }

      while (answerKey.consumeClick()) {
         CallManager.Phase p = phone.calls.phase();
         if (p == CallManager.Phase.INCOMING) {
            openPhone();
            if (mc.screen instanceof PhoneScreen) {
               PhoneOS.get(phone).acceptCall();
            }
         } else if (phone.calls.inCall()) {
            phone.calls.hangup();
         }
      }

      while (muteKey.consumeClick()) {
         if (phone.calls.live()) {
            phone.calls.toggleMic();
         }
      }

      ((PhoneLink) phone.backend).tick();
      phone.calls.tick();

      // Once a call starts, the phone moves to the side so you can walk and look around.
      CallManager.Phase phase = phone.calls.phase();
      boolean live = phase != CallManager.Phase.IDLE && phase != CallManager.Phase.INCOMING && phase != CallManager.Phase.ENDED;
      if (live && !inLiveCall && phone.config.showCallPip && mc.screen instanceof PhoneScreen screen) {
         screen.onClose();
      }

      inLiveCall = live;
      sharePhone(mc);
      hearFriendsRing(mc);
   }

   /** Lets friends see the phone in your hand. Said when it changes, and every half minute. */
   private static void sharePhone(Minecraft mc) {
      String state = "";
      if (phone.config.showFriends && phone.config.betaNoticeAccepted && mc.level != null) {
         if (phone.calls.phase() == CallManager.Phase.INCOMING) {
            state = "ring";
         } else if (PhoneHand.holding(mc, phone) || PhoneScreen.isOpen()) {
            state = "hold";
         }
      }

      String hand = phone.config.phoneHand == 1 ? "right" : (phone.config.phoneHand == 2 ? "left" : "");
      String said = state.isEmpty() ? state : state + " " + hand;
      long now = System.currentTimeMillis();
      if (phone.online() && now - phoneStateAt > 1000L && (!said.equals(phoneState) || !state.isEmpty() && now - phoneStateAt > 30_000L)) {
         phoneState = said;
         phoneStateAt = now;
         phone.sendPhoneState(state, hand);
      }
   }

   /** A friend nearby who is being rung can be heard, from where they stand. */
   private static void hearFriendsRing(Minecraft mc) {
      long now = System.currentTimeMillis();
      if (mc.level == null || mc.player == null || now - ringAt < 2000L) {
         return;
      }

      for (Player other : mc.level.players()) {
         if (other != mc.player && other.distanceToSqr(mc.player) < 256.0 && phone.friendPhone(other.getUUID().toString()).equals("ring")) {
            ringAt = now;
            chime(mc, other, 1.4F);
            phone.later(180L, () -> chime(mc, other, 1.7F));
         }
      }
   }

   private static void chime(Minecraft mc, Player at, float pitch) {
      if (mc.level != null) {
         mc.level.playLocalSound(at.getX(), at.getY() + 1.0, at.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.7F, pitch, false);
      }
   }
}
