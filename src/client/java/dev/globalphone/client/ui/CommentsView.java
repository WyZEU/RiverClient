package dev.globalphone.client.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Json;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.FormattedCharSequence;

/** The comments under a post. Only the poster's friends can write them. */
@Environment(EnvType.CLIENT)
final class CommentsView extends View {
   private final String post;
   private final TextInput input = new TextInput("Add a comment");
   private final List<JsonObject> comments = new ArrayList<>();
   private boolean canComment;
   private boolean loaded;
   private String problem = "";

   CommentsView(PhoneOS os, String post) {
      super(os);
      this.post = post;
      this.input.maxLength = 140;
      this.input.onSubmit = this::send;
   }

   @Override
   public void onShow() {
      this.ask("feed.comments", Json.obj("id", this.post));
   }

   private void ask(String op, JsonObject body) {
      this.phone.backend.request(op, body).whenComplete((reply, error) -> this.phone.clientThread.execute(() -> {
         this.loaded = true;
         if (error != null) {
            this.problem = error.getMessage();
            return;
         }

         this.problem = "";
         JsonObject page = reply.getAsJsonObject();
         this.canComment = Json.bool(page, "canComment", false);
         this.comments.clear();
         for (JsonElement comment : Json.arr(page, "comments")) {
            this.comments.add(comment.getAsJsonObject());
         }

         if ("feed.comment".equals(op)) {
            this.input.set("");
         }
      }));
   }

   private void send() {
      if (!this.input.isEmpty()) {
         this.ask("feed.comment", Json.obj("id", this.post, "text", this.input.get()));
      }
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.bg);
      float top = 54.0F;
      float bottom = h - 46.0F;
      this.viewportHeight = bottom - top;
      this.clampScroll();
      g.pushClip(0.0F, top, w, this.viewportHeight);
      float y = top + 6.0F - this.scrollY;
      float start = y;
      for (JsonObject comment : this.comments) {
         String id = Json.str(comment, "id");
         g.avatar(Json.str(comment, "uuid"), 8.0F, y, 12.0F, t.bg);
         g.bold(Json.str(comment, "name"), 25.0F, y + 2.0F, t.text, 0.68F);
         if (Json.bool(comment, "canDelete", false)) {
            g.textRight("Delete", w - 10.0F, y + 2.0F, t.text2, 0.55F);
            g.hit(w - 40.0F, y - 3.0F, 34.0F, 14.0F, () -> this.delete(id));
         } else {
            g.glyph(Textures.Glyph.FLAG, w - 17.0F, y + 1.0F, 8.0F, t.text3);
            g.hit(w - 24.0F, y - 3.0F, 18.0F, 14.0F, () -> this.os.push(new ReportView(this.os, this.post, id, () -> {})));
         }

         y += 14.0F;
         for (FormattedCharSequence line : g.wrap(Json.str(comment, "text"), w - 36.0F, 0.72F)) {
            g.text(line, 25.0F, y, t.text, 0.72F);
            y += 9.0F;
         }

         y += 8.0F;
      }

      this.contentHeight = y - start + 6.0F;
      g.popClip();
      if (this.comments.isEmpty() && this.loaded) {
         W.empty(g, this.problem.isEmpty() ? "No comments yet." : this.problem, w, 150.0F);
      }

      g.rect(0.0F, bottom, w, 0.5F, t.separator);
      if (this.canComment) {
         W.field(g, this.input, 8.0F, bottom + 5.0F, w - 40.0F, null);
         W.iconButton(g, Textures.Glyph.SEND, w - 23.0F, bottom + 9.5F, 13.0F, Theme.ACCENT, this::send);
         if (!this.problem.isEmpty() && !this.comments.isEmpty()) {
            g.textCentered(g.ellipsize(this.problem, w - 20.0F, 0.6F), w / 2.0F, bottom - 11.0F, t.red, 0.6F);
         }
      } else if (this.loaded) {
         g.textCentered("Only their friends can comment.", w / 2.0F, bottom + 12.0F, t.text2, 0.65F);
      }

      W.nav(g, this.os, w, "Comments", "Back");
   }

   private void delete(String comment) {
      this.phone.backend.request("feed.delete", Json.obj("id", this.post, "comment", comment))
         .whenComplete((reply, error) -> this.phone.clientThread.execute(this::onShow));
   }

   @Override
   public boolean key(int key, int scancode, int mods) {
      return this.input.key(key, mods);
   }

   @Override
   public boolean chr(char c, int mods) {
      return this.input.chr(c, mods);
   }
}
