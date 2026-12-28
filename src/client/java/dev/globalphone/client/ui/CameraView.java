package dev.globalphone.client.ui;

import com.google.gson.JsonObject;
import dev.globalphone.client.Camera;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Photos;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Model;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

/**
 * The camera: what is in front of you, or you holding the phone. Zoom, a timer, filters and
 * your pictures; a shot can be saved, posted or sent.
 */
@Environment(EnvType.CLIENT)
final class CameraView extends View {
   /** Who the picture goes to; null when the camera was opened from the home screen. */
   private final String partner;
   private boolean selfie;
   private byte[] shot;
   private String shotKey;
   private String notice = "";
   private long flashAt;
   /** Seconds the shutter waits: 0, 3 or 10. */
   private int timer;
   private long shootAt;
   /** The shot shown came from the gallery, so it is saved already. */
   private boolean fromGallery;

   CameraView(PhoneOS os, String partner) {
      super(os);
      this.partner = partner;
      Camera.zoom(1.0F);
   }

   void selfie(boolean on) {
      this.selfie = on;
   }

   @Override
   public void onHide() {
      this.shootAt = 0L;
      Camera.close();
   }

   @Override
   public boolean key(int key, int scancode, int mods) {
      if (this.shot == null && key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN) {
         this.press();
         return true;
      }

      return false;
   }

   @Override
   public boolean scroll(double amount) {
      if (this.shot != null || amount == 0.0) {
         return false;
      }

      float[] steps = this.zooms();
      int at = 0;
      for (int i = 0; i < steps.length; i++) {
         if (steps[i] <= Camera.zoom()) {
            at = i;
         }
      }

      Camera.zoom(steps[Math.max(0, Math.min(steps.length - 1, at + (amount > 0.0 ? 1 : -1)))]);
      return true;
   }

   private float[] zooms() {
      return this.selfie ? new float[]{1.0F, 2.0F} : new float[]{1.0F, 2.0F, 4.0F};
   }

   @Override
   public boolean darkStatusBar() {
      return true;
   }

   @Override
   public boolean freeLook() {
      return this.shot == null;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      g.rect(0.0F, 0.0F, w, h, -16777216);
      float top = 62.0F;
      float boxH = h - top - 96.0F;
      if (this.shootAt > 0L && System.currentTimeMillis() >= this.shootAt) {
         this.shootAt = 0L;
         this.shoot();
      }

      if (this.shot == null) {
         // Only on the real screen: the same app drawn on the phone in your hand must not film.
         if (PhoneScreen.isOpen()) {
            Camera.look(this.selfie);
         }

         if (!Camera.draw(g, 0.0F, top, w, boxH)) {
            g.textCentered(Minecraft.getInstance().level == null ? "Join a world to use the camera." : "Starting camera…",
               w / 2.0F, top + boxH / 2.0F, -6250336, 0.7F);
         }
      } else {
         Photos.Photo photo = Photos.of(this.shotKey, this.shot);
         float ph = Math.min(boxH, w * photo.height() / photo.width());
         float pw = ph * photo.width() / photo.height();
         photo.draw(g, (w - pw) / 2.0F, top + (boxH - ph) / 2.0F, pw, ph);
      }

      long since = System.currentTimeMillis() - this.flashAt;
      if (since < 180L) {
         g.rect(0.0F, top, w, boxH, Theme.alpha(-1, 1.0F - since / 180.0F));
      }

      g.hit(0.0F, 24.0F, 40.0F, 30.0F, this.os::back);
      g.glyph(Textures.Glyph.CLOSE, 12.0F, 34.0F, 11.0F, -1);

      if (this.shot == null) {
         String wait = this.timer == 0 ? "Timer off" : "Timer " + this.timer + "s";
         W.pill(g, wait, w - 130.0F, 33.0F, 58.0F, 18.0F, this.timer == 0 ? -13421773 : Theme.ACCENT, -1,
            () -> this.timer = this.timer == 0 ? 3 : this.timer == 3 ? 10 : 0);
         W.pill(g, Camera.FILTERS[Camera.filter()], w - 66.0F, 33.0F, 58.0F, 18.0F,
            Camera.filter() == 0 ? -13421773 : Theme.ACCENT, -1, Camera::nextFilter);

         float[] steps = this.zooms();
         float x = w / 2.0F - (steps.length * 30.0F - 6.0F) / 2.0F;
         for (float step : steps) {
            boolean on = Camera.zoom() == step;
            W.pill(g, (int)step + "x", x, top + boxH - 24.0F, 24.0F, 18.0F, on ? -1 : 0x99000000, on ? -16777216 : -1,
               () -> Camera.zoom(step));
            x += 30.0F;
         }

         if (this.shootAt > 0L) {
            long left = (this.shootAt - System.currentTimeMillis() + 999L) / 1000L;
            g.boldCentered(Long.toString(left), w / 2.0F, top + boxH / 2.0F - 20.0F, -1, 4.0F);
         }
      }

      if (!this.notice.isEmpty()) {
         g.textCentered(this.notice, w / 2.0F, h - 90.0F, -1, 0.7F);
      } else if (this.shot == null) {
         g.textCentered(this.selfie ? "Drag to move the background" : "Drag to aim", w / 2.0F, h - 90.0F, -6250336, 0.7F);
      }

      if (this.shot == null) {
         float cy = h - 48.0F;
         boolean hov = g.hover(w / 2.0F - 24.0F, cy - 24.0F, 48.0F, 48.0F);
         g.circle(w / 2.0F, cy, 24.0F, -1);
         g.circle(w / 2.0F, cy, 21.0F, -16777216);
         g.circle(w / 2.0F, cy, 18.0F, this.shootAt > 0L ? -2545609 : hov ? -3355444 : -1);
         g.hit(w / 2.0F - 24.0F, cy - 24.0F, 48.0F, 48.0F, this::press);
         W.pill(g, "Photos", 10.0F, cy - 10.0F, 44.0F, 20.0F, -13421773, -1, this::gallery);
         W.roundButton(g, Textures.Glyph.FLIP, w - 32.0F, cy, 14.0F, -13421773, -1, null, () -> {
            this.selfie = !this.selfie;
            this.notice = "";
            this.shootAt = 0L;
            Camera.zoom(1.0F);
         });
      } else {
         float y = h - 62.0F;
         W.pill(g, this.fromGallery ? "Back" : "Retake", 6.0F, y, 42.0F, 24.0F, -13421773, -1, () -> {
            this.shot = null;
            this.notice = "";
         });
         if (!this.fromGallery) {
            W.pill(g, "Save", 52.0F, y, 42.0F, 24.0F, -13421773, -1, this::save);
         }

         W.pill(g, "Post", 98.0F, y, 42.0F, 24.0F, -13421773, -1, () -> dev.globalphone.client.Wallpapers.forPost(this.phone, this.shot,
            jpeg -> this.os.push(new ComposeView(this.os, jpeg))));
         W.pill(g, "Send", 144.0F, y, 40.0F, 24.0F, Theme.ACCENT, -1, this::send);
      }
   }

   /** The shutter: now, or after the timer. A second press cancels the wait. */
   private void press() {
      if (this.shootAt > 0L) {
         this.shootAt = 0L;
      } else if (this.timer == 0) {
         this.shoot();
      } else {
         this.shootAt = System.currentTimeMillis() + this.timer * 1000L;
         this.notice = "";
      }
   }

   private void gallery() {
      this.shootAt = 0L;
      this.os.push(new PickView(this.os, "Photos", "Tap a picture to send or post it", path -> {
         this.os.back();
         dev.globalphone.client.Wallpapers.forPost(this.phone, path, jpeg -> {
            this.shot = jpeg;
            this.shotKey = "shot:" + System.nanoTime();
            this.fromGallery = true;
            this.notice = "";
         });
      }, false));
   }

   private void shoot() {
      byte[] picture = Camera.shoot();
      if (picture != null) {
         this.shot = picture;
         this.shotKey = "shot:" + System.nanoTime();
         this.flashAt = System.currentTimeMillis();
         this.fromGallery = false;
         this.notice = "";
      }
   }

   private void save() {
      Path folder = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
      String name = "phone-" + new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date()) + ".jpg";

      try {
         Files.createDirectories(folder);
         Files.write(folder.resolve(name), this.shot);
         this.notice = "Saved to screenshots";
      } catch (IOException error) {
         this.notice = "Could not save the picture";
      }
   }

   private void send() {
      if (this.partner != null) {
         this.sendTo(this.partner);
         this.os.back();
      } else {
         this.os.push(new FriendPickerView(this.os, "Send Photo", friend -> {
            this.sendTo(friend.uuid);
            this.os.back();
            this.os.back();
            this.os.push(new ConversationView(this.os, friend.uuid));
         }));
      }
   }

   private void sendTo(String uuid) {
      Photos.Photo photo = Photos.of(this.shotKey, this.shot);
      JsonObject attach = new JsonObject();
      attach.addProperty("kind", "photo");
      attach.addProperty("w", photo.width());
      attach.addProperty("h", photo.height());
      this.phone.sendAttachment(uuid, "Photo", attach, this.shot);
   }
}
