package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIVisualLayer;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleOrigin;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class MainPageTransition {
    private static final long DURATION = 600_000_000L;
    private static final List<UIElement> HIDDEN = new ArrayList<>();
    private static Screen source;
    private static Snapshot snapshot;
    private static String destination;
    private static int width, height;
    private static long requested, started;

    private MainPageTransition() {}

    public static boolean active() { return source != null; }

    public static void bind(Button button, boolean energy) {
        button.setOnClick(event -> { if (event.button == 0) begin(energy); });
    }

    private static void begin(boolean energy) {
        var minecraft = Minecraft.getInstance();
        if (PathUiSkin.reducedMotion() || PathPageTransition.active()
            || !(minecraft.screen instanceof ModularUIContainerScreen screen)) return;
        var ui = screen.getMenu().getModularUI();
        var root = ui.select(energy ? "#paths-shell" : "#imaginary-energy-shell").findFirst().orElse(null);
        var navigation = ui.select("#main-page-navigation").findFirst().orElse(null);
        if (root == null || navigation == null || root.getSizeWidth() <= 0) return;
        ui.select("#main-navigation-choices").forEach(element -> element.setVisible(false));
        source = screen;
        snapshot = new Snapshot(root);
        var graphics = new GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource());
        var modelView = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        modelView.pushMatrix();
        try {
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, screen.width, screen.height, 0, 1000, 21000), VertexSorting.ORTHOGRAPHIC_Z);
            modelView.identity().translate(0, 0, -11000);
            RenderSystem.applyModelViewMatrix();
            draw(graphics, root, screenPose(root), 1, 0, snapshot);
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
        }
        destination = energy ? "#imaginary-energy-shell" : "#paths-shell";
        width = minecraft.getWindow().getGuiScaledWidth();
        height = minecraft.getWindow().getGuiScaledHeight();
        requested = System.nanoTime();
        started = 0;
        ui.select("#ability-node-tooltip").forEach(element -> element.setDisplay(false));
    }

    private static boolean valid(Screen screen) {
        var window = Minecraft.getInstance().getWindow();
        return (screen instanceof ModularUIContainerScreen || screen == null && started == 0) && width == window.getGuiScaledWidth()
            && height == window.getGuiScaledHeight() && !PathUiSkin.reducedMotion()
            && System.nanoTime() - requested < 2_000_000_000L;
    }

    @SubscribeEvent
    public static void before(ScreenEvent.Render.Pre event) {
        restore();
        if (!active()) return;
        if (!valid(event.getScreen())) { clear(); return; }
        if (event.getScreen() == source) return;
        var ui = ((ModularUIContainerScreen) event.getScreen()).getMenu().getModularUI();
        var root = ui.select(destination).findFirst().orElse(null);
        var navigation = ui.select("#main-page-navigation").findFirst().orElse(null);
        if (root == null || navigation == null) { clear(); return; }
        for (var child : root.getChildren()) hide(child);
    }

    private static void hide(UIElement element) {
        if (element.isVisible()) { HIDDEN.add(element); element.setVisible(false); }
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post event) {
        restore();
        if (!active()) return;
        if (!valid(event.getScreen())) { clear(); return; }
        if (event.getScreen() == source) return;
        var ui = ((ModularUIContainerScreen) event.getScreen()).getMenu().getModularUI();
        var root = ui.select(destination).findFirst().orElse(null);
        var navigation = ui.select("#main-page-navigation").findFirst().orElse(null);
        if (root == null || navigation == null) { clear(); return; }
        if (root.getSizeWidth() <= 0 || root.getSizeHeight() <= 0) return;
        if (started == 0) started = System.nanoTime();
        float t = Math.clamp((System.nanoTime() - started) / (float) DURATION, 0, 1);
        var pose = screenPose(root);
        var first = pose.transformPosition(new Vector3f(root.getPositionX() + 1, root.getPositionY() + 1, 0));
        var last = pose.transformPosition(new Vector3f(root.getPositionX() + root.getSizeWidth() - 1,
            root.getPositionY() + root.getSizeHeight() - 1, 0));
        int left = (int) Math.ceil(first.x), top = (int) Math.ceil(first.y);
        int right = (int) Math.floor(last.x), bottom = (int) Math.floor(last.y);
        var graphics = event.getGuiGraphics();
        graphics.flush();
        try {
            float centerX=(left+right)/2f, centerY=(top+bottom)/2f;
            float radius=PathPageTransition.radius(centerX,centerY,left,top,right,bottom);
            graphics.enableScissor(left, top, right, bottom);
            try {
                var targetLayer=new UIVisualLayer(root) {
                    @Override public void draw(GUIContext context) {
                        drawRegion(graphics,textureId(),centerX,centerY,radius,t,false);
                    }
                };
                draw(graphics,root,pose,1,event.getPartialTick(),targetLayer);
                drawRegion(graphics,snapshot.textureId(),centerX,centerY,radius,t,true);
            } finally { graphics.flush(); graphics.disableScissor(); }
        } finally {
            graphics.flush();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
        }
        if (t >= 1) clear();
    }

    private static Matrix4f screenPose(UIElement root) {
        return new Matrix4f(root.getModularUI().getLastDrawPose()).mul(root.getLocalToWorldPose());
    }

    private static void draw(GuiGraphics graphics, UIElement root, Matrix4f pose, float opacity, float partialTick,
                             UIVisualLayer layer) {
        float original = root.getStyle().opacity();
        root.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION, PropertyRegistry.OPACITY, opacity);
        graphics.pose().pushPose();
        graphics.pose().setIdentity();
        graphics.pose().translate(0, 0, 1500);
        graphics.pose().mulPose(pose);
        var context = GUIContext.of(root.getModularUI(), graphics, -10000, -10000, partialTick);
        context.pushVisualLayer(layer);
        try {
            root.drawInBackgroundInternal(context);
            context.callPostRendering();
        } finally {
            com.lowdragmc.lowdraglib2.client.shader.LDLibShaders.getVisualLayerShader().setSampler("DiffuseSampler", layer.textureId());
            context.popVisualLayer();
            graphics.pose().popPose();
            root.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION, PropertyRegistry.OPACITY, original);
            root.getStyleBag().removeCandidates(PropertyRegistry.OPACITY, slot -> slot.origin() == StyleOrigin.ANIMATION);
            root.clearPoseCache();
        }
    }

    private static final class Snapshot extends UIVisualLayer {
        private Snapshot(UIElement root) { super(root); }
        @Override public void draw(GUIContext context) {}
        @Override public void release() {}
        private void dispose() { super.release(); }
    }

    private static void drawRegion(GuiGraphics graphics, int texture, float centerX, float centerY, float radius, float progress, boolean outside) {
        float edge = radius * progress * progress * (3 - 2 * progress);
        float inner = outside ? edge : 0, outer = outside ? radius * 2 : edge;
        graphics.pose().pushPose();
        graphics.pose().setIdentity();
        graphics.pose().translate(0, 0, 1500);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(org.lwjgl.opengl.GL11.GL_ONE, org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA,
            org.lwjgl.opengl.GL11.GL_ONE, org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA);
        try {
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            var pose = graphics.pose().last().pose();
            for (int i = 0; i < 128; i++) {
                double a = i * Math.PI / 64, b = (i + 1) * Math.PI / 64;
                ringVertex(buffer, pose, centerX, centerY, inner, a);
                ringVertex(buffer, pose, centerX, centerY, outer, a);
                ringVertex(buffer, pose, centerX, centerY, outer, b);
                ringVertex(buffer, pose, centerX, centerY, inner, b);
            }
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            graphics.pose().popPose();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static void ringVertex(BufferBuilder buffer, Matrix4f pose, float centerX, float centerY, float radius, double angle) {
        float x = centerX + (float)Math.cos(angle) * radius, y = centerY + (float)Math.sin(angle) * radius;
        buffer.addVertex(pose, x, y, 0).setUv(x / width, 1 - y / height);
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if (active() && (!valid(Minecraft.getInstance().screen)
            || started != 0 && System.nanoTime() - started > DURATION + 100_000_000L)) clear();
    }

    private static void restore() { HIDDEN.forEach(element -> element.setVisible(true)); HIDDEN.clear(); }

    private static void clear() {
        restore();
        source = null;
        if (snapshot != null) snapshot.dispose();
        snapshot = null;
        destination = null;
        requested = 0;
        started = 0;
    }
}
