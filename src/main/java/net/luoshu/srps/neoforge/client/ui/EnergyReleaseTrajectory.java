package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Vector2f;

public final class EnergyReleaseTrajectory {
    private static final float AIR_DRAG = 0.99F;
    private static final double REFERENCE_GRAVITY = 0.03;
    private final List<Vector2f> samples = new ArrayList<>();
    private List<Vector2f> projectedPath = List.of();
    private final EnergyBoardCamera camera = new EnergyBoardCamera();
    private final EnergyReleaseSection section = new EnergyReleaseSection(camera);
    private final List<Double> pathDistances = new ArrayList<>();
    private EnergyReleaseSettings settings;

    private EnergyReleaseTrajectory() {}

    static List<Vector2f> iconPath(EnergyReleaseSettings settings) {
        var plot = new EnergyReleaseTrajectory();
        plot.update(settings);
        if (plot.projectedPath.isEmpty()) return List.of(new Vector2f(-0.5F, 0), new Vector2f(0.5F, 0));
        float left = 0, right = 0, top = 0, bottom = 0;
        for (var point : plot.projectedPath) {
            left = Math.min(left, point.x);
            right = Math.max(right, point.x);
            top = Math.min(top, point.y);
            bottom = Math.max(bottom, point.y);
        }
        float size = Math.max(0.01F, Math.max(right - left, bottom - top));
        for (var point : plot.projectedPath) point.sub((left + right) / 2, (top + bottom) / 2).div(size);
        return plot.projectedPath;
    }

    public EnergyReleaseTrajectory(UIElement canvas, UIElement diameterGauge) {
        canvas.style(style -> style.overlayTexture((graphics, mx, my, x, y, width, height, partialTick) ->
            draw(graphics, x, y, width, height)));
        diameterGauge.style(style -> style.overlayTexture((graphics, mx, my, x, y, width, height, partialTick) -> {
            if (settings == null || width < 4) return;
            float half = (width - 4) / 2;
            float cx = x + width / 2, cy = y + height / 2;
            float span = (float) (half * settings.radius() / EnergyReleaseSettings.Axis.RADIUS.max);
            int track = 0xFF000000 | PathUiSkin.color("port", 0x536B7D);
            int gold = 0xFF000000 | PathUiSkin.color("port_selected", 0xD5B77B);
            PathVisuals.line(graphics, cx - half, cy, cx + half, cy, 0.35F, track);
            PathVisuals.line(graphics, cx - span, cy, cx + span, cy, 0.85F, gold);
            PathVisuals.rect(graphics, cx - 0.5F, cy - 1, 1, 2, gold);
        }));
    }

    public double update(EnergyReleaseSettings next) {
        settings = next;
        samples.clear();
        samples.add(new Vector2f());
        double speed = (float) next.speed();
        double distance = 0, drop = 0, fallSpeed = 0;
        int ticks = 0;
        do {
            distance += speed;
            drop += fallSpeed;
            samples.add(new Vector2f((float) distance, (float) drop));
            speed *= AIR_DRAG;
            fallSpeed = fallSpeed * AIR_DRAG + REFERENCE_GRAVITY;
            ticks++;
        } while (EnergyReleaseSettings.remainingEnergy(next.energy(), next.strength(), ticks) > next.strength());
        pathDistances.clear();
        if (next.path().points().isEmpty()) {
            projectedPath = List.of();
        } else {
            var points = next.path().airPreview(distance);
            projectedPath = points.stream().map(point -> camera.project(point, 0)).toList();
            double traveled = 0;
            pathDistances.add(traveled);
            for (int i = 1; i < points.size(); i++) {
                traveled += points.get(i).distanceTo(points.get(i - 1));
                pathDistances.add(traveled);
            }
        }
        return distance;
    }

    private void draw(GuiGraphics graphics, float x, float y, float width, float height) {
        if (samples.isEmpty() || width <= 10 || height <= 8) return;
        if (!projectedPath.isEmpty()) {
            drawPath(graphics, x, y, width, height);
            return;
        }
        float range = samples.getLast().x;
        float span = Math.max(4, Math.scalb(1F, Math.getExponent(range) + 1));
        float scale = (width - 10) / span;
        scale = Math.min(scale, (float) ((height - 8) * 0.45 / EnergyReleaseSettings.Axis.RADIUS.max));
        float radius = (float) settings.radius() * scale;
        float start = x + 5, end = start + range * scale;
        float axis = y + height * 0.5F;
        int gold = 0xFF000000 | PathUiSkin.color("port_selected", 0xD5B77B);
        int silver = 0xFF000000 | PathUiSkin.color("wire_normal", 0xE4EFF5);
        if (radius > 0) {
            PathVisuals.rect(graphics, start, axis - radius, end - start, radius * 2, 0x33000000 | (gold & 0xFFFFFF));
            PathVisuals.line(graphics, start, axis - radius, end, axis - radius, 0.4F, gold);
            PathVisuals.line(graphics, start, axis + radius, end, axis + radius, 0.4F, gold);
            PathVisuals.line(graphics, end, axis - radius, end, axis + radius, 0.4F, gold);
        }
        drawGravityGuide(graphics, start, axis, scale, y + height - 2, silver);
        PathVisuals.line(graphics, start, axis, end, axis, 0.55F, gold);
        PathVisuals.rect(graphics, end - 1, axis - 1, 2, 2, gold);

        int particles = (int) settings.frequency();
        int ticks = samples.size() - 1;
        double phase = PathUiSkin.reducedMotion() ? 0.5 : PathVisuals.time() * 20 / Math.max(ticks, 16);
        for (int i = 0; i < particles; i++) {
            double offsetPhase = phase + (double) i / particles;
            double tick = (offsetPhase - Math.floor(offsetPhase)) * ticks;
            int index = (int) tick;
            float travel = Mth.lerp((float) (tick - index), samples.get(index).x, samples.get(index + 1).x);
            float offset = particles == 1 ? 0 : radius * (2F * i / (particles - 1) - 1);
            PathVisuals.rect(graphics, start + travel * scale - 0.8F, axis + offset - 0.8F, 1.6F, 1.6F, silver);
        }
    }

    private void drawPath(GuiGraphics graphics, float x, float y, float width, float height) {
        float minX = 0, minY = 0, maxX = 0, maxY = 0;
        for (var point : projectedPath) {
            minX = Math.min(minX, point.x);
            minY = Math.min(minY, point.y);
            maxX = Math.max(maxX, point.x);
            maxY = Math.max(maxY, point.y);
        }
        float maxRadius = (float) EnergyReleaseSettings.Axis.RADIUS.max;
        float scale = Math.min((width - 8) / (maxX - minX + 2 * section.halfWidth(maxRadius)),
            (height - 8) / (maxY - minY + 2 * section.halfHeight(maxRadius)));
        float cx = x + (width - (minX + maxX) * scale) / 2;
        float cy = y + (height - (minY + maxY) * scale) / 2;
        int gold = 0xFF000000 | PathUiSkin.color("port_selected", 0xD5B77B);
        int silver = 0xFF000000 | PathUiSkin.color("wire_normal", 0xE4EFF5);
        float radius = (float) settings.radius() * scale;
        int boundary = (gold & 0xFFFFFF) | 0xAA000000;
        section.ring(graphics, cx, cy, radius, boundary);
        int ticks = samples.size() - 1;
        double time = PathUiSkin.reducedMotion() ? ticks * 0.5 : PathVisuals.time() * 20 % ticks;
        double travel = Mth.lerp(time % 1, samples.get((int) time).x, samples.get((int) time + 1).x);
        for (int i = 1; i < projectedPath.size(); i++) {
            var from = projectedPath.get(i - 1);
            var to = projectedPath.get(i);
            float x0 = cx + from.x * scale, y0 = cy + from.y * scale;
            float x1 = cx + to.x * scale, y1 = cy + to.y * scale;
            section.edges(graphics, x0, y0, x1, y1, radius, boundary);
            PathVisuals.line(graphics, x0, y0, x1, y1, 0.7F, gold);
            if (i == projectedPath.size() - 1) section.ring(graphics, x1, y1, radius, boundary);
            double start = pathDistances.get(i - 1), end = pathDistances.get(i);
            if (travel >= start && travel < end) {
                var marker = from.lerp(to, (float) ((travel - start) / (end - start)), new Vector2f());
                PathVisuals.rect(graphics, cx + marker.x * scale - 1, cy + marker.y * scale - 1, 2, 2, silver);
            }
        }
        PathVisuals.rect(graphics, cx - 1, cy - 1, 2, 2, silver);
    }

    private void drawGravityGuide(GuiGraphics graphics, float x, float y, float scale, float bottom, int color) {
        float traveled = 0;
        for (int i = 1; i < samples.size(); i++) {
            var from = samples.get(i - 1);
            var to = samples.get(i);
            float x0 = x + from.x * scale, y0 = y + from.y * scale;
            if (y0 >= bottom) break;
            float dx = (to.x - from.x) * scale, dy = (to.y - from.y) * scale;
            float length = (float) Math.hypot(dx, dy);
            if (length == 0) continue;
            float visible = dy > bottom - y0 ? length * (bottom - y0) / dy : length;
            float dash = -(traveled % 5);
            for (; dash < visible; dash += 5) {
                float a = Math.max(0, dash) / length, b = Math.min(visible, dash + 3) / length;
                if (b > a) PathVisuals.line(graphics, x0 + a * dx, y0 + a * dy, x0 + b * dx, y0 + b * dy, 0.35F, color);
            }
            traveled += length;
        }
    }
}
