package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.core.BackendClient;
import dev.globalphone.core.TimeFmt;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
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
      boolean dark = this.phone.config.darkMode;
      g.tex(Textures.wallpaper(this.phone.config.wallpaper, dark), 0.0F, 0.0F, w, h, 270, 540, -1);
      if (!dark) {
         g.rect(0.0F, 0.0F, w, h, 402653184);
      }

      long now = System.currentTimeMillis();
      g.textCentered(TimeFmt.longDate(now), w / 2.0F, 40.0F, -419430401, 0.8F);
      g.boldCentered(TimeFmt.clock(now), w / 2.0F, 52.0F, -1, 3.4F);
      float cy = 100.0F;
      // While not connected the card says why, on as many lines as that takes.
      String problem = this.phone.status == BackendClient.Status.CONNECTING && this.phone.me != null ? null : this.phone.statusMessage();
      String sub = problem != null ? problem : (this.phone.me != null ? "Your River friends" : "");
      List<FormattedCharSequence> lines = g.wrap(sub, w - 50.0F, 0.7F);
      float ch = 31.0F + Math.max(1, Math.min(5, lines.size())) * 8.5F;
      g.round(14.0F, cy, w - 28.0F, ch, 14.0F, 1090519039);
      g.round(14.0F, cy, w - 28.0F, ch, 14.0F, 637534208);

      String state = this.phone.statusTitle();
      int dot = this.phone.status == BackendClient.Status.ONLINE ? -13577896 : (this.phone.status == BackendClient.Status.CONNECTING ? -24822 : -47814);
      g.circle(26.0F, cy + 13.0F, 3.0F, dot);
      g.bold("Global Phone · " + state, 33.0F, cy + 9.0F, -1, 0.75F);
      for (int i = 0; i < Math.min(5, lines.size()); i++) {
         g.text(lines.get(i), 24.0F, cy + 23.0F + i * 8.5F, -637534209, 0.7F);
      }

      g.hit(14.0F, cy, w - 28.0F, ch, () -> this.os.push(new SettingsView.GeneralPage(this.os)));
      Textures.AppIcon[] grid = new Textures.AppIcon[]{
         Textures.AppIcon.FACETIME, Textures.AppIcon.MESSAGES, Textures.AppIcon.CONTACTS, Textures.AppIcon.SETTINGS
      };
      String[] labels = new String[]{"Video", "Messages", "Contacts", "Settings"};
      float size = 34.0F;
      float gap = (w - 4.0F * size) / 5.0F;

      for (int i = 0; i < grid.length; i++) {
         float x = gap + i * (size + gap);
         float y = 158.0F;
         this.appIcon(g, grid[i], labels[i], x, y, size, true);
      }

      this.appIcon(g, Textures.AppIcon.CAMERA, "Camera", gap, 210.0F, size, true);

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

   private void appIcon(Gfx g, Textures.AppIcon app, String label, float x, float y, float size, boolean showLabel) {
      boolean hov = g.hover(x, y, size, size);
      g.shadow(x + 2.0F, y + 3.0F, size - 4.0F, size - 4.0F, 4.0F, 805306368);
      g.tex(Textures.app(app), x, y, size, size, 128, 128, hov ? -2236963 : -1);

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
