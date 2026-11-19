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
            int accent = 0xFF000000 | PathUiSkin.color("slider_fill", 0xD5B77B);
            int text = 0xFF000000 | PathUiSkin.color("slider_handle", 0xE4EFF5);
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
            int fill = (accent & 0xFFFFFF) | 0x36000000;
            for (int i = 0; i < AXES.length; i++) {
                var a = vertices[i];
                var b = vertices[(i + 1) % AXES.length];
                buffer.addVertex(pose, center.x, center.y, 0).setColor(fill);
                buffer.addVertex(pose, a.x, a.y, 0).setColor(fill);
                buffer.addVertex(pose, b.x, b.y, 0).setColor(fill);
                buffer.addVertex(pose, b.x, b.y, 0).setColor(fill);
            }
            for (int i = 0; i < AXES.length; i++) {
                var axis = AXES[i];
                var vertex = vertices[i];
                line(graphics, vertex, vertices[(i + 1) % AXES.length], accent, 0.65F);
                int handle = dragging[0] == axis ? text : accent;
                graphics.fill(Math.round(vertex.x) - 2, Math.round(vertex.y) - 2,
                    Math.round(vertex.x) + 3, Math.round(vertex.y) + 3, handle);
                var label = point(center, axis, radius + 11, 1);
                var font = Minecraft.getInstance().font;
                var caption = Texts.component(axis.label());
                graphics.pose().pushPose();
                graphics.pose().translate(label.x, label.y, 0);
                graphics.pose().scale(0.8F, 0.8F, 1);
                graphics.drawString(font, caption, -font.width(caption) / 2, -4, text, false);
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
