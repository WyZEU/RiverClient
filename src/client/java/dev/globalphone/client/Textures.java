package dev.globalphone.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.MultipleGradientPaint.CycleMethod;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.geom.Ellipse2D.Double;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public final class Textures {
   public static final int WALLPAPERS = 6;
   public static final String[] WALLPAPER_NAMES = new String[]{"Aurora", "Sunset", "Ocean", "Forest", "Graphite", "Nether"};
   private static final Map<String, Identifier> cache = new HashMap<>();
   /** 0 rounded, 1 circle, 2 square: set from the phone's settings. */
   public static int iconShape;

   private Textures() {
   }

   public static Identifier glyph(Textures.Glyph g) {
      return get("glyph_" + g.name().toLowerCase(), 64, 64, gr -> drawGlyph(gr, g), true);
   }

   public static Identifier app(Textures.AppIcon a) {
      int corner = iconShape == 1 ? 128 : iconShape == 2 ? 14 : 58;
      return get("app_" + a.name().toLowerCase() + "_" + corner, 128, 128, gr -> drawApp(gr, a, corner), false);
   }

   /** The phone in another player's hand: a lit screen, never anything of theirs or yours. */
   static Identifier prop() {
      return get("prop", 128, 256, gr -> {
         gr.setColor(new Color(0x101014));
         gr.fill(new java.awt.geom.RoundRectangle2D.Double(0.0, 0.0, 128.0, 256.0, 44.0, 44.0));
         gr.setPaint(new GradientPaint(0.0F, 0.0F, new Color(0x5B8CFF), 128.0F, 256.0F, new Color(0x1B2A5B)));
         gr.fill(new java.awt.geom.RoundRectangle2D.Double(6.0, 6.0, 116.0, 244.0, 34.0, 34.0));
         gr.setColor(new Color(0x101014));
         gr.fill(new java.awt.geom.RoundRectangle2D.Double(44.0, 12.0, 40.0, 12.0, 12.0, 12.0));
      }, false);
   }

   public static Identifier circle() {
      return get("circle", 128, 128, gr -> {
         gr.setColor(Color.WHITE);
         gr.fill(new Double(0.0, 0.0, 128.0, 128.0));
      }, true);
   }

   public static Identifier circleMask() {
      return get("circle_mask", 128, 128, gr -> {
         Area a = new Area(new java.awt.geom.Rectangle2D.Double(0.0, 0.0, 128.0, 128.0));
         a.subtract(new Area(new Double(0.0, 0.0, 128.0, 128.0)));
         gr.setColor(Color.WHITE);
         gr.fill(a);
      }, true);
   }

   public static Identifier rim() {
      return get("rim", 128, 128, gr -> {
         double inner = 128.0 * 28.5 / 31.5;
         Area a = new Area(new Double(0.0, 0.0, 128.0, 128.0));
         a.subtract(new Area(new Double((128.0 - inner) / 2.0, (128.0 - inner) / 2.0, inner, inner)));
         gr.setColor(Color.WHITE);
         gr.fill(a);
      }, true);
   }

   public static Identifier shadow() {
      return get(
         "shadow",
         64,
         64,
         gr -> {
            RadialGradientPaint p = new RadialGradientPaint(
               new java.awt.geom.Point2D.Double(32.0, 32.0),
               32.0F,
               new float[]{0.0F, 0.55F, 1.0F},
               new Color[]{new Color(255, 255, 255, 255), new Color(255, 255, 255, 120), new Color(255, 255, 255, 0)}
            );
            gr.setPaint(p);
            gr.fillRect(0, 0, 64, 64);
         },
         true
      );
   }

   public static Identifier wallpaper(int index, boolean dark) {
      int i = Math.floorMod(index, 6);
      return get("wall_" + i + (dark ? "_d" : "_l"), 270, 540, gr -> drawWallpaper(gr, i, dark), false);
   }

   private static Identifier get(String name, int w, int h, Consumer<Graphics2D> painter, boolean whiteRgb) {
      Identifier id = cache.get(name);
      if (id != null) {
         return id;
      } else {
         id = Identifier.fromNamespaceAndPath("globalphone", "gen/" + name);
         BufferedImage img = new BufferedImage(w, h, 2);
         Graphics2D g = img.createGraphics();
         g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
         g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
         g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

         try {
            painter.accept(g);
         } finally {
            g.dispose();
         }

         NativeImage ni = new NativeImage(w, h, false);

         for (int tex = 0; tex < h; tex++) {
            for (int x = 0; x < w; x++) {
               int argb = img.getRGB(x, tex);
               int a = argb >>> 24;
               int r = argb >> 16 & 0xFF;
               int gr = argb >> 8 & 0xFF;
               int b = argb & 0xFF;
               if (whiteRgb) {
                  b = 255;
                  gr = 255;
                  r = 255;
               }

               ni.setPixelABGR(x, tex, a << 24 | b << 16 | gr << 8 | r);
            }
         }

         LinearTexture tex = new LinearTexture("globalphone_" + name, ni);
         Minecraft.getInstance().getTextureManager().register(id, tex);
         cache.put(name, id);
         return id;
      }
   }

   private static BasicStroke stroke(float w) {
      return new BasicStroke(w, 1, 1);
   }

   static Shape handset(double cx, double cy, double size, double rotDeg) {
      GeneralPath p = new GeneralPath();
      double s = size / 48.0;
      p.moveTo(10.0F, 6.0F);
      p.curveTo(13.0F, 4.0F, 17.0F, 5.0F, 18.0F, 9.0F);
      p.lineTo(20.0F, 16.0F);
      p.curveTo(21.0F, 19.0F, 19.0F, 21.0F, 17.0F, 22.0F);
      p.curveTo(18.0F, 28.0F, 22.0F, 31.0F, 26.0F, 32.0F);
      p.curveTo(27.0F, 30.0F, 29.0F, 28.0F, 32.0F, 29.0F);
      p.lineTo(39.0F, 31.0F);
      p.curveTo(43.0F, 32.0F, 44.0F, 36.0F, 42.0F, 39.0F);
      p.lineTo(40.0F, 42.0F);
      p.curveTo(37.0F, 45.0F, 32.0F, 45.0F, 27.0F, 43.0F);
      p.curveTo(17.0F, 39.0F, 9.0F, 31.0F, 5.0F, 21.0F);
      p.curveTo(3.0F, 16.0F, 3.0F, 11.0F, 6.0F, 8.0F);
      p.closePath();
      AffineTransform at = new AffineTransform();
      at.translate(cx, cy);
      at.rotate(Math.toRadians(rotDeg));
      at.scale(s, s);
      at.translate(-24.0, -24.0);
      return at.createTransformedShape(p);
   }

   private static void drawGlyph(Graphics2D g, Textures.Glyph glyph) {
      g.setColor(Color.WHITE);
      switch (glyph) {
         case PHONE:
            g.fill(handset(32.0, 32.0, 46.0, 0.0));
            break;
         case VIDEO:
            g.fill(new java.awt.geom.RoundRectangle2D.Double(6.0, 18.0, 36.0, 28.0, 10.0, 10.0));
            Path2D tri = new java.awt.geom.Path2D.Double();
            tri.moveTo(44.0, 28.0);
            tri.lineTo(58.0, 19.0);
            tri.lineTo(58.0, 45.0);
            tri.lineTo(44.0, 36.0);
            tri.closePath();
            g.fill(tri);
            break;
         case MIC:
         case MIC_OFF:
            g.fill(new java.awt.geom.RoundRectangle2D.Double(23.0, 6.0, 18.0, 32.0, 18.0, 18.0));
            g.setStroke(stroke(4.5F));
            g.draw(new java.awt.geom.Arc2D.Double(14.0, 18.0, 36.0, 30.0, 180.0, 180.0, 0));
            g.draw(new java.awt.geom.Line2D.Double(32.0, 48.0, 32.0, 57.0));
            g.draw(new java.awt.geom.Line2D.Double(24.0, 57.0, 40.0, 57.0));
            if (glyph == Textures.Glyph.MIC_OFF) {
               slash(g);
            }
            break;
         case VIDEO_OFF:
            drawGlyph(g, Textures.Glyph.VIDEO);
            slash(g);
            break;
         case SPEAKER: {
            Path2D p = new java.awt.geom.Path2D.Double();
            p.moveTo(8.0, 24.0);
            p.lineTo(18.0, 24.0);
            p.lineTo(30.0, 12.0);
            p.lineTo(30.0, 52.0);
            p.lineTo(18.0, 40.0);
            p.lineTo(8.0, 40.0);
            p.closePath();
            g.fill(p);
            g.setStroke(stroke(4.5F));
            g.draw(new java.awt.geom.Arc2D.Double(26.0, 20.0, 16.0, 24.0, -50.0, 100.0, 0));
            g.draw(new java.awt.geom.Arc2D.Double(26.0, 12.0, 28.0, 40.0, -50.0, 100.0, 0));
            break;
         }
         case PERSON:
            g.fill(new Double(20.0, 8.0, 24.0, 24.0));
            g.fill(new java.awt.geom.Arc2D.Double(8.0, 34.0, 48.0, 44.0, 0.0, 180.0, 1));
            break;
         case PLUS:
         case MINUS:
            g.setStroke(stroke(6.0F));
            g.draw(new java.awt.geom.Line2D.Double(14.0, 32.0, 50.0, 32.0));
            if (glyph == Textures.Glyph.PLUS) {
               g.draw(new java.awt.geom.Line2D.Double(32.0, 14.0, 32.0, 50.0));
            }
            break;
         case SEARCH:
            g.setStroke(stroke(5.5F));
            g.draw(new Double(10.0, 10.0, 30.0, 30.0));
            g.draw(new java.awt.geom.Line2D.Double(37.0, 37.0, 54.0, 54.0));
            break;
         case BACK: {
            g.setStroke(stroke(6.0F));
            Path2D p = new java.awt.geom.Path2D.Double();
            p.moveTo(40.0, 10.0);
            p.lineTo(20.0, 32.0);
            p.lineTo(40.0, 54.0);
            g.draw(p);
            break;
         }
         case CHEVRON: {
            g.setStroke(stroke(5.0F));
            Path2D p = new java.awt.geom.Path2D.Double();
            p.moveTo(24.0, 14.0);
            p.lineTo(42.0, 32.0);
            p.lineTo(24.0, 50.0);
            g.draw(p);
            break;
         }
         case BUBBLE:
            g.fill(new Double(4.0, 8.0, 56.0, 42.0));
            Path2D tail = new java.awt.geom.Path2D.Double();
            tail.moveTo(12.0, 40.0);
            tail.lineTo(6.0, 58.0);
            tail.lineTo(26.0, 46.0);
            tail.closePath();
            g.fill(tail);
            break;
         case GEAR:
            Area gear = new Area(new Double(14.0, 14.0, 36.0, 36.0));

            for (int i = 0; i < 8; i++) {
               AffineTransform at = AffineTransform.getRotateInstance((Math.PI / 4) * i, 32.0, 32.0);
               gear.add(new Area(at.createTransformedShape(new java.awt.geom.RoundRectangle2D.Double(27.0, 4.0, 10.0, 16.0, 4.0, 4.0))));
            }

            gear.subtract(new Area(new Double(24.0, 24.0, 16.0, 16.0)));
            g.fill(gear);
            break;
         case INFO:
            g.setStroke(stroke(4.5F));
            g.draw(new Double(6.0, 6.0, 52.0, 52.0));
            g.fill(new Double(28.5, 15.0, 7.0, 7.0));
            g.fill(new java.awt.geom.RoundRectangle2D.Double(29.0, 26.0, 6.0, 22.0, 4.0, 4.0));
            break;
         case CLOSE:
            g.setStroke(stroke(6.0F));
            g.draw(new java.awt.geom.Line2D.Double(16.0, 16.0, 48.0, 48.0));
            g.draw(new java.awt.geom.Line2D.Double(48.0, 16.0, 16.0, 48.0));
            break;
         case CHECK: {
            g.setStroke(stroke(6.0F));
            Path2D p = new java.awt.geom.Path2D.Double();
            p.moveTo(12.0, 34.0);
            p.lineTo(26.0, 48.0);
            p.lineTo(52.0, 18.0);
            g.draw(p);
            break;
         }
         case BLOCK:
            g.setStroke(stroke(5.5F));
            g.draw(new Double(8.0, 8.0, 48.0, 48.0));
            g.draw(new java.awt.geom.Line2D.Double(16.0, 48.0, 48.0, 16.0));
            break;
         case SEND: {
            g.fill(new Double(2.0, 2.0, 60.0, 60.0));
            g.setComposite(AlphaComposite.Clear);
            g.setStroke(stroke(6.0F));
            g.draw(new java.awt.geom.Line2D.Double(32.0, 48.0, 32.0, 18.0));
            Path2D p = new java.awt.geom.Path2D.Double();
            p.moveTo(20.0, 29.0);
            p.lineTo(32.0, 17.0);
            p.lineTo(44.0, 29.0);
            g.draw(p);
            break;
         }
         case SMILE:
            g.setStroke(stroke(4.5F));
            g.draw(new Double(6.0, 6.0, 52.0, 52.0));
            g.fill(new Double(21.0, 22.0, 6.0, 8.0));
            g.fill(new Double(37.0, 22.0, 6.0, 8.0));
            g.draw(new java.awt.geom.Arc2D.Double(19.0, 24.0, 26.0, 22.0, 200.0, 140.0, 0));
            break;
         case DOWN: {
            g.setStroke(stroke(6.0F));
            Path2D p = new java.awt.geom.Path2D.Double();
            p.moveTo(12.0, 24.0);
            p.lineTo(32.0, 42.0);
            p.lineTo(52.0, 24.0);
            g.draw(p);
            break;
         }
         case FLIP:
            // Two arrows going round: turn the camera the other way.
            g.setStroke(new java.awt.BasicStroke(6.0F, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            g.drawArc(14, 14, 36, 36, 25, 135);
            g.drawArc(14, 14, 36, 36, 205, 135);
            Path2D head = new java.awt.geom.Path2D.Double();
            head.moveTo(5.0, 26.0);
            head.lineTo(25.0, 26.0);
            head.lineTo(15.0, 39.0);
            head.closePath();
            head.moveTo(39.0, 38.0);
            head.lineTo(59.0, 38.0);
            head.lineTo(49.0, 25.0);
            head.closePath();
            g.fill(head);
            break;
         case CUBE:
            Path2D top = new java.awt.geom.Path2D.Double();
            top.moveTo(32.0, 6.0);
            top.lineTo(56.0, 18.0);
            top.lineTo(32.0, 30.0);
            top.lineTo(8.0, 18.0);
            top.closePath();
            g.fill(top);
            g.setColor(new Color(255, 255, 255, 200));
            Path2D left = new java.awt.geom.Path2D.Double();
            left.moveTo(8.0, 22.0);
            left.lineTo(30.0, 33.0);
            left.lineTo(30.0, 58.0);
            left.lineTo(8.0, 46.0);
            left.closePath();
            g.fill(left);
            g.setColor(new Color(255, 255, 255, 150));
            Path2D right = new java.awt.geom.Path2D.Double();
            right.moveTo(56.0, 22.0);
            right.lineTo(34.0, 33.0);
            right.lineTo(34.0, 58.0);
            right.lineTo(56.0, 46.0);
            right.closePath();
            g.fill(right);
            break;
         case REPLY: {
            g.setStroke(stroke(5.0F));
            Path2D p = new java.awt.geom.Path2D.Double();
            p.moveTo(26.0, 12.0);
            p.lineTo(10.0, 28.0);
            p.lineTo(26.0, 44.0);
            g.draw(p);
            Path2D c = new java.awt.geom.Path2D.Double();
            c.moveTo(12.0, 28.0);
            c.curveTo(36.0, 28.0, 52.0, 30.0, 54.0, 52.0);
            g.draw(c);
            break;
         }
         case CAMERA: {
            Area body = new Area(new java.awt.geom.RoundRectangle2D.Double(6.0, 18.0, 52.0, 36.0, 10.0, 10.0));
            body.add(new Area(new java.awt.geom.RoundRectangle2D.Double(22.0, 10.0, 20.0, 14.0, 6.0, 6.0)));
            body.subtract(new Area(new Double(21.0, 25.0, 22.0, 22.0)));
            g.fill(body);
            g.fill(new Double(26.0, 30.0, 12.0, 12.0));
            break;
         }
         case PLAY: {
            Path2D play = new java.awt.geom.Path2D.Double();
            play.moveTo(18.0, 10.0);
            play.lineTo(54.0, 32.0);
            play.lineTo(18.0, 54.0);
            play.closePath();
            g.fill(play);
            break;
         }
         case STOP:
            g.fill(new java.awt.geom.RoundRectangle2D.Double(14.0, 14.0, 36.0, 36.0, 8.0, 8.0));
            break;
         case PIN: {
            Area pin = new Area(new Double(14.0, 6.0, 36.0, 36.0));
            Path2D point = new java.awt.geom.Path2D.Double();
            point.moveTo(17.0, 32.0);
            point.lineTo(32.0, 60.0);
            point.lineTo(47.0, 32.0);
            point.closePath();
            pin.add(new Area(point));
            pin.subtract(new Area(new Double(25.0, 17.0, 14.0, 14.0)));
            g.fill(pin);
            break;
         }
         case PAUSE:
            g.fill(new java.awt.geom.RoundRectangle2D.Double(16.0, 10.0, 11.0, 44.0, 6.0, 6.0));
            g.fill(new java.awt.geom.RoundRectangle2D.Double(37.0, 10.0, 11.0, 44.0, 6.0, 6.0));
            break;
         case NEXT:
         case PREVIOUS: {
            boolean back = glyph == Textures.Glyph.PREVIOUS;
            Path2D arrow = new java.awt.geom.Path2D.Double();
            arrow.moveTo(back ? 54.0 : 10.0, 12.0);
            arrow.lineTo(back ? 20.0 : 44.0, 32.0);
            arrow.lineTo(back ? 54.0 : 10.0, 52.0);
            arrow.closePath();
            g.fill(arrow);
            g.fill(new java.awt.geom.RoundRectangle2D.Double(back ? 10.0 : 46.0, 12.0, 8.0, 40.0, 4.0, 4.0));
            break;
         }
         case EXPAND:
         case SHRINK: {
            g.setStroke(stroke(5.5F));
            boolean in = glyph == Textures.Glyph.SHRINK;
            for (int corner = 0; corner < 4; corner++) {
               double sx = corner % 2 == 0 ? -1 : 1;
               double sy = corner < 2 ? -1 : 1;
               double tipX = 32 + sx * (in ? 8 : 23);
               double tipY = 32 + sy * (in ? 8 : 23);
               double arm = in ? 13 : -13;
               Path2D bend = new java.awt.geom.Path2D.Double();
               bend.moveTo(tipX + sx * arm, tipY);
               bend.lineTo(tipX, tipY);
               bend.lineTo(tipX, tipY + sy * arm);
               g.draw(bend);
            }
            break;
         }
         case NOTE:
            g.fill(new Double(10.0, 40.0, 22.0, 17.0));
            g.fillRect(26, 8, 6, 41);
            g.fill(new java.awt.geom.RoundRectangle2D.Double(26.0, 8.0, 26.0, 12.0, 6.0, 6.0));
            break;
         case HEART:
         case HEART_LINE: {
            Path2D heart = new java.awt.geom.Path2D.Double();
            heart.moveTo(32.0, 55.0);
            heart.curveTo(10.0, 40.0, 6.0, 30.0, 8.0, 22.0);
            heart.curveTo(11.0, 8.0, 27.0, 8.0, 32.0, 20.0);
            heart.curveTo(37.0, 8.0, 53.0, 8.0, 56.0, 22.0);
            heart.curveTo(58.0, 30.0, 54.0, 40.0, 32.0, 55.0);
            heart.closePath();
            if (glyph == Textures.Glyph.HEART) {
               g.fill(heart);
            } else {
               g.setStroke(stroke(5.0F));
               g.draw(heart);
            }
            break;
         }
         case FLAG:
            g.fill(new java.awt.geom.RoundRectangle2D.Double(12.0, 8.0, 6.0, 50.0, 4.0, 4.0));
            g.fill(new java.awt.geom.RoundRectangle2D.Double(16.0, 10.0, 38.0, 26.0, 6.0, 6.0));
            break;
         case SIGNAL:
            for (int i = 0; i < 4; i++) {
               g.fill(new java.awt.geom.RoundRectangle2D.Double(6 + i * 14, 46 - i * 12, 10.0, 12 + i * 12, 3.0, 3.0));
            }
      }
   }

   private static void slash(Graphics2D g) {
      g.setComposite(AlphaComposite.Clear);
      g.setStroke(stroke(10.0F));
      g.draw(new java.awt.geom.Line2D.Double(8.0, 8.0, 56.0, 56.0));
      g.setComposite(AlphaComposite.SrcOver);
      g.setStroke(stroke(5.0F));
      g.draw(new java.awt.geom.Line2D.Double(8.0, 8.0, 56.0, 56.0));
   }

   private static void drawApp(Graphics2D g, Textures.AppIcon a, int corner) {
      RoundRectangle2D shape = new java.awt.geom.RoundRectangle2D.Double(0.0, 0.0, 128.0, 128.0, corner, corner);
      Color top;
      Color bottom;
      switch (a) {
         case FACETIME:
         case MESSAGES:
         case PHONE:
            top = new Color(6284143);
            bottom = new Color(1947967);
            break;
         case CAMERA:
            top = new Color(0x8E8E93);
            bottom = new Color(0x48484C);
            break;
         case CONTACTS:
            top = new Color(14474720);
            bottom = new Color(11119537);
            break;
         case MUSIC:
            top = new Color(0x2EC4B6);
            bottom = new Color(0x0B5E8E);
            break;
         case CHUNK:
            top = new Color(0x464A5A);
            bottom = new Color(0x232632);
            break;
         case GAMES:
            top = new Color(0xF2A33A);
            bottom = new Color(0xC4621B);
            break;
         default:
            top = new Color(10396330);
            bottom = new Color(6119528);
      }

      g.setPaint(new GradientPaint(0.0F, 0.0F, top, 0.0F, 128.0F, bottom));
      g.fill(shape);
      g.setClip(shape);
      g.setColor(Color.WHITE);
      switch (a) {
         case FACETIME:
            g.fill(new java.awt.geom.RoundRectangle2D.Double(22.0, 40.0, 56.0, 48.0, 16.0, 16.0));
            Path2D tri = new java.awt.geom.Path2D.Double();
            tri.moveTo(82.0, 56.0);
            tri.lineTo(106.0, 40.0);
            tri.lineTo(106.0, 88.0);
            tri.lineTo(82.0, 72.0);
            tri.closePath();
            g.fill(tri);
            break;
         case MESSAGES:
            g.fill(new Double(16.0, 22.0, 96.0, 76.0));
            Path2D tail = new java.awt.geom.Path2D.Double();
            tail.moveTo(30.0, 80.0);
            tail.curveTo(28.0, 96.0, 22.0, 104.0, 14.0, 108.0);
            tail.curveTo(32.0, 108.0, 44.0, 100.0, 50.0, 92.0);
            tail.closePath();
            g.fill(tail);
            break;
         case CONTACTS:
            g.setColor(new Color(9343127));
            g.fill(new Double(42.0, 22.0, 44.0, 44.0));
            g.fill(new java.awt.geom.Arc2D.Double(20.0, 72.0, 88.0, 90.0, 0.0, 180.0, 1));
            g.setColor(new Color(16739166));
            g.fillRect(0, 0, 10, 128);
            break;
         case PHONE:
            g.fill(handset(64.0, 64.0, 84.0, 0.0));
            break;
         case CAMERA: {
            Area body = new Area(new java.awt.geom.RoundRectangle2D.Double(16.0, 40.0, 96.0, 64.0, 18.0, 18.0));
            body.add(new Area(new java.awt.geom.RoundRectangle2D.Double(44.0, 26.0, 40.0, 24.0, 10.0, 10.0)));
            g.fill(body);
            g.setColor(new Color(0x3A3A3E));
            g.fill(new Double(44.0, 52.0, 40.0, 40.0));
            g.setColor(new Color(0x9ED0FF));
            g.fill(new Double(54.0, 62.0, 20.0, 20.0));
            break;
         }
         case MUSIC:
            g.fill(new Double(28.0, 76.0, 32.0, 26.0));
            g.fill(new Double(72.0, 66.0, 32.0, 26.0));
            g.fillRect(52, 34, 9, 56);
            g.fillRect(96, 24, 9, 56);
            Path2D beam = new java.awt.geom.Path2D.Double();
            beam.moveTo(52.0, 34.0);
            beam.lineTo(105.0, 22.0);
            beam.lineTo(105.0, 40.0);
            beam.lineTo(52.0, 52.0);
            beam.closePath();
            g.fill(beam);
            break;
         case SETTINGS:
            g.setColor(new Color(3816513));
            g.fill(new Double(14.0, 14.0, 100.0, 100.0));
            Area gear = new Area(new Double(30.0, 30.0, 68.0, 68.0));

            for (int i = 0; i < 12; i++) {
               AffineTransform at = AffineTransform.getRotateInstance((Math.PI / 6) * i, 64.0, 64.0);
               gear.add(new Area(at.createTransformedShape(new java.awt.geom.RoundRectangle2D.Double(58.0, 18.0, 12.0, 18.0, 4.0, 4.0))));
            }

            gear.subtract(new Area(new Double(46.0, 46.0, 36.0, 36.0)));
            g.setColor(new Color(14211548));
            g.fill(gear);
            g.setColor(new Color(7238008));
            g.fill(new Double(54.0, 54.0, 20.0, 20.0));
      }

      g.setPaint(new GradientPaint(0.0F, 0.0F, new Color(255, 255, 255, 46), 0.0F, 64.0F, new Color(255, 255, 255, 0)));
      g.fillRect(0, 0, 128, 64);
   }

   private static void blob(Graphics2D g, double x, double y, double r, Color c) {
      RadialGradientPaint p = new RadialGradientPaint(
         new java.awt.geom.Point2D.Double(x, y),
         (float)r,
         new float[]{0.0F, 1.0F},
         new Color[]{c, new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)},
         CycleMethod.NO_CYCLE
      );
      g.setPaint(p);
      g.fill(new Double(x - r, y - r, 2.0 * r, 2.0 * r));
   }

   private static void drawWallpaper(Graphics2D g, int i, boolean dark) {
      Color[][] palettes = new Color[][]{
         {new Color(725030), new Color(1780331), new Color(2282406), new Color(8141549)},
         {new Color(1706782), new Color(8003389), new Color(16747069), new Color(16762977)},
         {new Color(135711), new Color(671074), new Color(2003199), new Color(4774907)},
         {new Color(463884), new Color(1592619), new Color(5036388), new Color(12118406)},
         {new Color(855568), new Color(2763825), new Color(7041664), new Color(10265519)},
         {new Color(1442822), new Color(5967374), new Color(16726832), new Color(16752394)}
      };
      Color[] p = palettes[i];
      Color bg1 = dark ? p[0] : lighten(p[3], 0.75F);
      Color bg2 = dark ? p[1] : lighten(p[2], 0.55F);
      g.setPaint(new GradientPaint(0.0F, 0.0F, bg1, 270.0F, 540.0F, bg2));
      g.fillRect(0, 0, 270, 540);
      int alpha = dark ? 170 : 150;
      blob(g, 60.0, 120.0, 190.0, withAlpha(p[2], alpha));
      blob(g, 230.0, 330.0, 210.0, withAlpha(p[3], alpha - 30));
      blob(g, 90.0, 470.0, 170.0, withAlpha(p[1], alpha));
      if (dark) {
         g.setPaint(new GradientPaint(0.0F, 300.0F, new Color(0, 0, 0, 0), 0.0F, 540.0F, new Color(0, 0, 0, 110)));
         g.fillRect(0, 300, 270, 240);
      }
   }

   private static Color withAlpha(Color c, int a) {
      return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
   }

   private static Color lighten(Color c, float f) {
      return new Color(c.getRed() + (int)((255 - c.getRed()) * f), c.getGreen() + (int)((255 - c.getGreen()) * f), c.getBlue() + (int)((255 - c.getBlue()) * f));
   }

   @Environment(EnvType.CLIENT)
   public static enum AppIcon {
      FACETIME,
      MESSAGES,
      CONTACTS,
      PHONE,
      SETTINGS,
      CAMERA,
      MUSIC,
      CHUNK,
      GAMES;
   }

   @Environment(EnvType.CLIENT)
   public static enum Glyph {
      PHONE,
      VIDEO,
      MIC,
      MIC_OFF,
      VIDEO_OFF,
      SPEAKER,
      PERSON,
      PLUS,
      SEARCH,
      BACK,
      CHEVRON,
      BUBBLE,
      GEAR,
      INFO,
      CLOSE,
      CHECK,
      BLOCK,
      SEND,
      SMILE,
      DOWN,
      CUBE,
      REPLY,
      SIGNAL,
      MINUS,
      FLIP,
      CAMERA,
      PLAY,
      STOP,
      PIN,
      PAUSE,
      NEXT,
      PREVIOUS,
      EXPAND,
      SHRINK,
      NOTE,
      HEART,
      HEART_LINE,
      FLAG;
   }
}
