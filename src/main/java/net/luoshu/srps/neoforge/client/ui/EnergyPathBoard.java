package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import java.util.List;
import java.util.function.Supplier;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.skill.EnergyFlightPath;
import net.luoshu.srps.neoforge.system.skill.EnergyPathGrid;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings.Frame;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

public final class EnergyPathBoard extends UIElement {
    private static final int EXTENT = EnergyFlightPath.EXTENT;
    private static final float NODE_REACH = 3.5F;
    private static final float END_REACH = 8F;
    private final EnergyBoardCamera camera = new EnergyBoardCamera();
    private final UIElement canvas = new UIElement() {
        @Override public void drawBackgroundAdditional(GUIContext context) {
            float mx = context.localMouseX - getPositionX(), my = context.localMouseY - getPositionY();
            if (viewButton >= 0) updateView(mx, my);
            else if (penDown) trackPen(pointer());
            EnergyPathBoard.this.draw(context.graphics, getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight());
        }
    };
    private final Label elevation = new Label();
    private final Slider.Horizontal heightSlider = new Slider.Horizontal();
    private final Label count = new Label();
    private final Label cost = new Label();
    private final Label guide = new Label();
    private EnergyPathGrid grid;
    private List<Vec3> points;
    private boolean shortened;
    private long turnCost;
    private int layer;
    private float dragX, dragY;
    private int viewButton = -1;
    private int movingPoint = -1;
    private boolean penDown;
    private boolean moved;
    private final Vector2f press = new Vector2f();
    private final Vector2f grabOffset = new Vector2f();
    private Vec3 cursor;

    private final Supplier<Frame> frame;

    public EnergyPathBoard(EnergyFlightPath initial, Supplier<Frame> frame) {
        this.frame = frame;
        heightSlider.setRange(-EXTENT, EXTENT);
        heightSlider.sliderStyle(style -> style.sliderStep(1F / (2 * EXTENT)));
        heightSlider.setOnValueChanged(value -> {
            layer = Math.round(value);
            cursor = null;
            refreshLabels();
        });
        load(initial);
        PathKeyHints.refreshWithTheme(guide, this::refreshGuide);
    }

    public void load(EnergyFlightPath path) {
        grid = new EnergyPathGrid();
        shortened = !grid.appendPath(path);
        points = grid.points();
        layer = points.isEmpty() ? 0 : (int) points.getLast().y;
        heightSlider.setValue((float) layer, false);
        turnCost = draftPath().extraCostPercent();
        penDown = false;
        cursor = null;
        refreshLabels();
    }

    public EnergyFlightPath draftPath() {
        return new EnergyFlightPath(points);
    }

    public Frame frame() {
        return frame.get();
    }

    public UIElement create(Runnable back) {
        setId("energy-path-board").addClass("energy-path-board");
        var levelControl = new UIElement().addClass("energy-path-height").addChildren(
            elevation.addClass("muted"), heightSlider.addClass("ability-slider"));
        var toolbar = new UIElement().addClass("energy-path-toolbar").addChildren(levelControl,
            button("srps.energy_path.undo", () -> {
                if (!points.isEmpty()) {
                    turnCost -= lastTurnCost();
                    grid.removeLast();
                    refreshLabels();
                }
            }), button("srps.energy_path.clear", () -> load(EnergyFlightPath.STRAIGHT)),
            button("srps.energy_path.back", back).setId("energy-path-back"));
        canvas.addClass("energy-path-canvas");
        canvas.addEventListener(UIEvents.MOUSE_WHEEL, event -> {
            if (!penDown) {
                camera.zoomAt(localMouse(event), canvas.getSizeWidth(), canvas.getSizeHeight(), layer, event.deltaY);
                updateCursor(event);
            }
            event.stopPropagation();
        });
        canvas.addEventListener(UIEvents.MOUSE_MOVE, event -> {
            if (penDown) trackPen(localMouse(event));
            else updateCursor(event);
        });
        canvas.addEventListener(UIEvents.MOUSE_LEAVE, event -> cursor = null);
        canvas.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (viewButton >= 0 || (penDown && event.button != GLFW.GLFW_MOUSE_BUTTON_LEFT)) return;
            penDown = false;
            var mouse = localMouse(event);
            int hit = hitNode(mouse);
            boolean left = event.button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
            if (event.button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || event.button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE
                || (left && hit < 0 && !Screen.hasShiftDown())) {
                dragX = mouse.x;
                dragY = mouse.y;
                viewButton = event.button;
                cursor = null;
            } else if (left) {
                penDown = true;
                moved = false;
                movingPoint = -1;
                press.set(mouse);
                grabOffset.zero();
                if (Screen.hasShiftDown()) {
                    append(connectionPoint(mouse, hit));
                } else {
                    grabOffset.set(nodeScreen(hit)).sub(mouse);
                    if (hit > 0 && hit < points.size()) movingPoint = hit - 1;
                    else if (hit == 0) append(Vec3.ZERO);
                }
            } else return;
            event.stopPropagation();
        });
        canvas.addEventListener(UIEvents.MOUSE_UP, event -> {
            if (penDown && event.button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                samplePen(localMouse(event));
                penDown = false;
            }
            if (event.button == viewButton) viewButton = -1;
        });
        guide.addClass("micro").addClass("energy-path-guide");
        cost.style(style -> style.tooltips(Texts.component("srps.energy_path.cost_rule", EnergyFlightPath.PERCENT_PER_TURN)));
        var header = new UIElement().addClass("energy-flight-heading").addChildren(cost.addClass("path-preview-heading"), count.addClass("micro"));
        var drawing = new UIElement().addClass("path-preview").addClass("energy-path-drawing").addChildren(header, canvas, guide);
        addChildren(drawing, toolbar);
        PathVisuals.frame(drawing, false);
        PathUiSupport.decorateButtons(this);
        refreshLabels();
        return this;
    }

    @Override
    protected void onLayoutChanged() {
        super.onLayoutChanged();
        boolean compact = getSizeWidth() < 280 || getSizeHeight() < 122;
        if (compact != hasClass("compact-board")) {
            if (compact) addClass("compact-board");
            else removeClass("compact-board");
        }
    }

    private void updateView(float mouseX, float mouseY) {
        var client = Minecraft.getInstance();
        if (!client.isWindowActive() || GLFW.glfwGetMouseButton(client.getWindow().getWindow(), viewButton) != GLFW.GLFW_PRESS) {
            viewButton = -1;
            return;
        }
        if (viewButton == GLFW.GLFW_MOUSE_BUTTON_LEFT) camera.orbit(mouseX - dragX, mouseY - dragY);
        else camera.pan(mouseX - dragX, mouseY - dragY, canvas.getSizeWidth(), canvas.getSizeHeight());
        dragX = mouseX;
        dragY = mouseY;
    }

    private static Button button(String key, Runnable action) {
        var button = new Button().setText(Texts.component(key));
        button.setOnClick(event -> { if (event.button == 0) action.run(); });
        return button;
    }

    public void refreshLabels() {
        elevation.setText(Texts.component("srps.energy_path.elevation", layer));
        count.setText(Texts.component("srps.energy_path.count", points.size()));
        refreshGuide();
        cost.setText(Texts.component("srps.energy_path.extra_cost", turnCost));
    }

    private void refreshGuide() {
        guide.setText(shortened ? Texts.component("srps.energy_path.legacy_draft")
            : Texts.component("srps.energy_path.guide", PathKeyHints.pageShift()));
    }

    private int lastTurnCost() {
        int n = points.size();
        Vec3 start = node(n - 1);
        Vec3 incoming = n == 1 ? new Vec3(0, 0, 1) : start.subtract(node(n - 2));
        return EnergyFlightPath.turnCost(incoming, points.getLast().subtract(start));
    }

    private Vector2f pointer() {
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        float x = (float) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        float y = (float) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        var local = new Matrix4f(getModularUI().getLastDrawPose()).invert().transformPosition(new Vector3f(x, y, 0));
        return canvas.worldToLocalLayoutOffset(new Vector2f(local.x, local.y));
    }

    private void trackPen(Vector2f mouse) {
        var client = Minecraft.getInstance();
        if (!client.isWindowActive() || GLFW.glfwGetMouseButton(client.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            penDown = false;
            return;
        }
        samplePen(mouse);
    }

    private void samplePen(Vector2f mouse) {
        if (!moved && press.distanceSquared(mouse) < 1) return;
        moved = true;
        if (movingPoint >= 0 && movingPoint + 1 >= points.size()) {
            penDown = false;
            return;
        }
        int plane = movingPoint < 0 ? layer : (int) points.get(movingPoint).y;
        cursor = pick(mouse.add(grabOffset), plane);
        if (movingPoint < 0) append(cursor);
        else movePoint(cursor);
    }

    private void append(Vec3 point) {
        if (point == null || !grid.append(point)) return;
        turnCost += lastTurnCost();
        refreshLabels();
    }

    private void movePoint(Vec3 point) {
        if (point == null || !grid.moveInterior(movingPoint, point)) return;
        turnCost = draftPath().extraCostPercent();
        refreshLabels();
    }

    private int hitNode(Vector2f mouse) {
        float endDistance = nodeScreen(points.size()).distanceSquared(mouse);
        if (endDistance <= NODE_REACH * NODE_REACH) return points.size();
        int hit = endDistance <= END_REACH * END_REACH ? points.size() : -1;
        float nearest = Math.min(endDistance, NODE_REACH * NODE_REACH);
        for (int i = points.size() - 1; i >= 0; i--) {
            float distance = nodeScreen(i).distanceSquared(mouse);
            if (distance < nearest) {
                nearest = distance;
                hit = i;
            }
        }
        return hit;
    }

    private Vec3 node(int index) {
        return index == 0 ? Vec3.ZERO : points.get(index - 1);
    }

    private Vector2f nodeScreen(int index) {
        float width = canvas.getSizeWidth(), height = canvas.getSizeHeight();
        return screen(node(index), width / 2, height / 2, camera.scale(width, height));
    }

    private void updateCursor(UIEvent event) {
        cursor = null;
        if (viewButton >= 0) return;
        var mouse = localMouse(event);
        int hit = hitNode(mouse);
        if (Screen.hasShiftDown()) cursor = connectionPoint(mouse, hit);
        else if (hit >= 0) cursor = node(hit);
    }

    private Vector2f localMouse(UIEvent event) {
        return canvas.worldToLocalLayoutOffset(new Vector2f(event.x, event.y));
    }

    private Vec3 connectionPoint(Vector2f mouse, int hit) {
        return hit >= 0 && nodeScreen(hit).distance(mouse) <= NODE_REACH
            ? EnergyFlightPath.snapToGrid(node(hit)) : pick(mouse, layer);
    }

    private Vec3 pick(Vector2f mouse, int plane) {
        float width = canvas.getSizeWidth(), height = canvas.getSizeHeight();
        if (mouse.x < 0 || mouse.y < 0 || mouse.x > width || mouse.y > height) return null;
        var point = camera.onPlane(mouse, width, height, plane);
        return EnergyPathGrid.contains(point) ? EnergyFlightPath.snapToGrid(point) : null;
    }

    private void draw(GuiGraphics graphics, float x, float y, float width, float height) {
        float scale = camera.scale(width, height);
        float cx = x + width / 2, cy = y + height / 2;
        int grid = PathUiSkin.color("port", 0x536B7D);
        int accent = 0xFF000000 | PathUiSkin.color("port_selected", 0xD5B77B);
        int bright = 0xFF000000 | PathUiSkin.color("wire_normal", 0xE4EFF5);
        for (int i = -EXTENT; i <= EXTENT; i++) {
            int color = (i == 0 ? 0xFF000000 : 0x66000000) | grid;
            line(graphics, new Vec3(i, layer, -EXTENT), new Vec3(i, layer, EXTENT), cx, cy, scale, color, 0.45F);
            line(graphics, new Vec3(-EXTENT, layer, i), new Vec3(EXTENT, layer, i), cx, cy, scale, color, 0.45F);
        }
        line(graphics, new Vec3(0, -EXTENT, 0), new Vec3(0, EXTENT, 0), cx, cy, scale, grid | 0x99000000, 0.5F);
        var forward = screen(new Vec3(0, layer, EXTENT), cx, cy, scale);
        var font = Minecraft.getInstance().font;
        var caption = Texts.component(frame() == Frame.RELATIVE ? "srps.energy_path.south" : "srps.energy_path.forward");
        graphics.pose().pushPose();
        graphics.pose().translate(forward.x, forward.y, 0);
        graphics.pose().scale(0.7F, 0.7F, 1);
        graphics.drawString(font, caption, -font.width(caption) / 2, -font.lineHeight, bright, false);
        graphics.pose().popPose();
        var origin = screen(Vec3.ZERO, cx, cy, scale);
        var previous = origin;
        for (var point : points) {
            var dot = screen(point, cx, cy, scale);
            PathVisuals.line(graphics, previous.x, previous.y, dot.x, dot.y, 0.9F, accent);
            previous = dot;
        }
        PathVisuals.rect(graphics, origin.x - 1.5F, origin.y - 1.5F, 3, 3, bright);
        PathVisuals.arc(graphics, previous.x, previous.y, 3.3F, 0, 360, 0.65F, bright);
        if (cursor != null) {
            var dot = screen(cursor, cx, cy, scale);
            PathVisuals.rect(graphics, dot.x - 1, dot.y - 1, 2, 2, bright);
        }
    }

    private Vector2f screen(Vec3 point, float cx, float cy, float scale) {
        return camera.project(point, layer).mul(scale).add(cx, cy);
    }

    private void line(GuiGraphics graphics, Vec3 a, Vec3 b, float cx, float cy, float scale, int color, float width) {
        var start = screen(a, cx, cy, scale);
        var end = screen(b, cx, cy, scale);
        PathVisuals.line(graphics, start.x, start.y, end.x, end.y, width, color);
    }
}
