package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIVisualLayer;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleOrigin;
import com.mojang.blaze3d.systems.RenderSystem;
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
import org.joml.Vector2f;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class MainPageTransition {
    private static final long DURATION = 420_000_000L;
    private static final List<UIElement> HIDDEN = new ArrayList<>();
    private static Screen source;
    private static UIElement sourceRoot, sourceNavigation;
    private static Matrix4f sourcePose, navigationPose;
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
        source = screen;
        sourceRoot = root;
        sourceNavigation = navigation;
        sourcePose = new Matrix4f(root.getLocalToWorldPose());
        navigationPose = new Matrix4f(navigation.getLocalToWorldPose());
        destination = energy ? "#imaginary-energy-shell" : "#paths-shell";
        width = minecraft.getWindow().getGuiScaledWidth();
        height = minecraft.getWindow().getGuiScaledHeight();
        requested = System.nanoTime();
        started = 0;
        ui.select("#ability-node-tooltip").forEach(element -> element.setDisplay(false));
    }

    private static boolean valid(Screen screen) {
        var window = Minecraft.getInstance().getWindow();
        return screen instanceof ModularUIContainerScreen && width == window.getGuiScaledWidth()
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
        for (var child : navigation.getChildren()) hide(child);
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
        if (root == null || navigation == null || root.getSizeWidth() <= 0) { clear(); return; }
        if (started == 0) started = System.nanoTime();
        float t = Math.clamp((System.nanoTime() - started) / (float) DURATION, 0, 1);
        float tabProgress = ease(t / 0.32F);
        float expansion = ease((t - 0.14F) / 0.86F);
        float departure = ease((t - 0.1F) / 0.55F);
        var first = root.localToWorld(new Vector2f(root.getPositionX() + 1, root.getPositionY() + 1));
        var last = root.localToWorld(new Vector2f(root.getPositionX() + root.getSizeWidth() - 1,
            root.getPositionY() + root.getSizeHeight() - 1));
        int left = (int) Math.ceil(first.x), top = (int) Math.ceil(first.y);
        int right = (int) Math.floor(last.x), bottom = (int) Math.floor(last.y);
        var selected = navigation.getChildren().stream().filter(tab -> tab.hasClass("selected-navigation-tab")).findFirst().orElse(null);
        if (selected == null) { clear(); return; }
        var anchor = selected.localToWorld(new Vector2f(selected.getPositionX() + selected.getSizeWidth(),
            selected.getPositionY() + selected.getSizeHeight() / 2));
        float center = Math.clamp(anchor.y, top, bottom);
        float scale = (right - left) / Math.max(1, root.getSizeWidth() - 2);
        float seed = Math.min(12 * scale, (bottom - top) / 2F);
        int revealTop = Math.round(Math.max(top, center - seed) + (top - Math.max(top, center - seed)) * expansion);
        int revealBottom = Math.round(Math.min(bottom, center + seed) + (bottom - Math.min(bottom, center + seed)) * expansion);
        int edge = Math.round(left + (right - left) * expansion);
        var departingPose = new Matrix4f().translation(10 * scale * departure, 0, 0).mul(sourcePose);
        var graphics = event.getGuiGraphics();
        graphics.flush();
        try {
            clipped(graphics, sourceRoot, departingPose, 1 - departure, event.getPartialTick(), left, top, right, bottom);
            drawPagePart(graphics, root, true, ease((t - 0.18F) / 0.35F), event.getPartialTick(), left, top, right, bottom);
            drawPagePart(graphics, root, false, ease((t - 0.3F) / 0.65F), event.getPartialTick(), left, revealTop, edge, revealBottom);
            drawNavigation(graphics, navigation, tabProgress, event.getPartialTick());
        } finally {
            graphics.flush();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
        }
        if (t >= 1) clear();
    }

    private static float ease(float value) {
        float t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void drawPagePart(GuiGraphics graphics, UIElement root, boolean heading, float opacity,
                                     float partialTick, int left, int top, int right, int bottom) {
        var hidden = new ArrayList<UIElement>();
        filterPart(root, heading, hidden);
        try { clipped(graphics, root, root.getLocalToWorldPose(), opacity, partialTick, left, top, right, bottom); }
        finally { hidden.forEach(element -> element.setVisible(true)); }
    }

    private static void filterPart(UIElement parent, boolean heading, List<UIElement> hidden) {
        for (var child : parent.getChildren()) {
            if (!child.isVisible()) continue;
            if (child.hasClass("page-heading-row")) {
                if (!heading) { hidden.add(child); child.setVisible(false); }
            } else if (heading) {
                if (child.select(".page-heading-row").findAny().isPresent()) filterPart(child, true, hidden);
                else { hidden.add(child); child.setVisible(false); }
            }
        }
    }

    private static void drawNavigation(GuiGraphics graphics, UIElement navigation, float progress, float partialTick) {
        for (var tab : navigation.getChildren()) {
            var previous = sourceNavigation.getChildren().stream().filter(child -> child.getId().equals(tab.getId())).findFirst().orElse(null);
            if (previous == null) continue;
            var first = tab.localToWorld(new Vector2f(tab.getPositionX(), tab.getPositionY()));
            var last = tab.localToWorld(new Vector2f(tab.getPositionX() + tab.getSizeWidth(), tab.getPositionY() + tab.getSizeHeight()));
            float scale = (last.x - first.x) / tab.getSizeWidth();
            boolean selected = tab.hasClass("selected-navigation-tab");
            float tabWidth = selected ? 18 + 4 * progress : 22 - 4 * progress;
            int left = (int) Math.floor(last.x - tabWidth * scale);
            int top = (int) Math.floor(first.y), right = (int) Math.ceil(last.x), bottom = (int) Math.ceil(last.y);
            clipped(graphics, sourceNavigation, navigationPose, 1, partialTick, left, top, right, bottom);
            clipped(graphics, navigation, navigation.getLocalToWorldPose(), progress, partialTick, left, top, right, bottom);
        }
    }

    private static void clipped(GuiGraphics graphics, UIElement root, Matrix4f pose, float opacity,
                                float partialTick, int left, int top, int right, int bottom) {
        if (opacity <= 0 || right <= left || bottom <= top) return;
        graphics.enableScissor(left, top, right, bottom);
        try { draw(graphics, root, pose, opacity, partialTick); }
        finally { graphics.flush(); graphics.disableScissor(); }
    }

    private static void draw(GuiGraphics graphics, UIElement root, Matrix4f pose, float opacity, float partialTick) {
        float original = root.getStyle().opacity();
        root.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION, PropertyRegistry.OPACITY, opacity);
        graphics.pose().pushPose();
        graphics.pose().setIdentity();
        graphics.pose().translate(0, 0, 1500);
        graphics.pose().mulPose(pose);
        var context = GUIContext.of(root.getModularUI(), graphics, -10000, -10000, partialTick);
        var layer = new UIVisualLayer(root);
        context.pushVisualLayer(layer);
        try {
            root.drawContents(context);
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

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if (active() && (!valid(Minecraft.getInstance().screen)
            || started != 0 && System.nanoTime() - started > DURATION + 100_000_000L)) clear();
    }

    private static void restore() { HIDDEN.forEach(element -> element.setVisible(true)); HIDDEN.clear(); }

    private static void clear() {
        restore();
        source = null;
        sourceRoot = null;
        sourceNavigation = null;
        sourcePose = null;
        navigationPose = null;
        destination = null;
        requested = 0;
        started = 0;
    }
}
