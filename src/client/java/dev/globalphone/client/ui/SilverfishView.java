package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import java.util.ArrayDeque;
import java.util.Random;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;

/** A silverfish that grows with every apple. The walls and its own tail stop it. */
@Environment(EnvType.CLIENT)
final class SilverfishView extends GameView {
   private static final int COLS = 12;
   private static final int ROWS = 16;
   private static final float TOP = 58.0F;
   private static final Identifier APPLE = GamesView.item("apple");
   private static final Identifier GOLDEN = GamesView.item("golden_apple");

   private final Random random = new Random();
   /* Cells as row * COLS + column, the head first. */
   private final ArrayDeque<Integer> body = new ArrayDeque<>();
   private final ArrayDeque<Integer> turns = new ArrayDeque<>();
   /* 0 waiting, 1 playing, 2 over. */
   private int state;
   private int heading = RIGHT;
   private int food;
   private boolean golden;
   private int growing;
   private int score;
   private float wait;
   private long last;

   SilverfishView(PhoneOS os) {
      super(os);
   }

   private void start() {
      this.body.clear();
      this.turns.clear();
      for (int i = 0; i < 3; i++) {
         this.body.addLast(8 * COLS + 4 - i);
      }

      this.heading = RIGHT;
      this.score = 0;
      this.growing = 0;
      this.wait = 0.4F;
      this.state = 1;
      this.place();
   }

   private void place() {
      int cell;
      do {
         cell = this.random.nextInt(COLS * ROWS);
      } while (this.body.contains(cell));

      this.food = cell;
      this.golden = this.score > 4 && this.random.nextInt(6) == 0;
   }

   private void turn(int direction) {
      int from = this.turns.isEmpty() ? this.heading : this.turns.peekLast();
      // Never straight back into itself, and no more than two turns ahead.
      if (direction != from && (direction + 2) % 4 != from && this.turns.size() < 2) {
         this.turns.addLast(direction);
      }
   }

   private void step() {
      if (!this.turns.isEmpty()) {
         this.heading = this.turns.pollFirst();
      }

      int head = this.body.peekFirst();
      int x = head % COLS + (this.heading == RIGHT ? 1 : this.heading == LEFT ? -1 : 0);
      int y = head / COLS + (this.heading == DOWN ? 1 : this.heading == UP ? -1 : 0);
      int next = y * COLS + x;
      if (this.growing > 0) {
         this.growing--;
      } else {
         this.body.pollLast();
      }

      if (x < 0 || y < 0 || x >= COLS || y >= ROWS || this.body.contains(next)) {
         this.state = 2;
         if (this.score > this.phone.config.silverfishBest) {
            this.phone.config.silverfishBest = this.score;
            this.phone.config.save();
         }

         return;
      }

      this.body.addFirst(next);
      if (next == this.food) {
         int worth = this.golden ? 3 : 1;
         this.score += worth;
         this.growing += worth;
         this.place();
      }
   }

   @Override
   public boolean key(int key, int scancode, int mods) {
      if (this.state != 1 && confirm(key)) {
         this.start();
         return true;
      }

      int direction = direction(key);
      if (direction >= 0 && this.state == 1) {
         this.turn(direction);
      }

      return direction >= 0;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      long now = System.nanoTime();
      float dt = (now - this.last) / 1.0E9F;
      this.last = now;
      if (this.state == 1 && dt < 0.25F && PhoneScreen.isOpen()) {
         this.wait -= dt;
         if (this.wait <= 0.0F) {
            // Quicker the longer it gets.
            this.wait += Math.max(0.075F, 0.19F - this.score * 0.003F);
            this.step();
         }
      }

      g.rect(0.0F, 0.0F, w, h, 0xFF14181C);
      float cell = (w - 16.0F) / COLS;
      float left = 8.0F;
      for (int row = 0; row < ROWS; row++) {
         for (int col = 0; col < COLS; col++) {
            g.rect(left + col * cell, TOP + row * cell, cell, cell, (row + col) % 2 == 0 ? 0xFF262B31 : 0xFF2A3036);
         }
      }

      if (this.state != 0) {
         g.tex(this.golden ? GOLDEN : APPLE, left + this.food % COLS * cell, TOP + this.food / COLS * cell, cell, cell, 16, 16, -1);
         this.drawBody(g, left, cell);
      }

      this.top(g, w, "Silverfish", "Score " + this.score);
      if (this.state == 1) {
         pad(g, w / 2.0F, h - 46.0F, this::turn);
      } else {
         this.card(g, w, 140.0F, this.state == 0 ? "Silverfish" : "Ouch", "Arrows or WASD. Eat the apples",
            "Best " + this.phone.config.silverfishBest, this.state == 0 ? "Play" : "Play Again", this::start);
      }
   }

   private void drawBody(Gfx g, float left, float cell) {
      int i = 0;
      int length = this.body.size();
      for (int at : this.body) {
         float x = left + at % COLS * cell;
         float y = TOP + at / COLS * cell;
         float in = i == 0 ? 0.5F : 1.0F + 1.8F * i / length;
         g.round(x + in, y + in, cell - in * 2.0F, cell - in * 2.0F, 3.0F, i == 0 ? 0xFFB9C0C6 : i % 2 == 0 ? 0xFF8E979F : 0xFF79828B);
         if (i == 0) {
            float ex = this.heading == LEFT ? 3.0F : this.heading == RIGHT ? cell - 5.0F : cell / 2.0F - 4.0F;
            float ey = this.heading == UP ? 3.0F : this.heading == DOWN ? cell - 5.0F : cell / 2.0F - 4.0F;
            boolean across = this.heading == UP || this.heading == DOWN;
            g.rect(x + ex, y + ey, 2.0F, 2.0F, 0xFF15181B);
            g.rect(x + ex + (across ? 6.0F : 0.0F), y + ey + (across ? 0.0F : 6.0F), 2.0F, 2.0F, 0xFF15181B);
         }

         i++;
      }
   }
}
