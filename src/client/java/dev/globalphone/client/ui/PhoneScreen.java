package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.GlobalPhoneClient;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Phone;
import dev.globalphone.core.call.CallManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.9 {
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.network.chat.Component;

@Environment(EnvType.CLIENT)
public final class PhoneScreen extends Screen {
   private static final float PW = 204.0F;
   private static final float PH = 424.0F;
   private static final long OPEN_MS = 260L;
   private static final long CLOSE_MS = 200L;
   public static final String[] CASE_NAMES = new String[]{"Graphite", "Snow", "River", "Plum", "Moss", "Copper", "Rose"};
   public static final int[] CASES = new int[]{-12828859, -1513240, -14129946, -9424766, -11637694, -4758468, -1402206};
   private final PhoneOS os;
   private final Gfx g = new Gfx();
   private final long openedAt = System.currentTimeMillis();
   private long closingAt;
   private float phoneX;
   private float phoneY;
   private float scale;

   public PhoneScreen(Phone phone) {
      super(Component.translatable("screen.globalphone.phone"));
      this.os = PhoneOS.get(phone);
      Gfx.forgetText();
      this.os.onOpened();
   }

   public static boolean isOpen() {
      Screen screen = Minecraft.getInstance().screen;
      return screen instanceof PhoneScreen || screen instanceof TheaterScreen;
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
   }

   private float progress() {
      long now = System.currentTimeMillis();
      boolean anim = this.os.phone.config.animations;
      if (this.closingAt > 0L) {
         return anim ? 1.0F - PhoneOS.ease((float)(now - this.closingAt) / 200.0F) : 0.0F;
      } else {
         return anim ? PhoneOS.ease((float)(now - this.openedAt) / 260.0F) : 1.0F;
      }
   }

   @Override
   public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
      float p = this.progress();
      if (this.closingAt > 0L && p <= 0.0F) {
         super.onClose();
      } else {
         float fit = Math.min(this.height * 0.94F / 424.0F, this.width * 0.9F / 204.0F);
         this.scale = Math.min(fit, fit * this.os.phone.config.uiScale);
         this.phoneX = (this.width - 204.0F * this.scale) / 2.0F;
         this.phoneY = (this.height - 424.0F * this.scale) / 2.0F + (1.0F - p) * (this.height * 0.75F);
         ctx.fill(0, 0, this.width, this.height, Theme.alpha(-16777216, 0.3F * p));
         float sx = this.phoneX + 7.0F * this.scale;
         float sy = this.phoneY + 7.0F * this.scale;
         this.g.begin(ctx, sx, sy, this.scale, mouseX, mouseY, this.os.theme());
         this.g.interactive = this.closingAt == 0L;

         try {
            shell(this.g, () -> this.os.render(this.g), true);
            boolean darkContent = this.os.showingCall() || this.os.top().darkStatusBar();
            float hx = 61.0F;
            float hy = 403.0F;
            this.g.round(hx, hy, 68.0F, 2.8F, 1.4F, darkContent ? -419430401 : -436207616);
            this.g.hit(hx - 10.0F, hy - 6.0F, 88.0F, 13.0F, this.os::home);
            this.drawCloseButton(this.g);
         } finally {
            this.g.end();
         }
      }
   }

   /** During a call the phone stays on the right of the screen while you play. It takes no input. */
   public static void renderDocked(GuiGraphics ctx, Phone phone, Gfx g) {
      PhoneOS os = PhoneOS.get(phone);
      float scale = ctx.guiHeight() * 0.58F / 424.0F * phone.config.uiScale;
      float x = ctx.guiWidth() - 204.0F * scale;
      float y = ctx.guiHeight() - 428.0F * scale;
      g.begin(ctx, x + 7.0F * scale, y + 7.0F * scale, scale, -1.0, -1.0, os.theme());
      g.interactive = false;

      try {
         shell(g, () -> os.renderDocked(g), true);
         g.round(61.0F, 403.0F, 68.0F, 2.8F, 1.4F, -419430401);
      } finally {
         g.end();
      }
   }

   /** The phone alone, for the picture shown on the phone held in hand. */
   public static void renderHeld(GuiGraphics ctx, Phone phone, Gfx g, float originX, float originY, float scale) {
      PhoneOS os = PhoneOS.get(phone);
      g.begin(ctx, originX + 7.0F * scale, originY + 7.0F * scale, scale, -1.0, -1.0, os.theme());
      g.interactive = false;

      try {
         shell(g, () -> {
            if (phone.calls.phase() == CallManager.Phase.IDLE) {
               os.render(g);
            } else {
               os.renderDocked(g);
            }
         }, false);
         g.round(61.0F, 403.0F, 68.0F, 2.8F, 1.4F, -419430401);
      } finally {
         g.end();
      }
   }

   private static void shell(Gfx g, Runnable content, boolean shadow) {
      drawBody(g, shadow);
      g.pushClip(0.0F, 0.0F, 190.0F, 410.0F);
      g.roundClip(190.0F, 410.0F, 29.0F);
      content.run();
      g.endRoundClip();
      g.popClip();
      g.screenRim(190.0F, 410.0F, 29.0F);
   }

   private static void drawBody(Gfx g, boolean shadow) {
      float b = 7.0F;
      float w = 190.0F + 2.0F * b;
      float h = 410.0F + 2.0F * b;
      float r = 36.0F;
      if (shadow) {
         g.shadow(-b + 4.0F, -b + 8.0F, w - 8.0F, h - 8.0F, 14.0F, 1426063360);
      }

      int chosen = PhoneOS.caseColor;
      int frame = CASES[chosen];
      // Graphite is the bare phone; a colour is a case around it, a little thicker.
      boolean bare = chosen == 0;
      int metal = bare ? -11907758 : Theme.mix(frame, -16777216, 0.18F);
      g.round(-b - 1.6F, 70.0F, 4.0F, 18.0F, 1.5F, metal);
      g.round(-b - 1.6F, 100.0F, 4.0F, 30.0F, 1.5F, metal);
      g.round(-b - 1.6F, 136.0F, 4.0F, 30.0F, 1.5F, metal);
      g.round(w - b - 2.4F, 110.0F, 4.0F, 44.0F, 1.5F, metal);
      g.round(-b, -b, w, h, r, bare ? -13947599 : Theme.mix(frame, -16777216, 0.22F));
      g.round(-b + 0.8F, -b + 0.8F, w - 1.6F, h - 1.6F, r - 0.8F, bare ? -12828859 : frame);
      float lip = bare ? 2.0F : 4.0F;
      g.round(-b + lip, -b + lip, w - 2.0F * lip, h - 2.0F * lip, r - lip, -15921648);
      g.round(-b + lip + 1.0F, -b + lip + 1.0F, w - 2.0F * lip - 2.0F, h - 2.0F * lip - 2.0F, r - lip - 1.0F, -16448250);
      g.round(0.0F, 0.0F, 190.0F, 410.0F, 29.0F, g.t.bg);
   }

   private void drawCloseButton(Gfx g) {
      float cx = 213.0F;
      float cy = 8.0F;
      boolean hov = g.hover(cx - 9.0F, cy - 9.0F, 18.0F, 18.0F);
      g.circle(cx, cy, 9.0F, hov ? -419430401 : -1275068417);
      g.glyph(Textures.Glyph.CLOSE, cx - 5.0F, cy - 5.0F, 10.0F, -14935010);
      g.hit(cx - 9.0F, cy - 9.0F, 18.0F, 18.0F, this::onClose);
      g.textCentered("Esc", cx, cy + 12.0F, -1275068417, 0.6F);
   }

   @Override
   public void onClose() {
      if (this.closingAt == 0L) {
         this.closingAt = System.currentTimeMillis();
      }

      if (!this.os.phone.config.animations) {
         super.onClose();
      }
   }

   @Override
   public void onFilesDrop(java.util.List<java.nio.file.Path> paths) {
      for (java.nio.file.Path path : paths) {
         if (dev.globalphone.client.Wallpapers.isPicture(path)) {
            dev.globalphone.client.Wallpapers.set(this.os.phone, path);
            break;
         }
      }
   }

//? if >=26.3 {
/*   // 26.3 only sends typed characters while text input is switched on.
   @Override
   public void added() {
      super.added();
      this.minecraft.onTextInputFocusChange(this, true);
   }

*///?}
   @Override
   public void removed() {
//? if >=26.3 {
/*      this.minecraft.onTextInputFocusChange(this, false);
*///?}
      this.os.onClosed();
   }

   @Override
//? if >=1.21.9 {
   public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
      int button = click.button();
//?} else {
/*   public boolean mouseClicked(double mouseX, double mouseY, int button) {
*///?}
      if (this.closingAt > 0L) {
         return true;
      } else if (button != 3 && button != 4) {
//? if >=1.21.9 {
         this.g.click(click.x(), click.y(), button);
//?} else {
/*         this.g.click(mouseX, mouseY, button);
*///?}
         return true;
      } else {
         this.os.back();
         return true;
      }
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
      return this.os.scroll(vertical);
   }

   // The screen takes the keyboard, so movement keys are handed on to the game.
   private boolean walk(java.util.function.Predicate<net.minecraft.client.KeyMapping> pressed, boolean down) {
      net.minecraft.client.Options options = this.minecraft.options;
      boolean used = false;

      for (net.minecraft.client.KeyMapping key : new net.minecraft.client.KeyMapping[]{
         options.keyUp, options.keyDown, options.keyLeft, options.keyRight, options.keyJump, options.keyShift, options.keySprint}) {
         if (pressed.test(key)) {
            key.setDown(down);
            used = true;
         }
      }

      return used;
   }

   private boolean look(double dx, double dy) {
      if (this.closingAt > 0L || !this.os.top().freeLook() || this.minecraft.player == null) {
         return false;
      }

      // Window pixels, as the mouse moves the view when no screen is open.
      double scale = this.minecraft.getWindow().getGuiScale();
      this.minecraft.player.turn(dx * scale, dy * scale);
      return true;
   }

   @Override
//? if >=1.21.9 {
   public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
      return this.look(dx, dy) || super.mouseDragged(click, dx, dy);
   }

   @Override
   public boolean keyReleased(KeyEvent input) {
      this.walk(key -> key.matches(input), false);
      return super.keyReleased(input);
   }
//?} else {
/*   public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
      return this.look(dx, dy) || super.mouseDragged(mouseX, mouseY, button, dx, dy);
   }

   @Override
   public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
      this.walk(key -> key.matches(keyCode, scanCode), false);
      return super.keyReleased(keyCode, scanCode, modifiers);
   }
*///?}

   @Override
//? if >=1.21.9 {
   public boolean keyPressed(KeyEvent input) {
      int keyCode = input.key();
      int scanCode = input.scancode();
      int modifiers = input.modifiers();
//?} else {
/*   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
*///?}
      if (keyCode == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
         if (this.os.hasSheet()) {
            this.os.back();
         } else {
            this.onClose();
         }

         return true;
      } else if (this.os.top().freeLook() && this.walk(
//? if >=1.21.9 {
         key -> key.matches(input),
//?} else {
/*         key -> key.matches(keyCode, scanCode),
*///?}
         true)) {
         return true;
      } else if (this.os.key(keyCode, scanCode, modifiers)) {
         return true;
      } else if (keyCode == dev.wyz.clientcore.phone.RiverPhone.openKey()) {
         this.onClose();
         return true;
      } else {
//? if >=1.21.9 {
         return super.keyPressed(input);
//?} else {
/*         return super.keyPressed(keyCode, scanCode, modifiers);
*///?}
      }
   }

   @Override
//? if >=1.21.9 {
   public boolean charTyped(CharacterEvent input) {
      boolean used = false;

      for (char c : Character.toChars(input.codepoint())) {
         used |= this.os.chr(c, input.modifiers());
      }

      return used || super.charTyped(input);
   }
//?} else {
/*   public boolean charTyped(char typed, int modifiers) {
      return this.os.chr(typed, modifiers) || super.charTyped(typed, modifiers);
   }
*///?}

   @Override
   public void tick() {
      this.os.tick();
   }
}
