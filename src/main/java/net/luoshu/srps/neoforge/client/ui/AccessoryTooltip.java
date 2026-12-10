package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.network.AccessoryPayloads;
import net.minecraft.client.Minecraft;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.locale.Language;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "srps", value = Dist.CLIENT)
public final class AccessoryTooltip {
    private record View(PathAccessory item, int tier, int width, int height, boolean activePath, boolean adjusting, Object theme, Language language) {}
    private static final ItemTooltipCache<View, Card> cards = new ItemTooltipCache<>(Card::new, card -> card.ui.onRemoved());
    private static View view;
    private static PathAccessory hovered;
    private static Card card;
    private static ReferencePageTooltip.Bounds bounds;
    private static boolean pinned, dragging;
    private static int heldControls;
    private static int anchorX, anchorY;
    private static long lastSeen;

    private AccessoryTooltip() {}

    @SubscribeEvent public static void before(ScreenEvent.Render.Pre e) {
        hovered = null;
        if (!Minecraft.getInstance().isWindowActive()) {
            heldControls = 0;
            dismiss();
            return;
        }
        var player = Minecraft.getInstance().player;
        if (pinned && view != null && player != null && view.item.path != PathAccessory.primary(player)) dismiss();
        if (!controlDown()) pinned = dragging = false;
    }

    static int controlKey(int key) {
        if (key == GLFW.GLFW_KEY_LEFT_CONTROL || Minecraft.ON_OSX && key == GLFW.GLFW_KEY_LEFT_SUPER) return 1;
        if (key == GLFW.GLFW_KEY_RIGHT_CONTROL || Minecraft.ON_OSX && key == GLFW.GLFW_KEY_RIGHT_SUPER) return 2;
        return 0;
    }
    private static boolean controlDown() { return heldControls != 0 || Screen.hasControlDown(); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keyDown(ScreenEvent.KeyPressed.Pre e) {
        int key = controlKey(e.getKeyCode());
        if (key == 0) return;
        heldControls |= key;
        if (view != null && view.activePath && hovered == view.item) pinned = true;
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keyUp(ScreenEvent.KeyReleased.Pre e) {
        int key = controlKey(e.getKeyCode());
        if (key == 0) return;
        heldControls &= ~key;
        if (heldControls == 0) pinned = dragging = false;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void tooltip(RenderTooltipEvent.Pre e) {
        if (AccessorySlotClient.covers(e.getX(), e.getY())) { e.setCanceled(true); return; }
        var stack = ReferencePageTooltip.tooltipStack(e);
        if (stack.getItem() instanceof PathAccessory item) {
            hover(item, e.getX(), e.getY());
            e.setCanceled(true);
        } else if (pinned) e.setCanceled(true);
        else dismiss();
    }

    private static final class Card {
        final UIElement panel;
        final Label title, description;
        final ModularUI ui;
        Slider.Horizontal slider;
        int shownStrength;

        Card(View next) {
            var root = new UIElement().addClass("path-themed");
            panel = ReferencePageTooltip.panel(Math.min(214, Math.max(32, next.width - 8)));
            title = ReferencePageTooltip.label(next.item.getDescription(), "ability-tooltip-title");
            shownStrength = next.item.progress(Minecraft.getInstance().player).strength();
            description = ReferencePageTooltip.label(next.item.effect(Math.max(1, shownStrength)), "ability-tooltip-copy");
            panel.addChildren(title, new UIElement().addClass("ability-tooltip-divider"), description,
                ReferencePageTooltip.label(Texts.component("srps.accessory.node", next.item.path.displayName(), next.item.nodeLevel),
                    "ability-tooltip-copy"));
            if (next.tier > 0) {
                panel.addChild(ReferencePageTooltip.label(Texts.component("srps.accessory.tier", next.tier, next.item.maxTier),
                    "ability-tooltip-budget"));
                if (next.adjusting) {
                    slider = new Slider.Horizontal();
                    slider.addClass("ability-slider");
                    boolean effectSwitch = next.item.hasEffectSwitch();
                    int minimum = effectSwitch ? 0 : 1;
                    int maximum = Math.max(minimum + 1, next.item.maxTier);
                    slider.setRange(minimum, maximum);
                    slider.sliderStyle(s -> s.sliderStep(1f / (maximum - minimum)));
                    slider.setActive(next.tier > minimum);
                    int count = Math.min(10, next.item.maxTier - minimum + 1);
                    float[] marks = new float[count];
                    String[] labels = new String[count];
                    for (int i = 0; i < count; i++) {
                        int rank = minimum + Math.round((float) i * (next.item.maxTier - minimum) / Math.max(1, count - 1));
                        marks[i] = rank;
                        labels[i] = effectSwitch ? Texts.resolve(rank == 0 ? "srps.accessory.switch.off" : "srps.accessory.switch.on")
                            : Integer.toString(rank);
                    }
                    panel.addChild(PathUiSupport.markedSlider(slider, minimum, maximum, marks, labels));
                } else if (next.activePath) panel.addChild(ReferencePageTooltip.label(Texts.component(
                    next.item.hasEffectSwitch() ? "srps.accessory.switch.hint" : "srps.accessory.adjust", PathKeyHints.tooltipControl()),
                    "ability-tooltip-hint"));
            } else {
                panel.addChild(ReferencePageTooltip.label(Texts.component(next.item.pointUnlock ? "srps.accessory.learn_node" :
                    "srps.accessory.learn_item"), "ability-tooltip-hint"));
            }
            root.addChild(panel);
            ui = ModularUI.of(UI.of(root, PathUiSkin.stylesheets(), size -> size));
            ui.setDrawTooltips(false);
            ui.init(next.width, next.height);
        }

    }

    @SubscribeEvent public static void after(ScreenEvent.Render.Post e) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || e.getScreen() != mc.screen || !mc.isWindowActive()) return;
        if (hovered != null) lastSeen = System.nanoTime();
        if (!pinned && hovered == null && (view == null || System.nanoTime() - lastSeen > 95_000_000L ||
            e.getScreen() instanceof AbstractContainerScreen<?> screen && screen.getSlotUnderMouse() != null
                && screen.getSlotUnderMouse().hasItem() && !(screen.getSlotUnderMouse().getItem().getItem() instanceof PathAccessory))) {
            hide();
            return;
        }
        var item = pinned && view != null ? view.item : hovered != null ? hovered : view == null ? null : view.item;
        if (item == null) return;
        boolean activePath = item.path == PathAccessory.primary(mc.player);
        if (!pinned && hovered != null) pinned = activePath && controlDown();
        var progress = item.progress(mc.player);
        var g = e.getGuiGraphics();
        var next = new View(item, progress.tier(), g.guiWidth(), g.guiHeight(), activePath, pinned, PathUiSkin.current(), Language.getInstance());
        if (!next.equals(view)) {
            card = cards.get(next);
            view = next;
            dragging = false;
        }
        if (card.shownStrength != progress.strength()) {
            card.shownStrength = progress.strength();
            card.description.setText(item.effect(Math.max(1, card.shownStrength)));
        }
        if (card.slider != null && !dragging && card.slider.getValue() != (float) progress.strength())
            card.slider.setValue((float) progress.strength(), false);
        bounds = ReferencePageTooltip.position(g, card.panel, card.description, anchorX, anchorY, DefaultTooltipPositioner.INSTANCE);
        g.pose().pushPose();
        try {
            g.pose().translate(bounds.x(), bounds.y(), 500);
            g.pose().scale(bounds.scale(), bounds.scale(), 1);
            card.ui.getWidget().render(g, e.getMouseX(), e.getMouseY(), e.getPartialTick());
        } finally { g.pose().popPose(); }
    }

    private static float localX(double x) { return (float)(x - bounds.x()) / bounds.scale(); }
    private static float localY(double y) { return (float)(y - bounds.y()) / bounds.scale(); }
    private static boolean overPanel(double x, double y) {
        return bounds != null && hit(card.panel, x, y);
    }
    private static boolean hit(UIElement element, double x, double y) {
        return UIElement.isMouseOverRect(element.getPositionX(), element.getPositionY(), element.getSizeWidth(),
            element.getSizeHeight(), localX(x), localY(y));
    }
    private static void slide(double x) {
        var slider = card.slider;
        float fraction = Math.clamp((localX(x) - slider.getPositionX()) / Math.max(1, slider.getSizeWidth()), 0, 1);
        int strength = Math.min(view.tier, Math.round(slider.getMinValue() + fraction * (slider.getMaxValue() - slider.getMinValue())));
        if (strength != Math.round(slider.getValue())) {
            slider.setValue((float) strength, false);
            PacketDistributor.sendToServer(new AccessoryPayloads.Strength(view.item.id(), strength, false));
        }
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void press(ScreenEvent.MouseButtonPressed.Pre e) {
        if (view == null || bounds == null || !pinned || !controlDown() || e.getButton() != 0) return;
        if (!overPanel(e.getMouseX(), e.getMouseY())) return;
        e.setCanceled(true);
        if (card.slider != null && card.slider.isActive() && hit(card.slider, e.getMouseX(), e.getMouseY())) {
            dragging = true;
            slide(e.getMouseX());
        }
    }
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void drag(ScreenEvent.MouseDragged.Pre e) {
        if (!dragging || e.getMouseButton() != 0) return;
        slide(e.getMouseX());
        e.setCanceled(true);
    }
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void release(ScreenEvent.MouseButtonReleased.Pre e) {
        if (!dragging || e.getButton() != 0) return;
        dragging = false;
        e.setCanceled(true);
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scroll(ScreenEvent.MouseScrolled.Pre e) {
        if (view == null || !view.activePath || view.tier == 0 || !controlDown() || e.getScrollDeltaY() == 0) return;
        if (!pinned && hovered != view.item) return;
        PacketDistributor.sendToServer(new AccessoryPayloads.Strength(view.item.id(), e.getScrollDeltaY() > 0 ? 1 : -1, true));
        e.setCanceled(true);
    }
    private static void hide() {
        card = null;
        view = null;
        bounds = null;
        pinned = dragging = false;
    }
    static void hover(PathAccessory item, int x, int y) {
        hovered = item;
        if (!pinned) {
            anchorX = x;
            anchorY = y;
        }
    }
    static void dismiss() { hide(); hovered = null; lastSeen = 0; }
    @SubscribeEvent public static void closed(ScreenEvent.Closing e) { clear(); }
    static void clear() {
        heldControls = 0;
        dismiss();
        cards.clear();
    }
}
