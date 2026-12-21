package dev.globalphone.client;

//? if >=1.21.6 {
import net.minecraft.client.gui.render.state.GuiRenderState;

/**
 * Before 1.21.8, Fabric API allows only one GUI renderer, so the phone's pictures are drawn by the
 * game's own, handed another state for the moment.
 */
public interface BorrowedGui {
   /** Puts {@code state} in the renderer and returns the one that was there. */
   GuiRenderState globalphone$swapState(GuiRenderState state);
}
//?}
