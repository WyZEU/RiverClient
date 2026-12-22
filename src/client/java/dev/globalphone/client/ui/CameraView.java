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

/** The camera: your view, or your character turned towards you. A picture can be sent or saved. */
@Environment(EnvType.CLIENT)
final class CameraView extends View {
   /** Who the picture goes to; null when the camera was opened from the home screen. */
   private final String partner;
   private boolean selfie;
   private byte[] shot;
   private String shotKey;
   private String notice = "";
   private long flashAt;

   CameraView(PhoneOS os, String partner) {
      super(os);
      this.partner = partner;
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
      if (this.shot == null) {
         Camera.look(this.selfie);
         if (!Camera.draw(g, 0.0F, top, w, boxH)) {
            g.textCentered(Minecraft.getInstance().level == null ? "Join a world to use the camera." : "Starting camera…",
               w / 2.0F, top + boxH / 2.0F, -6250336, 0.7F);
         }
      } else {
         Photos.Photo photo = Photos.of(this.shotKey, this.shot);
         float ph = Math.min(boxH, w * photo.height() / photo.width());
         photo.draw(g, 0.0F, top + (boxH - ph) / 2.0F, w, ph);
      }

      long since = System.currentTimeMillis() - this.flashAt;
      if (since < 180L) {
         g.rect(0.0F, top, w, boxH, Theme.alpha(-1, 1.0F - since / 180.0F));
      }

      g.hit(0.0F, 24.0F, 40.0F, 30.0F, this.os::back);
      g.glyph(Textures.Glyph.CLOSE, 12.0F, 34.0F, 11.0F, -1);
      if (!this.notice.isEmpty()) {
         g.textCentered(this.notice, w / 2.0F, h - 90.0F, -1, 0.7F);
      } else if (this.shot == null) {
         g.textCentered("Drag to look around", w / 2.0F, h - 90.0F, -6250336, 0.7F);
      }

      if (this.shot == null) {
         float cy = h - 48.0F;
         boolean hov = g.hover(w / 2.0F - 24.0F, cy - 24.0F, 48.0F, 48.0F);
         g.circle(w / 2.0F, cy, 24.0F, -1);
         g.circle(w / 2.0F, cy, 21.0F, -16777216);
         g.circle(w / 2.0F, cy, 18.0F, hov ? -3355444 : -1);
         g.hit(w / 2.0F - 24.0F, cy - 24.0F, 48.0F, 48.0F, this::shoot);
         W.roundButton(g, Textures.Glyph.FLIP, w - 32.0F, cy, 14.0F, -13421773, -1, null, () -> {
            this.selfie = !this.selfie;
            this.notice = "";
         });
      } else {
         float y = h - 62.0F;
         W.pill(g, "Retake", 8.0F, y, 54.0F, 24.0F, -13421773, -1, () -> {
            this.shot = null;
            this.notice = "";
         });
         W.pill(g, "Save", 68.0F, y, 54.0F, 24.0F, -13421773, -1, this::save);
         W.pill(g, "Send", 128.0F, y, 54.0F, 24.0F, -16087809, -1, this::send);
      }
   }

   private void shoot() {
      byte[] picture = Camera.shoot();
      if (picture != null) {
         this.shot = picture;
         this.shotKey = "shot:" + System.nanoTime();
         this.flashAt = System.currentTimeMillis();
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
