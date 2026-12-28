package dev.globalphone.client.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Photos;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Json;
import dev.globalphone.core.TimeFmt;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.FormattedCharSequence;

/** Chunk: photos from friends, and the ones staff have let everyone see. */
@Environment(EnvType.CLIENT)
final class FeedView extends View {
   private static final float TOP = 74.0F;
   /* The photos last fetched, so going back and forth does not ask again. */
   private static final Map<String, byte[]> pictures = new LinkedHashMap<>(32, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
         return this.size() > 30;
      }
   };
   private final Set<String> asked = new HashSet<>();
   private final List<JsonObject> posts = new ArrayList<>();
   private boolean everyone;
   private boolean loading;
   private boolean more;
   private String problem = "";
   /* Answers for a tab that has since been left are thrown away. */
   private int round;

   FeedView(PhoneOS os) {
      super(os);
   }

   @Override
   public void onShow() {
      this.load(false);
   }

   private void load(boolean next) {
      int mine = ++this.round;
      this.loading = true;
      this.problem = "";
      long before = next && !this.posts.isEmpty() ? Json.num(this.posts.get(this.posts.size() - 1), "at", 0L) : 0L;
      this.phone.backend.request("feed.list", Json.obj("tab", this.everyone ? "everyone" : "friends", "before", before))
         .whenComplete((reply, error) -> this.phone.clientThread.execute(() -> {
            if (mine != this.round) {
               return;
            }

            this.loading = false;
            if (error != null) {
               this.problem = error.getMessage();
               return;
            }

            if (!next) {
               this.posts.clear();
            }

            JsonObject page = reply.getAsJsonObject();
            for (JsonElement post : Json.arr(page, "posts")) {
               this.posts.add(post.getAsJsonObject());
            }

            this.more = Json.bool(page, "more", false);
         }));
   }

   private void tab(boolean all) {
      if (all != this.everyone) {
         this.everyone = all;
         this.posts.clear();
         this.more = false;
         this.scrollY = 0.0F;
         this.load(false);
      }
   }

   private Photos.Photo picture(String id) {
      byte[] bytes = pictures.get(id);
      if (bytes != null) {
         return Photos.of("feed:" + id, bytes);
      }

      if (this.asked.add(id)) {
         this.phone.backend.request("feed.image", Json.obj("id", id)).whenComplete((reply, error) -> this.phone.clientThread.execute(() -> {
            if (error == null) {
               pictures.put(id, Base64.getDecoder().decode(Json.str(reply.getAsJsonObject(), "data")));
            }
         }));
      }

      return null;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.bg);
      this.viewportHeight = h - TOP - 16.0F;
      this.clampScroll();
      g.pushClip(0.0F, TOP, w, this.viewportHeight);
      float y = TOP - this.scrollY;
      float start = y;
      for (JsonObject post : this.posts) {
         y = this.post(g, post, w, y);
      }

      if (this.more && !this.loading) {
         W.pill(g, "Show More", w / 2.0F - 34.0F, y + 4.0F, 68.0F, 20.0F, t.field, t.text, () -> this.load(true));
         y += 28.0F;
      }

      this.contentHeight = y - start + 6.0F;
      g.popClip();
      if (this.posts.isEmpty()) {
         if (this.loading) {
            W.spinner(g, w / 2.0F, 180.0F, 7.0F, t.text2);
         } else {
            String note = !this.problem.isEmpty() ? this.problem
               : (this.everyone ? "Nothing public yet." : "Nothing yet. Post the first photo.");
            W.empty(g, note, w, 170.0F);
         }
      }

      g.hit(0.0F, 24.0F, 34.0F, 24.0F, this.os::back);
      g.glyph(Textures.Glyph.BACK, 12.0F, 30.0F, 10.0F, Theme.ACCENT);
      g.boldCentered("Chunk", w / 2.0F, 31.0F, t.text, 1.0F);
      W.iconButton(g, Textures.Glyph.PLUS, w - 24.0F, 28.0F, 13.0F, Theme.ACCENT, this::add);
      this.segment(g, "Friends", 14.0F, w / 2.0F - 14.0F, !this.everyone, () -> this.tab(false));
      this.segment(g, "Everyone", w / 2.0F, w / 2.0F - 14.0F, this.everyone, () -> this.tab(true));
   }

   private void segment(Gfx g, String label, float x, float w, boolean on, Runnable action) {
      g.textCentered(label, x + w / 2.0F, 55.0F, on ? g.t.text : g.t.text2, 0.75F);
      g.rect(x, 68.0F, w, on ? 1.4F : 0.5F, on ? Theme.ACCENT : g.t.separator);
      g.hit(x, 49.0F, w, 22.0F, action);
   }

   private void add() {
      this.os.push(new PickView(this.os, "New Post", "", path ->
         dev.globalphone.client.Wallpapers.forPost(this.phone, path, jpeg -> this.os.push(new ComposeView(this.os, jpeg))), true));
   }

   private float post(Gfx g, JsonObject post, float w, float y) {
      Theme t = g.t;
      String id = Json.str(post, "id");
      String uuid = Json.str(post, "uuid");
      boolean mine = Json.bool(post, "mine", false);
      boolean liked = Json.bool(post, "liked", false);
      String state = Json.str(post, "state", "");
      float ratio = (float)Json.num(post, "h", 9L) / Math.max(1L, Json.num(post, "w", 16L));
      float ih = Math.min(220.0F, w * ratio);
      String caption = Json.str(post, "caption", "");
      List<FormattedCharSequence> lines = caption.isEmpty() ? List.of() : g.wrap(caption, w - 20.0F, 0.72F);
      float tall = 22.0F + ih + 22.0F + lines.size() * 9.0F + (state.isEmpty() ? 0.0F : 11.0F) + 8.0F;
      // Off the screen: only its height matters.
      if (y + tall < TOP || y > TOP + this.viewportHeight) {
         return y + tall;
      }

      g.avatar(uuid, 10.0F, y + 4.0F, 14.0F, t.bg);
      g.bold(Json.str(post, "name"), 30.0F, y + 7.0F, t.text, 0.75F);
      g.textRight(TimeFmt.relative(Json.num(post, "at", 0L)), w - 10.0F, y + 8.0F, t.text2, 0.6F);
      y += 22.0F;
      g.rect(0.0F, y, w, ih, t.field);
      if (!"removed".equals(state)) {
         Photos.Photo photo = this.picture(id);
         if (photo != null) {
            photo.draw(g, 0.0F, y, w, ih);
         }
      }

      y += ih;
      g.glyph(liked ? Textures.Glyph.HEART : Textures.Glyph.HEART_LINE, 10.0F, y + 5.0F, 12.0F, liked ? t.red : t.text);
      g.text(String.valueOf(Json.num(post, "likes", 0L)), 25.0F, y + 8.0F, t.text2, 0.7F);
      g.hit(6.0F, y, 36.0F, 22.0F, () -> this.like(post));
      g.glyph(Textures.Glyph.BUBBLE, 48.0F, y + 5.0F, 12.0F, t.text);
      g.text(String.valueOf(Json.num(post, "comments", 0L)), 63.0F, y + 8.0F, t.text2, 0.7F);
      g.hit(44.0F, y, 36.0F, 22.0F, () -> this.os.push(new CommentsView(this.os, id)));
      if (mine) {
         g.textRight("Delete", w - 10.0F, y + 8.0F, t.text2, 0.65F);
         g.hit(w - 44.0F, y, 40.0F, 22.0F, () -> this.delete(post));
      } else {
         g.glyph(Textures.Glyph.FLAG, w - 20.0F, y + 6.0F, 10.0F, t.text3);
         g.hit(w - 30.0F, y, 26.0F, 22.0F, () -> this.os.push(new ReportView(this.os, id, "", () -> this.posts.remove(post))));
      }

      y += 22.0F;
      for (FormattedCharSequence line : lines) {
         g.text(line, 10.0F, y, t.text, 0.72F);
         y += 9.0F;
      }

      if (!state.isEmpty()) {
         String note = switch (state) {
            case "waiting" -> "Friends see it. Waiting for staff to show everyone.";
            case "hidden" -> "Hidden while staff check it.";
            default -> "Removed by staff.";
         };
         g.text(g.ellipsize(note, w - 20.0F, 0.6F), 10.0F, y + 2.0F, t.orange, 0.6F);
         y += 11.0F;
      }

      g.rect(0.0F, y + 4.0F, w, 0.5F, t.separator);
      return y + 8.0F;
   }

   private void like(JsonObject post) {
      boolean on = !Json.bool(post, "liked", false);
      // Shown at once; the server's count replaces it when it answers.
      post.addProperty("liked", on);
      post.addProperty("likes", Math.max(0L, Json.num(post, "likes", 0L) + (on ? 1 : -1)));
      this.phone.backend.request("feed.like", Json.obj("id", Json.str(post, "id"), "on", on))
         .whenComplete((reply, error) -> this.phone.clientThread.execute(() -> {
            if (error != null) {
               this.load(false);
            } else {
               post.addProperty("likes", Json.num(reply.getAsJsonObject(), "likes", 0L));
            }
         }));
   }

   private void delete(JsonObject post) {
      this.os.showSheet(new PhoneOS.Sheet(Textures.Glyph.CLOSE, "Delete this post?", "It is removed for everyone.", "Delete", "Cancel", () ->
         this.phone.backend.request("feed.delete", Json.obj("id", Json.str(post, "id")))
            .whenComplete((reply, error) -> this.phone.clientThread.execute(() -> {
               if (error == null) {
                  this.posts.remove(post);
               } else {
                  this.problem = error.getMessage();
               }
            })), null));
   }
}
