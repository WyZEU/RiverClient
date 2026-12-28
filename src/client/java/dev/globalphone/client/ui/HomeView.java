package dev.globalphone.client.ui;

import dev.globalphone.client.CoverArt;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.client.Wallpapers;
import dev.globalphone.core.BackendClient;
import dev.globalphone.core.PhoneConfig;
import dev.globalphone.core.TimeFmt;
import dev.wyz.clientcore.phone.PhoneMusic;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.util.FormattedCharSequence;

@Environment(EnvType.CLIENT)
final class HomeView extends View {
   HomeView(PhoneOS os) {
      super(os);
   }

   @Override
   public boolean darkStatusBar() {
      return true;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      PhoneConfig cfg = this.phone.config;
      Wallpapers.draw(g, this.phone, cfg.darkMode, 0.0F, 0.0F, w, h);
      if (!cfg.darkMode) {
         g.rect(0.0F, 0.0F, w, h, 402653184);
      }

      long now = System.currentTimeMillis();
      if (cfg.clockStyle == 0) {
         g.textCentered(TimeFmt.longDate(now), w / 2.0F, 40.0F, -419430401, 0.8F);
         g.boldCentered(TimeFmt.clock(now), w / 2.0F, 52.0F, -1, 3.4F);
      } else if (cfg.clockStyle == 1) {
         g.bold(TimeFmt.clock(now), 14.0F, 42.0F, -1, 1.9F);
         g.text(TimeFmt.longDate(now), 14.0F, 64.0F, -419430401, 0.7F);
      }

      // Not connected: the card says why. Otherwise it is whatever the player picked.
      String problem = this.phone.status == BackendClient.Status.CONNECTING && this.phone.me != null ? null : this.phone.statusMessage();
      if (problem != null) {
         this.statusCard(g, w, problem);
      } else if (cfg.homeWidget != 2) {
         PhoneMusic.Song song = cfg.homeWidget == 0 ? PhoneMusic.song() : null;
         if (song != null) {
            this.musicCard(g, w, song);
         } else {
            this.worldCard(g, w);
         }
      }

      Textures.AppIcon[] grid = new Textures.AppIcon[]{
         Textures.AppIcon.FACETIME, Textures.AppIcon.MESSAGES, Textures.AppIcon.CONTACTS, Textures.AppIcon.SETTINGS,
         Textures.AppIcon.CAMERA, Textures.AppIcon.MUSIC, Textures.AppIcon.CHUNK, Textures.AppIcon.GAMES
      };
      String[] labels = new String[]{"Video", "Messages", "Contacts", "Settings", "Camera", "Music", "Chunk", "Games"};
      float size = 34.0F;
      float gap = (w - 4.0F * size) / 5.0F;

      for (int i = 0; i < grid.length; i++) {
         this.appIcon(g, grid[i], labels[i], gap + i % 4 * (size + gap), 158.0F + i / 4 * 52.0F, size, cfg.appNames);
      }

      float dh = 56.0F;
      float dy = h - dh - 14.0F;
      g.round(8.0F, dy, w - 16.0F, dh, 22.0F, 1207959551);
      g.round(8.0F, dy, w - 16.0F, dh, 22.0F, 520093696);
      Textures.AppIcon[] dock = new Textures.AppIcon[]{Textures.AppIcon.PHONE, Textures.AppIcon.MESSAGES, Textures.AppIcon.FACETIME, Textures.AppIcon.CONTACTS};
      float dgap = (w - 16.0F - 4.0F * size) / 5.0F;

      for (int i = 0; i < dock.length; i++) {
         this.appIcon(g, dock[i], null, 8.0F + dgap + i * (size + dgap), dy + 11.0F, size, false);
      }
   }

   private static void card(Gfx g, float w, float ch) {
      g.round(14.0F, 98.0F, w - 28.0F, ch, 14.0F, 0x66000000);
      g.round(14.0F, 98.0F, w - 28.0F, ch, 14.0F, 0x1EFFFFFF);
   }

   private void statusCard(Gfx g, float w, String problem) {
      List<FormattedCharSequence> lines = g.wrap(problem, w - 50.0F, 0.7F);
      float ch = 31.0F + Math.max(1, Math.min(5, lines.size())) * 8.5F;
      card(g, w, ch);
      g.circle(26.0F, 111.0F, 3.0F, this.phone.status == BackendClient.Status.CONNECTING ? -24822 : -47814);
      g.bold("Global Phone · " + this.phone.statusTitle(), 33.0F, 107.0F, -1, 0.75F);
      for (int i = 0; i < Math.min(5, lines.size()); i++) {
         g.text(lines.get(i), 24.0F, 121.0F + i * 8.5F, -637534209, 0.7F);
      }

      g.hit(14.0F, 98.0F, w - 28.0F, ch, () -> this.os.push(new SettingsView.GeneralPage(this.os)));
   }

   private void musicCard(Gfx g, float w, PhoneMusic.Song song) {
      card(g, w, 50.0F);
      g.hit(14.0F, 98.0F, w - 28.0F, 50.0F, () -> this.os.openApp(Textures.AppIcon.MUSIC));
      CoverArt.draw(g, song.artFile, 20.0F, 104.0F, 38.0F, 7.0F, 0xFF15191E);
      float tw = w - 66.0F - 40.0F;
      g.bold(g.ellipsize(song.title, tw, 0.75F), 64.0F, 106.0F, -1, 0.75F);
      g.text(g.ellipsize(song.artist, tw, 0.65F), 64.0F, 117.0F, -1711276033, 0.65F);
      PhoneMusic.Words words = PhoneMusic.words(song);
      if (words.index >= 0 && words.index < words.lines.size()) {
         String line = words.lines.get(words.index).getText();
         g.text(g.ellipsize(line, w - 66.0F - 20.0F, 0.7F), 64.0F, 133.0F, Theme.mix(Theme.ACCENT, -1, 0.4F), 0.7F);
      }

      if (song.canControl) {
         float cx = w - 30.0F;
         g.circle(cx, 115.0F, 10.0F, 0x33FFFFFF);
         g.glyph(song.playing ? Textures.Glyph.PAUSE : Textures.Glyph.PLAY, cx - 4.5F, 110.5F, 9.0F, -1);
         g.hit(cx - 11.0F, 104.0F, 22.0F, 22.0F, () -> PhoneMusic.control("playpause"));
      }
   }

   /** Where and when you are in the world, so you need not close the phone to check. */
   private void worldCard(Gfx g, float w) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) {
         return;
      }

//? if >=26.1 {
/*      long ticks = mc.level.getOverworldClockTime();
*///?} else {
      long ticks = mc.level.getDayTime();
//?}
      long inDay = Math.floorMod(ticks, 24000L);
      // Tick 0 is six in the morning.
      long minutes = Math.floorMod(inDay * 60L / 1000L + 360L, 1440L);
      boolean night = inDay >= 13000L && inDay < 23000L;
      long left = Math.floorMod((night ? 23000L : 13000L) - inDay, 24000L) / 20L;
      card(g, w, 50.0F);
      g.bold("Day " + (ticks / 24000L + 1L), 24.0F, 106.0F, -1, 0.75F);
      g.textRight(String.format("%d:%02d", minutes / 60L, minutes % 60L), w - 24.0F, 106.0F, -1, 0.75F);
      g.text(mc.player.getBlockX() + "  " + mc.player.getBlockY() + "  " + mc.player.getBlockZ(), 24.0F, 119.0F, -1711276033, 0.7F);
      g.text(String.format(night ? "Sunrise in %d:%02d" : "Night in %d:%02d", left / 60L, left % 60L), 24.0F, 133.0F,
         Theme.mix(Theme.ACCENT, -1, 0.4F), 0.7F);
   }

   private void appIcon(Gfx g, Textures.AppIcon app, String label, float x, float y, float size, boolean showLabel) {
      boolean hov = g.hover(x, y, size, size);
      g.shadow(x + 2.0F, y + 3.0F, size - 4.0F, size - 4.0F, 4.0F, 805306368);
      g.tex(Textures.app(app), x, y, size, size, 128, 128, hov ? -2236963 : -1);
      // These two wear one of the game's own items on their tile.
      String item = app == Textures.AppIcon.CHUNK ? "spyglass" : app == Textures.AppIcon.GAMES ? "slime_ball" : null;
      if (item != null) {
         g.tex(GamesView.item(item), x + size * 0.12F, y + size * 0.12F, size * 0.76F, size * 0.76F, 16, 16, hov ? -2236963 : -1);
      }

      int badge = switch (app) {
         case MESSAGES -> this.phone.totalUnread();
         case PHONE -> this.phone.missedCalls;
         default -> 0;
      };
      W.badge(g, x + size - 2.0F, y + 2.0F, badge);
      if (showLabel && label != null) {
         g.textCentered(label, x + size / 2.0F, y + size + 4.0F, -1, 0.65F);
      }

      g.hit(x, y, size, size, () -> this.os.openApp(app));
   }
}
