package dev.wyz.clientcore.cosmetic;

// Wings in the Cosmetics preview when there is no world (opened from the main menu).
//
// In a world the preview draws the real player entity, so the wing render layer applies.
// From the main menu it draws a flat skin picture, which has no layers, so the wings get
// their own picture here with the same camera as the skin: same scale, pivot, tilt and
// spin, then the same -1.601 drop to the model's origin. The wing mesh lives in body space,
// which is that origin while the body stands still.
//
// One whole class per API generation (no nested version blocks): 26.2+ submits through a
// SubmitNodeCollector, 26.1 still draws into a buffer source, 1.21.11 and 1.21.10 differ in
// where the render type lives, and older versions have no picture-in-picture at all.

//? if >=26.2 {
/*import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Matrix4fStack;

public final class WingGuiRenderer extends PictureInPictureRenderer<WingGuiRenderer.State> {
    private static final int FULL_BRIGHT = 15728880;

    public record State(String wing, float rotationX, float rotationY, float pivotY, long time,
                        int x0, int y0, int x1, int y1, float scale,
                        ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
    }

    public static void register() {
        PictureInPictureRendererRegistry.register(context -> new WingGuiRenderer());
    }

    public static void submit(GuiGraphicsExtractor g, String wing, float scale, float rotationX, float rotationY, float pivotY,
                              int x0, int y0, int x1, int y1) {
        g.guiRenderState.addPicturesInPictureState(new State(wing, rotationX, rotationY, pivotY, System.currentTimeMillis(),
            x0, y0, x1, y1, scale, null, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null)));
    }

    private WingGuiRenderer() {
        super();
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "river wings";
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector output) {
        WingCosmetics.Style style = WingCosmetics.INSTANCE.style(state.wing());
        if (style == null) return;
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.PLAYER_SKIN);
        float scaled = state.scale() * Minecraft.getInstance().getWindow().getGuiScale();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.rotateAround(Axis.XP.rotationDegrees(state.rotationX()), 0.0F, scaled * -state.pivotY(), 0.0F);
        pose.mulPose(new org.joml.Matrix4f().rotation(Axis.YP.rotationDegrees(-state.rotationY())));
        pose.translate(0.0F, -1.601F, 0.0F);
        WingMesh mesh = style.getMesh();
        long time = state.time();
        output.submitCustomGeometry(pose, RenderTypes.entityCutout(style.getTexture()),
            (entry, vertices) -> mesh.render(entry, vertices, FULL_BRIGHT, time));
    }
}
*///?} elif >=26.1 {
/*import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Matrix4fStack;

public final class WingGuiRenderer extends PictureInPictureRenderer<WingGuiRenderer.State> {
    private static final int FULL_BRIGHT = 15728880;

    public record State(String wing, float rotationX, float rotationY, float pivotY, long time,
                        int x0, int y0, int x1, int y1, float scale,
                        ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
    }

    public static void register() {
        PictureInPictureRendererRegistry.register(context -> new WingGuiRenderer(context.bufferSource()));
    }

    public static void submit(GuiGraphicsExtractor g, String wing, float scale, float rotationX, float rotationY, float pivotY,
                              int x0, int y0, int x1, int y1) {
        g.guiRenderState.addPicturesInPictureState(new State(wing, rotationX, rotationY, pivotY, System.currentTimeMillis(),
            x0, y0, x1, y1, scale, null, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null)));
    }

    private WingGuiRenderer(MultiBufferSource.BufferSource buffers) {
        super(buffers);
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "river wings";
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose) {
        WingCosmetics.Style style = WingCosmetics.INSTANCE.style(state.wing());
        if (style == null) return;
        Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.PLAYER_SKIN);
        float scaled = state.scale() * Minecraft.getInstance().getWindow().getGuiScale();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.rotateAround(Axis.XP.rotationDegrees(state.rotationX()), 0.0F, scaled * -state.pivotY(), 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(-state.rotationY()));
        pose.translate(0.0F, -1.601F, 0.0F);
        style.getMesh().render(pose.last(), bufferSource.getBuffer(RenderTypes.entityCutout(style.getTexture())), FULL_BRIGHT, state.time());
        bufferSource.endBatch();
        view.popMatrix();
    }
}
*///?} elif >=1.21.11 {
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Matrix4fStack;

public final class WingGuiRenderer extends PictureInPictureRenderer<WingGuiRenderer.State> {
    private static final int FULL_BRIGHT = 15728880;

    public record State(String wing, float rotationX, float rotationY, float pivotY, long time,
                        int x0, int y0, int x1, int y1, float scale,
                        ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
    }

    public static void register() {
        SpecialGuiElementRegistry.register(context -> new WingGuiRenderer(context.vertexConsumers()));
    }

    public static void submit(GuiGraphics g, String wing, float scale, float rotationX, float rotationY, float pivotY,
                              int x0, int y0, int x1, int y1) {
        // A new time every frame keeps the flap moving: an unchanged state reuses the old picture.
        g.guiRenderState.submitPicturesInPictureState(new State(wing, rotationX, rotationY, pivotY, System.currentTimeMillis(),
            x0, y0, x1, y1, scale, null, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null)));
    }

    private WingGuiRenderer(MultiBufferSource.BufferSource buffers) {
        super(buffers);
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "river wings";
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose) {
        WingCosmetics.Style style = WingCosmetics.INSTANCE.style(state.wing());
        if (style == null) return;
        Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.PLAYER_SKIN);
        float scaled = state.scale() * Minecraft.getInstance().getWindow().getGuiScale();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.rotateAround(Axis.XP.rotationDegrees(state.rotationX()), 0.0F, scaled * -state.pivotY(), 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(-state.rotationY()));
        pose.translate(0.0F, -1.601F, 0.0F);
        style.getMesh().render(pose.last(), bufferSource.getBuffer(RenderTypes.entityCutout(style.getTexture())), FULL_BRIGHT, state.time());
        bufferSource.endBatch();
        view.popMatrix();
    }
}
//?} elif >=1.21.10 {
/*import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4fStack;

public final class WingGuiRenderer extends PictureInPictureRenderer<WingGuiRenderer.State> {
    private static final int FULL_BRIGHT = 15728880;

    public record State(String wing, float rotationX, float rotationY, float pivotY, long time,
                        int x0, int y0, int x1, int y1, float scale,
                        ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
    }

    public static void register() {
        SpecialGuiElementRegistry.register(context -> new WingGuiRenderer(context.vertexConsumers()));
    }

    public static void submit(GuiGraphics g, String wing, float scale, float rotationX, float rotationY, float pivotY,
                              int x0, int y0, int x1, int y1) {
        g.guiRenderState.submitPicturesInPictureState(new State(wing, rotationX, rotationY, pivotY, System.currentTimeMillis(),
            x0, y0, x1, y1, scale, null, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null)));
    }

    private WingGuiRenderer(MultiBufferSource.BufferSource buffers) {
        super(buffers);
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "river wings";
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose) {
        WingCosmetics.Style style = WingCosmetics.INSTANCE.style(state.wing());
        if (style == null) return;
        Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.PLAYER_SKIN);
        float scaled = state.scale() * Minecraft.getInstance().getWindow().getGuiScale();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.rotateAround(Axis.XP.rotationDegrees(state.rotationX()), 0.0F, scaled * -state.pivotY(), 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(-state.rotationY()));
        pose.translate(0.0F, -1.601F, 0.0F);
        style.getMesh().render(pose.last(), bufferSource.getBuffer(RenderType.entityCutout(style.getTexture())), FULL_BRIGHT, state.time());
        bufferSource.endBatch();
        view.popMatrix();
    }
}
*///?} else {
/*public final class WingGuiRenderer {
    public static void register() {
    }
}
*///?}
