package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Json;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** Why a post or a comment is being reported. */
@Environment(EnvType.CLIENT)
final class ReportView extends View {
   private static final String[] REASONS = new String[]{
      "Nudity or sexual", "Hate or bullying", "Violence or gore", "Personal details", "Spam", "Something else"
   };
   private final String post;
   private final String comment;
   private final Runnable then;
   private boolean sent;
   private String problem = "";

   ReportView(PhoneOS os, String post, String comment, Runnable then) {
      super(os);
      this.post = post;
      this.comment = comment;
      this.then = then;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.grouped);
      if (this.sent) {
         g.boldCentered("Thanks", w / 2.0F, 150.0F, t.text, 1.2F);
         g.textCentered("Staff will look at it.", w / 2.0F, 170.0F, t.text2, 0.75F);
      } else {
         float y = 62.0F;
         for (String reason : REASONS) {
            g.round(12.0F, y, w - 24.0F, 24.0F, 8.0F, t.card);
            g.text(reason, 22.0F, y + 8.0F, t.text, 0.75F);
            g.hit(12.0F, y, w - 24.0F, 24.0F, () -> this.send(reason));
            y += 28.0F;
         }

         if (!this.problem.isEmpty()) {
            g.textCentered(g.ellipsize(this.problem, w - 20.0F, 0.65F), w / 2.0F, y + 6.0F, t.red, 0.65F);
         }
      }

      W.nav(g, this.os, w, "Report", "Back");
   }

   private void send(String reason) {
      this.phone.backend.request("feed.report", Json.obj("id", this.post, "comment", this.comment, "reason", reason))
         .whenComplete((reply, error) -> this.phone.clientThread.execute(() -> {
            if (error != null) {
               this.problem = error.getMessage();
            } else {
               this.sent = true;
               this.then.run();
            }
         }));
   }
}
