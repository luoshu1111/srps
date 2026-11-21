package net.luoshu.srps.neoforge.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector2f;

record EnergyReleaseSection(Vector2f right, Vector2f up) {
    EnergyReleaseSection(EnergyBoardCamera camera) {
        this(camera.projectOffset(1, 0, 0), camera.projectOffset(0, 1, 0));
    }

    float halfWidth(float radius) {
        return radius * (float) Math.hypot(right.x, up.x);
    }

    float halfHeight(float radius) {
        return radius * (float) Math.hypot(right.y, up.y);
    }

    void ring(GuiGraphics graphics, float cx, float cy, float radius, int color) {
        if (radius <= 0) return;
        float x = cx + right.x * radius, y = cy + right.y * radius;
        for (int i = 1; i <= 32; i++) {
            double angle = i * (2 * Math.PI / 32);
            float a = (float) Math.cos(angle) * radius, b = (float) Math.sin(angle) * radius;
            float nextX = cx + right.x * a + up.x * b, nextY = cy + right.y * a + up.y * b;
            PathVisuals.line(graphics, x, y, nextX, nextY, 0.45F, color);
            x = nextX;
            y = nextY;
        }
    }

    void edges(GuiGraphics graphics, float x, float y, float endX, float endY, float radius, int color) {
        if (radius <= 0) return;
        float nx = y - endY, ny = endX - x;
        float a = nx * right.x + ny * right.y, b = nx * up.x + ny * up.y;
        float length = (float) Math.hypot(a, b);
        if (length < 1e-6F) return;
        float dx = (right.x * a + up.x * b) * radius / length;
        float dy = (right.y * a + up.y * b) * radius / length;
        PathVisuals.line(graphics, x + dx, y + dy, endX + dx, endY + dy, 0.4F, color);
        PathVisuals.line(graphics, x - dx, y - dy, endX - dx, endY - dy, 0.4F, color);
    }
}
