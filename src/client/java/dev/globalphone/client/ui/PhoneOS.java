package dev.globalphone.client.ui;

import dev.globalphone.client.Battery;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.BackendClient;
import dev.globalphone.core.Phone;
import dev.globalphone.core.PhoneConfig;
import dev.globalphone.core.TimeFmt;
import dev.globalphone.core.call.CallManager;
import java.util.ArrayDeque;
import java.util.function.IntConsumer;
import java.util.Deque;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.FormattedCharSequence;

@Environment(EnvType.CLIENT)
public final class PhoneOS {
   public static final float SW = 190.0F;
   public static final float SH = 410.0F;
   public static final float STATUS = 24.0F;
   public static final float BEZEL = 7.0F;
   public static final float RADIUS = 30.0F;
   private static final long TRANSITION_MS = 200L;
   private static PhoneOS instance;
   public final Phone phone;
   private final HomeView home;
   private final Deque<View> stack = new ArrayDeque<>();
   private View leaving;
   private boolean leavingBack;
   private long transitionAt;
   private CallView callView;
   private boolean callMinimized;
   private String lastCallId;
   private PhoneOS.Sheet sheet;
   private Dropdown dropdown;
   /** The case the phone is drawn with: an index into PhoneScreen.CASES. */
   static int caseColor;

   public static PhoneOS get(Phone phone) {
      if (instance == null || instance.phone != phone) {
         instance = new PhoneOS(phone);
      }

      return instance;
   }

   private PhoneOS(Phone phone) {
      this.phone = phone;
      this.home = new HomeView(this);
      applyLook(phone.config);
   }

   /** Puts the chosen colours, shapes and clock into use. */
   public static void applyLook(PhoneConfig cfg) {
      caseColor = cfg.caseColor;
      Theme.use(cfg.accent);
      Textures.iconShape = cfg.iconShape;
      TimeFmt.twelveHour = cfg.clock12;
   }

   public Theme theme() {
      return this.phone.config.darkMode ? Theme.DARK : Theme.LIGHT;
   }

   public View top() {
      return (View)(this.stack.isEmpty() ? this.home : this.stack.peek());
   }

   void showDropdown(float rowTop, String[] options, int index, IntConsumer pick) {
      this.dropdown = new Dropdown(rowTop, options, index, pick);
   }

   public void push(View v) {
      this.dropdown = null;
      View from = this.top();
      from.onHide();
      this.stack.push(v);
      this.startTransition(from, false);
      v.onShow();
   }

   public void back() {
      if (this.dropdown != null) {
         this.dropdown = null;
      } else if (this.sheet != null) {
         this.sheet = null;
      } else if (!this.stack.isEmpty()) {
         View from = this.stack.pop();
         from.onHide();
         this.startTransition(from, true);
         this.top().onShow();
      }
   }

   public void home() {
      this.dropdown = null;
      if (this.showingCall()) {
         this.callMinimized = true;
      } else if (!this.stack.isEmpty()) {
         View from = this.stack.peek();
         from.onHide();
         this.stack.clear();
         this.startTransition(from, true);
         this.home.onShow();
      }
   }

   /** The camera already turned one way, for the hidden screenshot runs. */
   public void showCamera(boolean selfie) {
      CameraView camera = new CameraView(this, null);
      camera.selfie(selfie);
      this.push(camera);
   }

   /** The game list, or one game already started, for the hidden screenshot runs. */
   public void showGame(String name) {
      View game = switch (name) {
         case "silverfish" -> new SilverfishView(this);
         case "tnt" -> new SweeperView(this);
         case "forge" -> new ForgeView(this);
         default -> new GamesView(this);
      };
      this.push(game);
      game.key(com.mojang.blaze3d.platform.InputConstants.KEY_SPACE, 0, 0);
   }

   public void openApp(Textures.AppIcon app) {
      this.dropdown = null;
      this.stack.clear();

      View v = (View)(switch (app) {
         case FACETIME -> new FaceTimeView(this);
         case MESSAGES -> new MessagesView(this);
         case CONTACTS -> new ContactsView(this);
         case PHONE -> new RecentsView(this);
         case SETTINGS -> new SettingsView(this);
         case CAMERA -> new CameraView(this, null);
         case MUSIC -> new MusicView(this);
         case CHUNK -> new FeedView(this);
         case GAMES -> new GamesView(this);
      });
      this.push(v);
   }

   private void startTransition(View from, boolean back) {
      if (!this.phone.config.animations) {
         this.leaving = null;
      } else {
         this.leaving = from;
         this.leavingBack = back;
         this.transitionAt = System.currentTimeMillis();
      }
   }

   public boolean showingCall() {
      return this.callView != null && !this.callMinimized && this.phone.calls.phase() != CallManager.Phase.IDLE;
   }

   public void restoreCall() {
      this.callMinimized = false;
   }

   /** Shows the first-time setup over the home screen, once. */
   public void maybeSetup() {
      if (!this.phone.config.setupDone && this.phone.calls.phase() == CallManager.Phase.IDLE && !(this.top() instanceof SetupView)) {
         this.stack.clear();
         this.push(new SetupView(this, 0));
      }
   }

   public void onClosed() {
      this.dropdown = null;
      this.top().onHide();
      this.phone.viewingConversation = null;
   }

   public void onOpened() {
      this.top().onShow();
   }

   public void call(String uuid, boolean video) {
      if (this.phone.calls.inCall()) {
         this.restoreCall();
      } else if (!this.phone.blocks.contains(uuid)) {
         this.withPermissions(video, () -> {
            this.phone.calls.startCall(uuid, video);
            this.callMinimized = false;
         });
      }
   }

   public void acceptCall() {
      this.withPermissions(this.phone.calls.video(), this.phone.calls::accept);
   }

   private void withPermissions(boolean video, Runnable then) {
      PhoneConfig cfg = this.phone.config;
      if (!cfg.microphonePermission) {
         this.sheet = new PhoneOS.Sheet(
            Textures.Glyph.MIC,
            "“Global Phone” Would Like to Access the Microphone",
            "Your voice is only heard during a call, or in a voice message you record and send.",
            "Allow",
            "Don't Allow",
            () -> {
               cfg.microphonePermission = true;
               cfg.save();
               this.withPermissions(video, then);
            },
            null
         );
      } else {
         if (video && cfg.cameraOnForCalls) {
            if (!cfg.gameCapturePermission) {
               this.sheet = new PhoneOS.Sheet(
                  Textures.Glyph.CUBE,
                  "Share Your Minecraft View?",
                  "During video calls, the other player sees what you see in game (without your HUD or chat). You can switch it off at any time.",
                  "Share View",
                  "Not Now",
                  () -> {
                     cfg.gameCapturePermission = true;
                     cfg.save();
                     then.run();
                  },
                  then
               );
               return;
            }
         }

         then.run();
      }
   }

   /** Runs {@code then} once the player has allowed the microphone, asking first if not. */
   void withMicrophone(Runnable then) {
      this.withPermissions(false, then);
   }

   public void showSheet(PhoneOS.Sheet s) {
      this.sheet = s;
   }

   /** The call screen alone, for the phone kept on screen while you play. */
   public void renderDocked(Gfx g) {
      if (this.callView == null) {
         this.callView = new CallView(this);
      }

      this.callMinimized = false;
      this.callView.docked = true;

      try {
         this.callView.render(g, 190.0F, 410.0F);
      } finally {
         this.callView.docked = false;
      }

      this.statusBar(g, 190.0F);
   }

   public void render(Gfx g) {
      CallManager.Phase p = this.phone.calls.phase();
      String id = this.phone.calls.callId();
      if (p == CallManager.Phase.IDLE) {
         this.callView = null;
         this.callMinimized = false;
      } else {
         if (this.callView == null) {
            this.callView = new CallView(this);
         }

         if (p == CallManager.Phase.INCOMING && (id == null || !id.equals(this.lastCallId))) {
            this.callMinimized = false;
         }

         if (p == CallManager.Phase.DIALING && this.lastCallId == null) {
            this.callMinimized = false;
         }

         this.lastCallId = id;
      }

      float w = 190.0F;
      float h = 410.0F;
      if (this.showingCall()) {
         this.callView.render(g, w, h);
      } else {
         long age = System.currentTimeMillis() - this.transitionAt;
         if (this.leaving != null && age < 200L) {
            float k = ease((float)age / 200.0F);
            g.interactive = false;
            View under = this.leavingBack ? this.top() : this.leaving;
            View over = this.leavingBack ? this.leaving : this.top();
            float overX = this.leavingBack ? k * w : (1.0F - k) * w;
            g.translate(-(this.leavingBack ? 1.0F - k : k) * w * 0.3F, 0.0F);
            under.render(g, w, h);
            g.untranslate();
            g.rect(0.0F, 0.0F, w, h, Theme.alpha(-16777216, 0.25F * (1.0F - overX / w)));
            g.translate(overX, 0.0F);
            g.shadow(0.0F, 0.0F, 0.1F, h, 6.0F, 1073741824);
            over.render(g, w, h);
            g.untranslate();
            g.interactive = true;
         } else {
            this.leaving = null;
            // Nothing under an open list can be touched.
            boolean usable = g.interactive;
            g.interactive = usable && this.dropdown == null;
            this.top().render(g, w, h);
            g.interactive = usable;
         }

         if (this.callView != null && this.callMinimized && this.phone.calls.inCall()) {
            float by = 26.0F;
            g.round(8.0F, by, w - 16.0F, 18.0F, 9.0F, -13577896);
            g.boldCentered("Touch to return to call", w / 2.0F, by + 5.0F, -1, 0.75F);
            g.hit(8.0F, by, w - 16.0F, 18.0F, this::restoreCall);
         }
      }

      if (this.showingCall() || this.sheet != null) {
         this.dropdown = null;
      } else if (this.dropdown != null) {
         this.dropdown.render(g, w, h, this);
      }

      if (this.sheet != null) {
         this.sheet.render(g, w, h, this);
      }

      this.statusBar(g, w);
   }

   private void statusBar(Gfx g, float w) {
      boolean light = this.showingCall() || this.sheet != null || this.top().darkStatusBar();
      int c = light ? -1 : -16777216;
      g.bold(TimeFmt.clock(System.currentTimeMillis()), 20.0F, 9.0F, c, 0.8F);
      g.round(w / 2.0F - 26.0F, 6.0F, 52.0F, 14.0F, 7.0F, -16777216);
      if (this.phone.calls.inCall() && !this.showingCall()) {
         g.circle(w / 2.0F + 18.0F, 13.0F, 2.4F, -13577896);
      }
      int q = switch (this.phone.status) {
         case ONLINE -> 4;
         case CONNECTING -> 1;
         default -> 0;
      };
      float sx = w - 56.0F;

      for (int i = 0; i < 4; i++) {
         float bh = 2.5F + i * 1.6F;
         g.rect(sx + i * 3, 13.5F - bh, 2.0F, bh, i < q ? c : Theme.alpha(c, 0.3F));
      }

      if (this.phone.status != BackendClient.Status.ONLINE) {
         g.text("!", sx - 5.0F, 7.0F, -47814, 0.8F);
      }

      int pct = Battery.percent();
      float bx = w - 38.0F;
      float by = 8.0F;
      g.round(bx, by, 19.0F, 9.0F, 2.5F, Theme.alpha(c, 0.4F));
      g.round(bx + 0.8F, by + 0.8F, 17.4F, 7.4F, 2.0F, light ? -16777216 : -1);
      float fill = pct < 0 ? 1.0F : pct / 100.0F;
      int fc = pct >= 0 && pct <= 20 && !Battery.charging() ? -47814 : (pct >= 0 && !Battery.charging() ? c : -13577896);
      g.round(bx + 1.6F, by + 1.6F, 15.8F * fill, 5.8F, 1.5F, fc);
      g.rect(bx + 19.5F, by + 3.0F, 1.2F, 3.0F, Theme.alpha(c, 0.4F));
      if (pct >= 0 && pct < 100) {
         g.textCentered(String.valueOf(pct), bx + 9.5F, by + 2.4F, light ? -16777216 : -1, 0.45F);
      }
   }

   public boolean scroll(double amount) {
      if (this.dropdown != null) {
         this.dropdown.scroll -= (float)amount * 20.0F;
         return true;
      } else if (this.sheet != null) {
         return true;
      } else {
         return this.showingCall() ? this.callView.scroll(amount) : this.top().scroll(amount);
      }
   }

   public boolean key(int key, int scancode, int mods) {
      if (this.sheet != null) {
         return false;
      } else {
         return this.showingCall() ? this.callView.key(key, scancode, mods) : this.top().key(key, scancode, mods);
      }
   }

   public boolean chr(char c, int mods) {
      return this.sheet == null && !this.showingCall() ? this.top().chr(c, mods) : false;
   }

   public void tick() {
      this.top().tick();
   }

   public boolean hasSheet() {
      return this.sheet != null || this.dropdown != null;
   }

   /** The list a row with a down arrow opens. */
   private static final class Dropdown {
      private static final float ROW = 22.0F;
      private final float rowTop;
      private final String[] options;
      private final int index;
      private final IntConsumer pick;
      float scroll;

      Dropdown(float rowTop, String[] options, int index, IntConsumer pick) {
         this.rowTop = rowTop;
         this.options = options;
         this.index = index;
         this.pick = pick;
         // Starts with the chosen one in sight.
         this.scroll = Math.max(0.0F, (index - 3) * ROW);
      }

      void render(Gfx g, float w, float h, PhoneOS os) {
         Theme t = os.theme();
         g.hit(0.0F, 0.0F, w, h, () -> os.dropdown = null);
         float width = w - 50.0F;
         float x = w - width - 14.0F;
         float full = this.options.length * ROW;
         float height = Math.min(full, 6.5F * ROW);
         float y = this.rowTop + 30.0F + height <= h - 20.0F ? this.rowTop + 27.0F : Math.max(30.0F, this.rowTop + 3.0F - height);
         this.scroll = Math.max(0.0F, Math.min(full - height, this.scroll));
         g.shadow(x, y, width, height, 8.0F, 1879048192);
         g.round(x, y, width, height, 8.0F, t.dark ? -13882322 : -1);
         g.pushClip(x, y + 1.0F, width, height - 2.0F);

         for (int i = 0; i < this.options.length; i++) {
            float ry = y + i * ROW - this.scroll;
            int chosen = i;
            if (g.hover(x, ry, width, ROW)) {
               g.rect(x, ry, width, ROW, Theme.alpha(t.text, 0.08F));
            }

            if (i > 0) {
               g.rect(x + 8.0F, ry, width - 8.0F, 0.5F, t.separator);
            }

            if (i == this.index) {
               g.glyph(Textures.Glyph.CHECK, x + 8.0F, ry + 7.0F, 8.0F, Theme.ACCENT);
            }

            g.text(g.ellipsize(this.options[i], width - 30.0F, 0.72F), x + 22.0F, ry + 7.5F, t.text, 0.72F);
            g.hit(x, ry, width, ROW, () -> {
               os.dropdown = null;
               this.pick.accept(chosen);
            });
         }

         g.popClip();
      }
   }

   static float ease(float x) {
      x = Math.max(0.0F, Math.min(1.0F, x));
      return 1.0F - (1.0F - x) * (1.0F - x) * (1.0F - x);
   }

   @Environment(EnvType.CLIENT)
   public static final class Sheet {
      final Textures.Glyph icon;
      final String title;
      final String message;
      final String yes;
      final String no;
      final Runnable onYes;
      final Runnable onNo;

      public Sheet(Textures.Glyph icon, String title, String message, String yes, String no, Runnable onYes, Runnable onNo) {
         this.icon = icon;
         this.title = title;
         this.message = message;
         this.yes = yes;
         this.no = no;
         this.onYes = onYes;
         this.onNo = onNo;
      }

      void render(Gfx g, float w, float h, PhoneOS os) {
         Theme t = os.theme();
         g.rect(0.0F, 0.0F, w, h, -1728053248);
         g.hit(0.0F, 0.0F, w, h, () -> {});
         float bw = w - 40.0F;
         float x = 20.0F;
         List<FormattedCharSequence> titleLines = g.wrap(this.title, bw - 24.0F, 0.85F);
         List<FormattedCharSequence> msgLines = g.wrap(this.message, bw - 24.0F, 0.72F);
         float bh = 44 + titleLines.size() * 11 + msgLines.size() * 9.5F + 36.0F;
         float y = (h - bh) / 2.0F;
         g.round(x, y, bw, bh, 12.0F, t.dark ? -232446681 : -135073033);
         float cy = y + 12.0F;
         if (this.icon != null) {
            g.glyph(this.icon, w / 2.0F - 9.0F, cy, 18.0F, Theme.ACCENT);
            cy += 26.0F;
         }

         for (FormattedCharSequence l : titleLines) {
            g.text(l, w / 2.0F - g.width(l, 0.85F) / 2.0F, cy, t.text, 0.85F);
            g.text(l, w / 2.0F - g.width(l, 0.85F) / 2.0F + 0.3F, cy, t.text, 0.85F);
            cy += 11.0F;
         }

         cy += 3.0F;

         for (FormattedCharSequence l : msgLines) {
            g.text(l, w / 2.0F - g.width(l, 0.72F) / 2.0F, cy, t.text2, 0.72F);
            cy += 9.5F;
         }

         float by = y + bh - 32.0F;
         g.rect(x, by, bw, 0.5F, t.separator);
         // With nothing to decline there is one button, across the whole box.
         if (this.no == null) {
            if (g.hover(x, by, bw, 32.0F)) {
               g.rect(x, by + 0.5F, bw, 31.5F, Theme.alpha(t.text, 0.06F));
            }

            g.boldCentered(this.yes, x + bw / 2.0F, by + 12.0F, Theme.ACCENT, 0.85F);
            g.hit(x, by, bw, 32.0F, () -> {
               os.sheet = null;
               if (this.onYes != null) {
                  this.onYes.run();
               }
            });
            return;
         }

         g.rect(x + bw / 2.0F, by, 0.5F, 32.0F, t.separator);
         boolean hn = g.hover(x, by, bw / 2.0F, 32.0F);
         boolean hy = g.hover(x + bw / 2.0F, by, bw / 2.0F, 32.0F);
         if (hn) {
            g.rect(x, by + 0.5F, bw / 2.0F, 31.5F, Theme.alpha(t.text, 0.06F));
         }

         if (hy) {
            g.rect(x + bw / 2.0F, by + 0.5F, bw / 2.0F, 31.5F, Theme.alpha(t.text, 0.06F));
         }

         g.textCentered(this.no, x + bw / 4.0F, by + 12.0F, Theme.ACCENT, 0.85F);
         g.boldCentered(this.yes, x + bw * 3.0F / 4.0F, by + 12.0F, Theme.ACCENT, 0.85F);
         g.hit(x, by, bw / 2.0F, 32.0F, () -> {
            os.sheet = null;
            if (this.onNo != null) {
               this.onNo.run();
            }
         });
         g.hit(x + bw / 2.0F, by, bw / 2.0F, 32.0F, () -> {
            os.sheet = null;
            if (this.onYes != null) {
               this.onYes.run();
            }
         });
      }
   }
}
