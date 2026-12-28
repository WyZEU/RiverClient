package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Photos;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Json;
import java.util.Base64;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.FormattedCharSequence;

/** A photo about to be posted on Chunk. */
@Environment(EnvType.CLIENT)
final class ComposeView extends View {
   private final byte[] jpeg;
   private final String key = "compose:" + System.nanoTime();
   private final TextInput caption = new TextInput("Say something");
   private boolean everyone;
   private boolean sending;
   private String problem = "";

   ComposeView(PhoneOS os, byte[] jpeg) {
      super(os);
      this.jpeg = jpeg;
      this.caption.maxLength = 200;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.grouped);
      Photos.Photo photo = Photos.of(this.key, this.jpeg);
      float ph = Math.min(150.0F, (w - 24.0F) * photo.height() / Math.max(1, photo.width()));
      photo.draw(g, 12.0F, 56.0F, w - 24.0F, ph);
      float y = 56.0F + ph + 10.0F;
      y += W.field(g, this.caption, 12.0F, y, w - 24.0F, null) + 10.0F;
      g.text("Show to everyone", 14.0F, y + 3.0F, t.text, 0.8F);
      W.toggle(g, w - 50.0F, y, this.everyone);
      g.hit(12.0F, y - 3.0F, w - 24.0F, 22.0F, () -> this.everyone = !this.everyone);
      y += 20.0F;
      g.text(this.everyone ? "Friends see it now, others after staff check it." : "Only your River friends see it.",
         14.0F, y, t.text2, 0.6F);
      y += 14.0F;
      W.pill(g, this.sending ? "Posting…" : "Post", 12.0F, y, w - 24.0F, 26.0F, Theme.ACCENT, -1, this.sending ? () -> {} : this::post);
      y += 34.0F;
      List<FormattedCharSequence> lines = this.problem.isEmpty() ? List.of() : g.wrap(this.problem, w - 28.0F, 0.65F);
      for (FormattedCharSequence line : lines) {
         g.text(line, 14.0F, y, t.red, 0.65F);
         y += 9.0F;
      }

      W.nav(g, this.os, w, "New Post", "Back");
   }

   private void post() {
      if (this.phone.config.chunkRules) {
         this.send();
         return;
      }

      this.os.showSheet(new PhoneOS.Sheet(Textures.Glyph.INFO, "Chunk Rules",
         "No nudity or gore, no hate or bullying, no real people without their OK, no links or personal details. "
            + "Staff can remove posts and stop you posting.",
         "I Agree", "Cancel", () -> {
            this.phone.config.chunkRules = true;
            this.phone.config.save();
            this.send();
         }, null));
   }

   private void send() {
      this.sending = true;
      this.problem = "";
      Photos.Photo photo = Photos.of(this.key, this.jpeg);
      this.phone.backend.request("feed.post", Json.obj("data", Base64.getEncoder().encodeToString(this.jpeg),
            "caption", this.caption.get(), "everyone", this.everyone, "w", photo.width(), "h", photo.height()))
         .whenComplete((reply, error) -> this.phone.clientThread.execute(() -> {
            this.sending = false;
            if (error != null) {
               this.problem = error.getMessage();
            } else if (this.os.top() == this) {
               this.os.openApp(Textures.AppIcon.CHUNK);
            }
         }));
   }

   @Override
   public boolean key(int key, int scancode, int mods) {
      return this.caption.key(key, mods);
   }

   @Override
   public boolean chr(char c, int mods) {
      return this.caption.chr(c, mods);
   }
}
