package dev.globalphone.client.ui;

import dev.globalphone.client.Theme;
import com.mojang.blaze3d.platform.InputConstants;
import dev.globalphone.client.Gfx;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.util.Util.OS;

@Environment(EnvType.CLIENT)
public final class TextInput {
   public String placeholder;
   public int maxLength = 2000;
   public boolean multiline;
   public boolean focused;
   public Runnable onSubmit;
   public Runnable onChange;
   private final StringBuilder text = new StringBuilder();
   private int cursor;
   private long lastEdit;

   public TextInput(String placeholder) {
      this.placeholder = placeholder;
   }

   public String get() {
      return this.text.toString();
   }

   public void set(String s) {
      this.text.setLength(0);
      this.text.append(s);
      this.cursor = this.text.length();
      this.changed();
   }

   public boolean isEmpty() {
      return this.text.toString().isBlank();
   }

   public void insert(String s) {
      s = s.replace("\r", "");
      if (!this.multiline) {
         s = s.replace('\n', ' ');
      }

      int room = this.maxLength - this.text.length();
      if (room > 0) {
         if (s.length() > room) {
            s = s.substring(0, room);
         }

         this.text.insert(this.cursor, s);
         this.cursor = this.cursor + s.length();
         this.changed();
      }
   }

   private void changed() {
      this.lastEdit = System.currentTimeMillis();
      if (this.onChange != null) {
         this.onChange.run();
      }
   }

   public boolean chr(char c, int mods) {
      if (!this.focused) {
         return false;
      } else if (c >= ' ' && c != 127) {
         this.insert(String.valueOf(c));
         return true;
      } else {
         return false;
      }
   }

   public boolean key(int key, int mods) {
      if (!this.focused) {
         return false;
      } else {
         boolean ctrl = ctrlDown();
         boolean shift = down(InputConstants.KEY_LSHIFT) || down(InputConstants.KEY_RSHIFT);
         boolean alt = down(InputConstants.KEY_LALT) || down(InputConstants.KEY_RALT);
         boolean plainCtrl = ctrl && !shift && !alt;
         switch (key) {
            case InputConstants.KEY_RETURN:
            case InputConstants.KEY_NUMPADENTER:
               if (this.multiline && shift) {
                  this.insert("\n");
               } else if (this.onSubmit != null) {
                  this.onSubmit.run();
               }

               return true;
            case InputConstants.KEY_BACKSPACE:
               if (this.cursor > 0) {
                  int from = ctrl ? this.wordLeft() : this.cursor - 1;
                  if (!ctrl && from > 0 && Character.isLowSurrogate(this.text.charAt(from)) && Character.isHighSurrogate(this.text.charAt(from - 1))) {
                     from--;
                  }

                  this.text.delete(from, this.cursor);
                  this.cursor = from;
                  this.changed();
               }

               return true;
            case InputConstants.KEY_DELETE:
               if (this.cursor < this.text.length()) {
                  int to = ctrl ? this.wordRight() : this.cursor + 1;
                  if (!ctrl && to < this.text.length() && Character.isLowSurrogate(this.text.charAt(to))) {
                     to++;
                  }

                  this.text.delete(this.cursor, to);
                  this.changed();
               }

               return true;
            case InputConstants.KEY_RIGHT:
               this.cursor = ctrl ? this.wordRight() : Math.min(this.text.length(), this.cursor + 1);
               return true;
            case InputConstants.KEY_LEFT:
               this.cursor = ctrl ? this.wordLeft() : Math.max(0, this.cursor - 1);
               return true;
            case InputConstants.KEY_HOME:
               this.cursor = 0;
               return true;
            case InputConstants.KEY_END:
               this.cursor = this.text.length();
               return true;
            default:
               if (plainCtrl && key == InputConstants.KEY_V) {
                  this.insert(Minecraft.getInstance().keyboardHandler.getClipboard());
                  return true;
               } else if (plainCtrl && key == InputConstants.KEY_C) {
                  Minecraft.getInstance().keyboardHandler.setClipboard(this.get());
                  return true;
               } else if (plainCtrl && key == InputConstants.KEY_A) {
                  this.cursor = this.text.length();
                  return true;
               } else if (plainCtrl && key == InputConstants.KEY_X) {
                  Minecraft.getInstance().keyboardHandler.setClipboard(this.get());
                  this.set("");
                  return true;
               } else {
                  return key != InputConstants.KEY_ESCAPE && key != InputConstants.KEY_TAB;
               }
         }
      }
   }

//? if >=26.3 {
/*   private static final int LEFT_COMMAND = InputConstants.KEY_LGUI;
   private static final int RIGHT_COMMAND = InputConstants.KEY_RGUI;
*///?} else {
   private static final int LEFT_COMMAND = 343;
   private static final int RIGHT_COMMAND = 347;
//?}

   private static boolean down(int key) {
      return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key);
   }

   private static boolean ctrlDown() {
      return Util.getPlatform() == OS.OSX ? down(LEFT_COMMAND) || down(RIGHT_COMMAND) : down(InputConstants.KEY_LCONTROL) || down(InputConstants.KEY_RCONTROL);
   }

   private int wordLeft() {
      int i = this.cursor;

      while (i > 0 && this.text.charAt(i - 1) == ' ') {
         i--;
      }

      while (i > 0 && this.text.charAt(i - 1) != ' ') {
         i--;
      }

      return i;
   }

   private int wordRight() {
      int i = this.cursor;

      while (i < this.text.length() && this.text.charAt(i) == ' ') {
         i++;
      }

      while (i < this.text.length() && this.text.charAt(i) != ' ') {
         i++;
      }

      return i;
   }

   public float render(Gfx g, float x, float y, float w, float size, int color, int placeholderColor, int maxLines) {
      float lh = 9.0F * size + 2.0F;
      boolean blink = this.focused && (System.currentTimeMillis() - this.lastEdit) % 1000L < 550L;
      if (this.text.isEmpty()) {
         g.text(this.placeholder, x, y, placeholderColor, size);
         if (blink) {
            g.rect(x, y - 1.0F, 0.8F, 9.0F * size + 1.0F, Theme.ACCENT);
         }

         return lh;
      } else if (!this.multiline) {
         String s = this.text.toString();
         String before = s.substring(0, this.cursor);
         float cx = g.width(before, size);
         float shift = Math.max(0.0F, cx - w + 4.0F);
         g.pushClip(x, y - 2.0F, w, lh + 2.0F);
         g.text(s, x - shift, y, color, size);
         if (blink) {
            g.rect(x - shift + cx, y - 1.0F, 0.8F, 9.0F * size + 1.0F, Theme.ACCENT);
         }

         g.popClip();
         return lh;
      } else {
         String s = this.text.toString();
         List<FormattedCharSequence> lines = g.wrap(s, w, size);
         int first = Math.max(0, lines.size() - maxLines);
         int shown = lines.size() - first;

         for (int i = first; i < lines.size(); i++) {
            g.text(lines.get(i), x, y + (i - first) * lh, color, size);
         }

         if (blink) {
            List<FormattedCharSequence> pre = g.wrap(s.substring(0, this.cursor) + "\u200b", w, size);
            int line = pre.size() - 1 - first;
            if (line >= 0 && line < shown) {
               float cx = g.width(pre.get(pre.size() - 1), size);
               g.rect(x + Math.min(w, cx), y + line * lh - 1.0F, 0.8F, 9.0F * size + 1.0F, Theme.ACCENT);
            }
         }

         return shown * lh;
      }
   }

   public int lineCount(Gfx g, float w, float size, int maxLines) {
      return this.text.isEmpty() ? 1 : Math.min(maxLines, g.wrap(this.text.toString(), w, size).size());
   }
}
