package dev.globalphone.client.ui;

import dev.globalphone.client.CaptureShield;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.client.VideoTexture;
import dev.globalphone.core.Model;
import dev.globalphone.core.Phone;
import dev.globalphone.core.TimeFmt;
import dev.globalphone.core.call.CallManager;
import dev.globalphone.core.rtc.RtcSession;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.9 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.network.chat.Component;

/** A video call over the whole window: all of what your friend is showing, nothing cut off. */
@Environment(EnvType.CLIENT)
public final class TheaterScreen extends Screen {
   private static final long HIDE_AFTER = 3000L;
   private final Phone phone;
   private final Gfx g = new Gfx();
   private final VideoTexture remote = new VideoTexture("theater_remote");
   private final VideoTexture local = new VideoTexture("theater_local");
   private long movedAt = System.currentTimeMillis();
   private int lastX;
   private int lastY;
   private float health = -1.0F;

   TheaterScreen(Phone phone) {
      super(Component.translatable("screen.globalphone.phone"));
      this.phone = phone;
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
   }

   @Override
   protected void init() {
      this.phone.calls.setFullScreen(true);
   }

   @Override
   public void removed() {
      this.phone.calls.setFullScreen(false);
   }

   @Override
   public void tick() {
      CallManager.Phase phase = this.phone.calls.phase();
      if (phase == CallManager.Phase.IDLE || phase == CallManager.Phase.ENDED) {
         Minecraft.getInstance().setScreen(new PhoneScreen(this.phone));
         return;
      }

      // You cannot see the world from here, so being hurt puts you straight back in it.
      if (this.minecraft.player != null) {
         float now = this.minecraft.player.getHealth();
         if (now < this.health) {
            Minecraft.getInstance().setScreen(null);
         }

         this.health = now;
      }
   }

   @Override
   public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
      if (mouseX != this.lastX || mouseY != this.lastY) {
         this.lastX = mouseX;
         this.lastY = mouseY;
         this.movedAt = System.currentTimeMillis();
      }

      CallManager c = this.phone.calls;
      RtcSession s = c.session();
      Model.Profile p = c.peerProfile();
      float w = this.width;
      float h = this.height;
      this.g.begin(ctx, 0.0F, 0.0F, 1.0F, mouseX, mouseY, Theme.DARK);
      this.g.interactive = true;

      try {
         this.g.rect(0.0F, 0.0F, w, h, 0xFF000000);
         boolean theirs = s != null && c.remoteCamOn() && this.remote.update(s.remoteFrames);
         if (theirs) {
            // Only a camera shows a face; a shared game view can be captured like any other.
            if (!"minecraft".equals(c.remoteSource()) && !"selfie".equals(c.remoteSource())) {
               CaptureShield.faceShown();
            }

            this.remote.drawFit(this.g, 0.0F, 0.0F, w, h);
         } else if (p != null) {
            this.g.avatar(p.uuid, w / 2.0F - 24.0F, h / 2.0F - 44.0F, 48.0F, 0);
            this.g.boldCentered(p.username, w / 2.0F, h / 2.0F + 14.0F, -1, 1.2F);
            this.g.textCentered("Camera off", w / 2.0F, h / 2.0F + 30.0F, 0x99FFFFFF, 0.9F);
         }

         boolean shown = System.currentTimeMillis() - this.movedAt < HIDE_AFTER || !theirs;
         if (s != null && c.videoMode() != RtcSession.VideoMode.OFF && this.local.update(s.localFrames)) {
            float pw = Math.min(150.0F, w * 0.2F);
            float ph = pw * this.local.height() / Math.max(1, this.local.width());
            float px = w - pw - 10.0F;
            float py = h - ph - (shown ? 62.0F : 10.0F);
            this.g.shadow(px, py, pw, ph, 5.0F, 0x66000000);
            this.local.drawCover(this.g, px, py, pw, ph, false);
         }

         if (shown) {
            this.controls(c, p, w, h);
         }
      } finally {
         this.g.end();
      }
   }

   private void controls(CallManager c, Model.Profile p, float w, float h) {
      this.g.gradient(0.0F, 0.0F, w, 46.0F, 0xAA000000, 0);
      this.g.gradient(0.0F, h - 70.0F, w, 70.0F, 0, 0xCC000000);
      if (p != null) {
         this.g.bold(p.username, 12.0F, 10.0F, -1, 1.0F);
      }

      String status = c.phase() == CallManager.Phase.ACTIVE ? TimeFmt.duration(c.durationMs()) : "Reconnecting…";
      this.g.text(status, 12.0F, 23.0F, 0xB3FFFFFF, 0.8F);
      this.g.textRight("Esc to go back", w - 12.0F, 12.0F, 0x80FFFFFF, 0.8F);
      float cy = h - 32.0F;
      float step = 44.0F;
      float x = w / 2.0F - step * 2.0F;
      W.roundButton(this.g, c.micOn() ? Textures.Glyph.MIC : Textures.Glyph.MIC_OFF, x, cy, 15.0F, c.micOn() ? 0x59FFFFFF : -1,
         c.micOn() ? -1 : 0xFF1C1C1E, "mute", c::toggleMic);
      boolean camOn = c.videoMode() != RtcSession.VideoMode.OFF;
      W.roundButton(this.g, camOn ? Textures.Glyph.VIDEO : Textures.Glyph.VIDEO_OFF, x + step, cy, 15.0F, camOn ? 0x59FFFFFF : -1,
         camOn ? -1 : 0xFF1C1C1E, "video", () -> {
            if (camOn) {
               c.setVideoMode(RtcSession.VideoMode.OFF);
            } else if (this.phone.config.gameCapturePermission) {
               c.setVideoMode(RtcSession.VideoMode.MINECRAFT);
            } else {
               // Sharing has to be allowed first, which the phone asks about.
               this.back();
            }
         });
      W.roundButton(this.g, Textures.Glyph.FLIP, x + step * 2.0F, cy, 15.0F, c.selfie() ? -1 : 0x59FFFFFF,
         c.selfie() ? 0xFF1C1C1E : -1, "flip", camOn ? c::flip : null);
      W.roundButton(this.g, Textures.Glyph.SHRINK, x + step * 3.0F, cy, 15.0F, 0x59FFFFFF, -1, "phone", this::back);
      W.roundButton(this.g, Textures.Glyph.PHONE, x + step * 4.0F, cy, 15.0F, 0xFFFF3B30, -1, "end", c::hangup);
   }

   private void back() {
      Minecraft.getInstance().setScreen(new PhoneScreen(this.phone));
   }

   @Override
   public void onClose() {
      this.back();
   }

   @Override
//? if >=1.21.9 {
   public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
      this.movedAt = System.currentTimeMillis();
      this.g.click(click.x(), click.y(), click.button());
//?} else {
/*   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      this.movedAt = System.currentTimeMillis();
      this.g.click(mouseX, mouseY, button);
*///?}
      return true;
   }

   @Override
//? if >=1.21.9 {
   public boolean keyPressed(KeyEvent input) {
      int keyCode = input.key();
//?} else {
/*   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
*///?}
      if (keyCode == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || keyCode == dev.wyz.clientcore.phone.RiverPhone.openKey()) {
         this.back();
         return true;
      }

//? if >=1.21.9 {
      return super.keyPressed(input);
//?} else {
/*      return super.keyPressed(keyCode, scanCode, modifiers);
*///?}
   }
}
