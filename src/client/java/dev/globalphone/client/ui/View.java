package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.core.Phone;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public abstract class View {
   protected final PhoneOS os;
   protected final Phone phone;
   protected float scrollY;
   protected float contentHeight;
   protected float viewportHeight;

   protected View(PhoneOS os) {
      this.os = os;
      this.phone = os.phone;
   }

   public abstract void render(Gfx var1, float var2, float var3);

   public boolean darkStatusBar() {
      return this.os.theme().dark;
   }

   public boolean scroll(double amount) {
      if (this.contentHeight <= this.viewportHeight) {
         return false;
      } else {
         this.scrollY = (float)Math.max(0.0, Math.min((double)(this.contentHeight - this.viewportHeight), this.scrollY - amount * 24.0));
         return true;
      }
   }

   public boolean key(int key, int scancode, int mods) {
      return false;
   }

   public boolean chr(char c, int mods) {
      return false;
   }

   /** Whether dragging looks around and the movement keys still walk. */
   public boolean freeLook() {
      return false;
   }

   public void onShow() {
   }

   public void onHide() {
   }

   public void tick() {
   }

   protected void clampScroll() {
      this.scrollY = Math.max(0.0F, Math.min(Math.max(0.0F, this.contentHeight - this.viewportHeight), this.scrollY));
   }
}
