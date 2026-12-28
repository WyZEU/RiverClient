package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import java.util.Random;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;

/** Slide the ores; two of a kind smelt into the next one up. */
@Environment(EnvType.CLIENT)
final class ForgeView extends GameView {
   private static final float TOP = 62.0F;
   private static final String[] ORES = {
      "coal", "copper_ingot", "iron_ingot", "gold_ingot", "redstone", "lapis_lazuli",
      "emerald", "diamond", "netherite_scrap", "netherite_ingot", "nether_star"
   };
   private static final String[] NAMES = {
      "Coal", "Copper", "Iron", "Gold", "Redstone", "Lapis", "Emerald", "Diamond", "Scrap", "Netherite", "Star"
   };
   private static final int[] TILES = {
      0xFF3A3A40, 0xFF8A5438, 0xFF77808A, 0xFF9A7A1E, 0xFF8C2A2A, 0xFF2C4A8C,
      0xFF1E7A48, 0xFF1F7C86, 0xFF5A4038, 0xFF3E3440, 0xFF6A5AA0
   };

   private final Random random = new Random();
   private final Identifier[] icons = new Identifier[ORES.length];
   /* 0 empty, otherwise the ore's place in the list plus one. */
   private final int[] grid = new int[16];
   /* 0 waiting, 1 playing, 2 stuck. */
   private int state;
   private int score;
   private int highest;

   ForgeView(PhoneOS os) {
      super(os);
      for (int i = 0; i < ORES.length; i++) {
         this.icons[i] = GamesView.item(ORES[i]);
      }
   }

   private void start() {
      for (int i = 0; i < 16; i++) {
         this.grid[i] = 0;
      }

      this.score = 0;
      this.highest = 1;
      this.state = 1;
      this.drop();
      this.drop();
   }

   private void drop() {
      int empty = 0;
      for (int value : this.grid) {
         empty += value == 0 ? 1 : 0;
      }

      if (empty == 0) {
         return;
      }

      int pick = this.random.nextInt(empty);
      for (int i = 0; i < 16; i++) {
         if (this.grid[i] == 0 && pick-- == 0) {
            this.grid[i] = this.random.nextInt(10) == 0 ? 2 : 1;
            return;
         }
      }
   }

   /* The square at a step along a line, counted from the edge the tiles slide towards. */
   private static int cell(int direction, int line, int step) {
      if (direction == LEFT) {
         return line * 4 + step;
      } else if (direction == RIGHT) {
         return line * 4 + 3 - step;
      } else {
         return direction == UP ? step * 4 + line : (3 - step) * 4 + line;
      }
   }

   private void slide(int direction) {
      if (this.state != 1) {
         return;
      }

      boolean moved = false;
      for (int line = 0; line < 4; line++) {
         int[] out = new int[4];
         int n = 0;
         boolean merged = false;
         for (int step = 0; step < 4; step++) {
            int value = this.grid[cell(direction, line, step)];
            if (value == 0) {
               continue;
            }

            if (n > 0 && out[n - 1] == value && !merged && value < ORES.length) {
               out[n - 1] = value + 1;
               this.score += 1 << value + 1;
               this.highest = Math.max(this.highest, value + 1);
               merged = true;
            } else {
               out[n++] = value;
               merged = false;
            }
         }

         for (int step = 0; step < 4; step++) {
            int at = cell(direction, line, step);
            moved |= this.grid[at] != out[step];
            this.grid[at] = out[step];
         }
      }

      if (moved) {
         this.drop();
         if (!this.anyMove()) {
            this.state = 2;
         }

         if (this.score > this.phone.config.forgeBest) {
            this.phone.config.forgeBest = this.score;
            this.phone.config.save();
         }
      }
   }

   private boolean anyMove() {
      for (int i = 0; i < 16; i++) {
         if (this.grid[i] == 0 || i % 4 < 3 && this.grid[i] == this.grid[i + 1] || i < 12 && this.grid[i] == this.grid[i + 4]) {
            return true;
         }
      }

      return false;
   }

   @Override
   public boolean key(int key, int scancode, int mods) {
      if (this.state != 1 && confirm(key)) {
         this.start();
         return true;
      }

      int direction = direction(key);
      if (direction >= 0) {
         this.slide(direction);
      }

      return direction >= 0;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      g.rect(0.0F, 0.0F, w, h, 0xFF14181C);
      float cell = (w - 20.0F) / 4.0F;
      g.round(6.0F, TOP - 4.0F, w - 12.0F, cell * 4.0F + 8.0F, 8.0F, 0xFF22262C);
      for (int i = 0; i < 16; i++) {
         float x = 10.0F + i % 4 * cell;
         float y = TOP + i / 4 * cell;
         int value = this.grid[i];
         g.round(x + 1.5F, y + 1.5F, cell - 3.0F, cell - 3.0F, 5.0F, value == 0 ? 0xFF2D3239 : TILES[value - 1]);
         if (value > 0) {
            float icon = cell * 0.56F;
            g.tex(this.icons[value - 1], x + (cell - icon) / 2.0F, y + 5.0F, icon, icon, 16, 16, -1);
            g.textCentered(NAMES[value - 1], x + cell / 2.0F, y + cell - 11.0F, -1, 0.52F);
         }
      }

      this.top(g, w, "Ore Forge", "Score " + this.score);
      float below = TOP + cell * 4.0F;
      if (this.state == 1) {
         g.textCentered("Best find: " + NAMES[this.highest - 1], w / 2.0F, below + 14.0F, 0xFFB9BCC4, 0.7F);
         pad(g, w / 2.0F, h - 46.0F, this::slide);
      } else {
         this.card(g, w, this.state == 0 ? 130.0F : below + 8.0F, this.state == 0 ? "Ore Forge" : "No moves left",
            "Two of a kind make the next", "Best " + this.phone.config.forgeBest, this.state == 0 ? "Play" : "Play Again", this::start);
      }
   }
}
