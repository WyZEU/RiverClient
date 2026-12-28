package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;

/** The games on the phone. */
@Environment(EnvType.CLIENT)
final class GamesView extends View {
   GamesView(PhoneOS os) {
      super(os);
   }

   static Identifier item(String name) {
      return Identifier.fromNamespaceAndPath("minecraft", "textures/item/" + name + ".png");
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.grouped);
      int best = this.phone.config.sweeperBest;
      this.card(g, w, 62.0F, item("slime_ball"), "Ping Pong", "Wins " + this.phone.config.pongWins,
         () -> this.os.push(new PongView(this.os)));
      this.card(g, w, 116.0F, item("apple"), "Silverfish", "Best " + this.phone.config.silverfishBest,
         () -> this.os.push(new SilverfishView(this.os)));
      this.card(g, w, 170.0F, item("gunpowder"), "TNT Field", best == 0 ? "No best time yet" : "Best " + best + "s",
         () -> this.os.push(new SweeperView(this.os)));
      this.card(g, w, 224.0F, item("diamond"), "Ore Forge", "Best " + this.phone.config.forgeBest,
         () -> this.os.push(new ForgeView(this.os)));
      W.nav(g, this.os, w, "Games", "Back");
   }

   private void card(Gfx g, float w, float y, Identifier icon, String title, String note, Runnable open) {
      Theme t = g.t;
      g.round(12.0F, y, w - 24.0F, 46.0F, 10.0F, t.card);
      g.tex(icon, 22.0F, y + 9.0F, 28.0F, 28.0F, 16, 16, -1);
      g.bold(title, 60.0F, y + 12.0F, t.text, 0.9F);
      g.text(note, 60.0F, y + 27.0F, t.text2, 0.7F);
      g.glyph(Textures.Glyph.PLAY, w - 30.0F, y + 18.0F, 10.0F, Theme.ACCENT);
      g.hit(12.0F, y, w - 24.0F, 46.0F, open);
   }
}
