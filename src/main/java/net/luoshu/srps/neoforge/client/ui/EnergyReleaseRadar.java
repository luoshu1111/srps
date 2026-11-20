package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.util.function.ObjDoubleConsumer;
import java.util.function.ToDoubleFunction;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector2f;

public final class EnergyReleaseRadar {
    private static final Axis[] AXES = Axis.values();
    private static final float DEFAULT_POSITION = 0.25F;
    private static final float CENTER_CLEARANCE = 0.07F;
    private static final Vector2f[] DIRECTIONS = new Vector2f[AXES.length];

    static {
        for (int i = 0; i < AXES.length; i++) {
            double angle = -Math.PI / 2 + i * 2 * Math.PI / AXES.length;
            DIRECTIONS[i] = new Vector2f((float) Math.cos(angle), (float) Math.sin(angle));
        }
    }

    private EnergyReleaseRadar() {}

    public static void install(UIElement chart, ToDoubleFunction<Axis> value, ObjDoubleConsumer<Axis> edit) {
        Axis[] dragging = {null};
        chart.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button != 0) return;
            var mouse = chart.worldToLocalLayoutOffset(new Vector2f(event.x, event.y));
            var center = new Vector2f(chart.getSizeWidth() / 2, chart.getSizeHeight() / 2);
            float radius = radius(chart.getSizeWidth(), chart.getSizeHeight());
            float best = 49;
            for (var axis : AXES) {
                var vertex = point(center, axis, radius, fraction(axis, value.applyAsDouble(axis)));
                float distance = mouse.distanceSquared(vertex);
                if (distance < best) {
                    dragging[0] = axis;
                    best = distance;
                }
            }
            if (dragging[0] != null) {
                event.stopPropagation();
                chart.startDrag(dragging[0], null);
            }
        });
        chart.addEventListener(UIEvents.DRAG_SOURCE_UPDATE, event -> {
            var axis = dragging[0];
            if (axis == null || event.dragHandler.draggingObject != axis) return;
            var mouse = chart.worldToLocalLayoutOffset(new Vector2f(event.x, event.y))
                .sub(chart.getSizeWidth() / 2, chart.getSizeHeight() / 2);
            float fraction = Math.clamp(mouse.dot(DIRECTIONS[axis.ordinal()]) / radius(chart.getSizeWidth(), chart.getSizeHeight()), 0, 1);
            if (axis == Axis.FREQUENCY) {
                edit.accept(axis, Math.clamp(Math.round(fraction * (float) axis.max), 1, (int) axis.max));
                return;
            }
            double baseline = EnergyReleaseSettings.DEFAULT.value(axis);
            double number = fraction <= DEFAULT_POSITION
                ? baseline * Math.max(0, fraction - CENTER_CLEARANCE) / (DEFAULT_POSITION - CENTER_CLEARANCE)
                : baseline + (axis.max - baseline) * (fraction - DEFAULT_POSITION) / (1 - DEFAULT_POSITION);
            edit.accept(axis, Math.clamp(Math.round(number * 100) / 100.0, axis.min, axis.max));
        });
        chart.addEventListener(UIEvents.DRAG_END, event -> dragging[0] = null);

        chart.style(style -> style.overlayTexture((graphics, mouseX, mouseY, x, y, width, height, partialTick) -> {
            var center = new Vector2f(x + width / 2, y + height / 2);
            float radius = radius(width, height);
            int grid = 0xFF000000 | PathUiSkin.color("port", 0x536B7D);
            int accent = 0xFF000000 | PathUiSkin.color("port_selected", 0xD5B77B);
            int text = 0xFF000000 | PathUiSkin.color("wire_normal", 0xE4EFF5);
            var vertices = new Vector2f[AXES.length];
            for (int i = 0; i < AXES.length; i++) {
                var axis = AXES[i];
                var next = AXES[(i + 1) % AXES.length];
                var outer = point(center, axis, radius, 1);
                line(graphics, center, outer, grid, 0.35F);
                for (int ring = 1; ring <= 4; ring++) {
                    float level = ring / 4F;
                    line(graphics, point(center, axis, radius, level), point(center, next, radius, level), grid, 0.35F);
                }
                vertices[i] = point(center, axis, radius, fraction(axis, value.applyAsDouble(axis)));
            }
            var buffer = graphics.bufferSource().getBuffer(RenderType.guiOverlay());
            var pose = graphics.pose().last().pose();
            int centerFill = (accent & 0xFFFFFF) | 0x38000000;
            int edgeFill = (accent & 0xFFFFFF) | 0x70000000;
            for (int i = 0; i < AXES.length; i++) {
                var a = vertices[i];
                var b = vertices[(i + 1) % AXES.length];
                buffer.addVertex(pose, center.x, center.y, 0).setColor(centerFill);
                buffer.addVertex(pose, b.x, b.y, 0).setColor(edgeFill);
                buffer.addVertex(pose, a.x, a.y, 0).setColor(edgeFill);
                buffer.addVertex(pose, a.x, a.y, 0).setColor(edgeFill);
                PathVisuals.lineVertices(buffer, pose, a.x, a.y, b.x, b.y, 0.65F, accent, accent);
            }
            if (!PathUiSkin.reducedMotion()) {
                float head = (float) (PathVisuals.time() * 1.25 % AXES.length);
                float tail = head - 0.7F;
                for (int edge = (int) Math.floor(tail); edge <= (int) head; edge++) {
                    var a = vertices[Math.floorMod(edge, AXES.length)];
                    var b = vertices[(edge + 1) % AXES.length];
                    float start = Math.max(0, tail - edge);
                    float end = Math.min(1, head - edge);
                    int startAlpha = Math.round(255 * (edge + start - tail) / 0.7F);
                    int endAlpha = Math.round(255 * (edge + end - tail) / 0.7F);
                    PathVisuals.lineVertices(buffer, pose,
                        a.x + (b.x - a.x) * start, a.y + (b.y - a.y) * start,
                        a.x + (b.x - a.x) * end, a.y + (b.y - a.y) * end, 0.9F,
                        startAlpha << 24 | text & 0xFFFFFF, endAlpha << 24 | text & 0xFFFFFF);
                }
            }
            for (int i = 0; i < AXES.length; i++) {
                var axis = AXES[i];
                var vertex = vertices[i];
                int handle = dragging[0] == axis ? text : accent;
                graphics.fill(Math.round(vertex.x) - 2, Math.round(vertex.y) - 2,
                    Math.round(vertex.x) + 3, Math.round(vertex.y) + 3, handle);
                var label = point(center, axis, radius + 8, 1);
                var font = Minecraft.getInstance().font;
                var caption = Texts.component(axis.label());
                float labelWidth = font.width(caption) * 0.8F;
                float directionX = DIRECTIONS[i].x;
                float left = Math.abs(directionX) < 0.01F ? label.x - labelWidth / 2
                    : directionX < 0 ? label.x - labelWidth : label.x;
                left = Math.clamp(left, x + 2, Math.max(x + 2, x + width - labelWidth - 2));
                graphics.pose().pushPose();
                graphics.pose().translate(left, label.y, 0);
                graphics.pose().scale(0.8F, 0.8F, 1);
                graphics.drawString(font, caption, 0, -4, text, false);
                graphics.pose().popPose();
            }
        }));
    }

    private static float radius(float width, float height) {
        return Math.max(4, Math.min(width / 2 - 45, height / 2 - 18));
    }

    private static float fraction(Axis axis, double value) {
        if (axis == Axis.FREQUENCY) return (float) (value / axis.max);
        double baseline = EnergyReleaseSettings.DEFAULT.value(axis);
        return value <= baseline ? CENTER_CLEARANCE + (float) ((DEFAULT_POSITION - CENTER_CLEARANCE) * value / baseline)
            : DEFAULT_POSITION + (1 - DEFAULT_POSITION) * (float) ((value - baseline) / (axis.max - baseline));
    }

    private static Vector2f point(Vector2f center, Axis axis, float radius, float fraction) {
        return new Vector2f(DIRECTIONS[axis.ordinal()]).mul(radius * fraction).add(center);
    }

    private static void line(net.minecraft.client.gui.GuiGraphics graphics, Vector2f a, Vector2f b, int color, float width) {
        PathVisuals.line(graphics, a.x, a.y, b.x, b.y, width, color);
    }
}
