package dev.globalphone.client;

import com.sun.jna.Function;
import com.sun.jna.Pointer;
import dev.wyz.clientcore.privacy.PrivacyGuard;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
//? if >=26.3 {
/*import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;
*///?} else {
import org.lwjgl.glfw.GLFWNativeWin32;
//?}

/**
 * Keeps a friend's face out of screenshots and screen recording: while their video is on
 * screen, River blocks its own screenshot key and asks Windows to leave the game window out
 * of anything captured from the desktop. A phone camera or a capture card still sees it.
 */
@Environment(EnvType.CLIENT)
public final class CaptureShield {
   private static final int WDA_NONE = 0;
   private static final int WDA_EXCLUDEFROMCAPTURE = 0x11;
   private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
   private static boolean hidden;

   private CaptureShield() {
   }

   /** Call every time a friend's video is drawn, before the frame reaches the screen. */
   public static void faceShown() {
      PrivacyGuard.INSTANCE.faceShown();
      hide(true);
   }

   public static void tick() {
      if (hidden && !PrivacyGuard.getFaceOnScreen()) {
         hide(false);
      }
   }

   private static void hide(boolean hide) {
      if (hide == hidden) {
         return;
      }

      hidden = hide;
      if (!WINDOWS) {
         return;
      }

      try {
//? if >=26.3 {
/*         long window = SDLProperties.SDL_GetPointerProperty(
            SDLVideo.SDL_GetWindowProperties(Minecraft.getInstance().getWindow().handle()), SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L);
*///?} else {
         long window = GLFWNativeWin32.glfwGetWin32Window(Minecraft.getInstance().getWindow().handle());
//?}
         Function.getFunction("user32", "SetWindowDisplayAffinity")
            .invokeInt(new Object[]{new Pointer(window), hide ? WDA_EXCLUDEFROMCAPTURE : WDA_NONE});
      } catch (Throwable error) {
         System.err.println("[GlobalPhone] Could not change screen capture protection: " + error);
      }
   }
}
