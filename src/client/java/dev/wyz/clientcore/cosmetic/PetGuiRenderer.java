package dev.wyz.clientcore.cosmetic;

// A live pet in the Cosmetics screen. One whole class per API generation (no nested version
// blocks), as in WingGuiRenderer; versions before 1.21.10 show the pet's still picture instead.

//? if >=26.2 {
/*import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Quaternionf;

public final class PetGuiRenderer extends PictureInPictureRenderer<PetGuiRenderer.State> {
    private static final int FULL_BRIGHT = 15728880;

    public record State(String pet, float[] points, float yaw, float pitch, float lift,
                        int x0, int y0, int x1, int y1, float scale,
                        ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
    }

    public static void register() {
        PictureInPictureRendererRegistry.register(context -> new PetGuiRenderer());
    }

    // Feet in the middle of the rectangle, lift blocks above its bottom. clip is the part of the screen it may draw on.
    public static void submit(GuiGraphicsExtractor g, String pet, float[] points, float scale, float yaw, float pitch, float lift,
                              int x0, int y0, int x1, int y1, ScreenRectangle clip) {
        g.guiRenderState.addPicturesInPictureState(new State(pet, points, yaw, pitch, lift,
            x0, y0, x1, y1, scale, clip, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, clip)));
    }

    private PetGuiRenderer() {
        super();
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "river pets";
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector output) {
        PetCosmetics.Style style = PetCosmetics.INSTANCE.style(state.pet());
        if (style == null) return;
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        pose.translate(0.0F, -state.lift(), 0.0F);
        Quaternionf turn = new Quaternionf().rotationZ((float) Math.PI)
            .rotateX((float) Math.toRadians(state.pitch())).rotateY((float) Math.toRadians(state.yaw()));
        pose.mulPose(new org.joml.Matrix4f().rotation(turn));
        PetMesh mesh = style.getMesh();
        output.submitCustomGeometry(pose, PetCosmetics.solid(style),
            (entry, vertices) -> mesh.drawSolid(entry, vertices, FULL_BRIGHT, state.points()));
        output.order(1).submitCustomGeometry(pose, PetCosmetics.shine(style),
            (entry, vertices) -> mesh.drawGlow(entry, vertices, state.points()));
    }
}
*///?} elif >=26.1 {
/*import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Quaternionf;

public final class PetGuiRenderer extends PictureInPictureRenderer<PetGuiRenderer.State> {
    private static final int FULL_BRIGHT = 15728880;

    public record State(String pet, float[] points, float yaw, float pitch, float lift,
                        int x0, int y0, int x1, int y1, float scale,
                        ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
    }

    public static void register() {
        PictureInPictureRendererRegistry.register(context -> new PetGuiRenderer(context.bufferSource()));
    }

    // Feet in the middle of the rectangle, lift blocks above its bottom. clip is the part of the screen it may draw on.
    public static void submit(GuiGraphicsExtractor g, String pet, float[] points, float scale, float yaw, float pitch, float lift,
                              int x0, int y0, int x1, int y1, ScreenRectangle clip) {
        g.guiRenderState.addPicturesInPictureState(new State(pet, points, yaw, pitch, lift,
            x0, y0, x1, y1, scale, clip, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, clip)));
    }

    private PetGuiRenderer(MultiBufferSource.BufferSource buffers) {
        super(buffers);
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "river pets";
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose) {
        PetCosmetics.Style style = PetCosmetics.INSTANCE.style(state.pet());
        if (style == null) return;
        Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        pose.translate(0.0F, -state.lift(), 0.0F);
        Quaternionf turn = new Quaternionf().rotationZ((float) Math.PI)
            .rotateX((float) Math.toRadians(state.pitch())).rotateY((float) Math.toRadians(state.yaw()));
        pose.mulPose(turn);
        PetMesh mesh = style.getMesh();
        mesh.drawSolid(pose.last(), bufferSource.getBuffer(PetCosmetics.solid(style)), FULL_BRIGHT, state.points());
        mesh.drawGlow(pose.last(), bufferSource.getBuffer(PetCosmetics.shine(style)), state.points());
        bufferSource.endBatch();
    }
}
*///?} elif >=1.21.10 {
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import org.joml.Quaternionf;

public final class PetGuiRenderer extends PictureInPictureRenderer<PetGuiRenderer.State> {
    private static final int FULL_BRIGHT = 15728880;

    public record State(String pet, float[] points, float yaw, float pitch, float lift,
                        int x0, int y0, int x1, int y1, float scale,
                        ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
    }

    public static void register() {
        SpecialGuiElementRegistry.register(context -> new PetGuiRenderer(context.vertexConsumers()));
    }

    // Feet in the middle of the rectangle, lift blocks above its bottom. clip is the part of the screen it may draw on.
    public static void submit(GuiGraphics g, String pet, float[] points, float scale, float yaw, float pitch, float lift,
                              int x0, int y0, int x1, int y1, ScreenRectangle clip) {
        g.guiRenderState.submitPicturesInPictureState(new State(pet, points, yaw, pitch, lift,
            x0, y0, x1, y1, scale, clip, PictureInPictureRenderState.getBounds(x0, y0, x1, y1, clip)));
    }

    private PetGuiRenderer(MultiBufferSource.BufferSource buffers) {
        super(buffers);
    }

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "river pets";
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose) {
        PetCosmetics.Style style = PetCosmetics.INSTANCE.style(state.pet());
        if (style == null) return;
        Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        pose.translate(0.0F, -state.lift(), 0.0F);
        Quaternionf turn = new Quaternionf().rotationZ((float) Math.PI)
            .rotateX((float) Math.toRadians(state.pitch())).rotateY((float) Math.toRadians(state.yaw()));
        pose.mulPose(turn);
        PetMesh mesh = style.getMesh();
        mesh.drawSolid(pose.last(), bufferSource.getBuffer(PetCosmetics.solid(style)), FULL_BRIGHT, state.points());
        mesh.drawGlow(pose.last(), bufferSource.getBuffer(PetCosmetics.shine(style)), state.points());
        bufferSource.endBatch();
    }
}
//?} else {
/*public final class PetGuiRenderer {
    public static void register() {
    }
}
*///?}
