package dev.globalphone.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import java.util.Random;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Ping pong with a slime ball and two plank paddles. First to seven. */
@Environment(EnvType.CLIENT)
final class PongView extends View {
   private static final float PADDLE = 46.0F;
   private static final float BALL = 12.0F;
   private static final float TOP = 66.0F;
   private static final int WIN = 7;
   private static final Identifier PLANKS = Identifier.fromNamespaceAndPath("minecraft", "textures/block/oak_planks.png");
   private static final Identifier SLIME = GamesView.item("slime_ball");

   private final Random random = new Random();
   /* 0 waiting to start, 1 playing, 2 somebody won. */
   private int state;
   private float mine = 95.0F;
   private float theirs = 95.0F;
   private float bx;
   private float by;
   private float vx;
   private float vy;
   private float serve;
   private int myScore;
   private int theirScore;
   private float mouse = Float.NaN;
   private long last;

   PongView(PhoneOS os) {
      super(os);
   }

   @Override
   public boolean darkStatusBar() {
      return true;
   }

   private void start() {
      this.state = 1;
      this.myScore = 0;
      this.theirScore = 0;
      this.serve(true);
   }

   private void serve(boolean towardsMe) {
      this.bx = 95.0F;
      this.by = 205.0F;
      this.vx = (this.random.nextFloat() - 0.5F) * 90.0F;
      this.vy = towardsMe ? 130.0F : -130.0F;
      this.serve = 0.8F;
   }

   private static boolean down(int key) {
      return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key);
   }

   private void step(float dt, float w, float bottom) {
      // The other side only moves so fast, so a sharp angle gets past it.
      float reach = (92.0F + this.myScore * 6.0F) * dt;
      float aim = this.vy < 0.0F ? this.bx : w / 2.0F;
      this.theirs = clamp(this.theirs + Math.max(-reach, Math.min(reach, aim - this.theirs)), w);
      if (this.serve > 0.0F) {
         this.serve -= dt;
         return;
      }

      float was = this.by;
      this.bx += this.vx * dt;
      this.by += this.vy * dt;
      float half = BALL / 2.0F;
      if (this.bx < half || this.bx > w - half) {
         this.bx = Math.max(half, Math.min(w - half, this.bx));
         this.vx = -this.vx;
      }

      if (this.vy > 0.0F && was + half <= bottom && this.by + half >= bottom) {
         this.bounce(this.mine, bottom - half);
      } else if (this.vy < 0.0F && was - half >= TOP + 9.0F && this.by - half <= TOP + 9.0F) {
         this.bounce(this.theirs, TOP + 9.0F + half);
      }

      if (this.by > bottom + 30.0F) {
         this.point(false);
      } else if (this.by < TOP - 24.0F) {
         this.point(true);
      }
   }

   /* Where it lands on the paddle sets the angle; every return is a little faster. */
   private void bounce(float paddle, float surface) {
      float off = (this.bx - paddle) / (PADDLE / 2.0F + BALL / 2.0F);
      if (Math.abs(off) <= 1.0F) {
         this.by = surface;
         this.vy = -Math.signum(this.vy) * Math.min(300.0F, Math.abs(this.vy) * 1.06F);
         this.vx = off * 170.0F;
      }
   }

   private void point(boolean mineWon) {
      if (mineWon) {
         this.myScore++;
      } else {
         this.theirScore++;
      }

      if (this.myScore == WIN || this.theirScore == WIN) {
         this.state = 2;
         if (mineWon) {
            this.phone.config.pongWins++;
            this.phone.config.save();
         }
      } else {
         this.serve(!mineWon);
      }
   }

   private static float clamp(float x, float w) {
      return Math.max(PADDLE / 2.0F, Math.min(w - PADDLE / 2.0F, x));
   }

   @Override
   public boolean key(int key, int scancode, int mods) {
      if (this.state != 1 && (key == InputConstants.KEY_SPACE || key == InputConstants.KEY_RETURN)) {
         this.start();
         return true;
      }

      return key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT || key == InputConstants.KEY_A || key == InputConstants.KEY_D;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      float bottom = h - 44.0F;
      long now = System.nanoTime();
      float dt = (now - this.last) / 1.0E9F;
      this.last = now;
      if (this.state == 1 && dt < 0.25F && PhoneScreen.isOpen()) {
         dt = Math.min(0.033F, dt);
         // The paddle follows the mouse when it moves, and the keys otherwise.
         float at = g.mouseX();
         if (at != this.mouse && at >= 0.0F && at <= w) {
            this.mine = clamp(at, w);
         }

         this.mouse = at;
         float push = (down(InputConstants.KEY_RIGHT) || down(InputConstants.KEY_D) ? 1.0F : 0.0F)
            - (down(InputConstants.KEY_LEFT) || down(InputConstants.KEY_A) ? 1.0F : 0.0F);
         this.mine = clamp(this.mine + push * 200.0F * dt, w);
         this.step(dt, w, bottom);
      }

      g.rect(0.0F, 0.0F, w, h, 0xFF10261C);
      for (float x = 4.0F; x < w; x += 14.0F) {
         g.rect(x, 204.0F, 8.0F, 1.5F, 0x50FFFFFF);
      }

      g.boldCentered(String.valueOf(this.theirScore), w / 2.0F, 172.0F, 0x90FFFFFF, 2.2F);
      g.boldCentered(String.valueOf(this.myScore), w / 2.0F, 218.0F, -1, 2.2F);
      paddle(g, this.theirs, TOP);
      paddle(g, this.mine, bottom);
      if (this.state == 1) {
         g.tex(SLIME, this.bx - BALL / 2.0F, this.by - BALL / 2.0F, BALL, BALL, 16, 16, -1);
      } else {
         g.round(20.0F, 148.0F, w - 40.0F, 122.0F, 12.0F, 0xF0101216);
         String title = this.state == 0 ? "Ping Pong" : this.myScore == WIN ? "You win" : "You lose";
         g.boldCentered(title, w / 2.0F, 164.0F, -1, 1.4F);
         g.textCentered("Move with the mouse or A D", w / 2.0F, 190.0F, 0xFFB9BCC4, 0.65F);
         g.textCentered("Wins " + this.phone.config.pongWins, w / 2.0F, 206.0F, 0xFFB9BCC4, 0.75F);
         W.pill(g, this.state == 0 ? "Play" : "Play Again", 44.0F, 232.0F, w - 88.0F, 24.0F, Theme.ACCENT, -1, this::start);
      }

      g.hit(0.0F, 24.0F, 34.0F, 26.0F, this.os::back);
      g.glyph(Textures.Glyph.BACK, 12.0F, 32.0F, 10.0F, -1);
   }

   private static void paddle(Gfx g, float x, float y) {
      float piece = PADDLE / 5.0F;
      for (int i = 0; i < 5; i++) {
         g.tex(PLANKS, x - PADDLE / 2.0F + i * piece, y, piece, 9.0F, 16, 16, -1);
      }
   }
}
