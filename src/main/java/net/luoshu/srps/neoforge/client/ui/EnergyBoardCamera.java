package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.system.skill.EnergyFlightPath;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;

final class EnergyBoardCamera {
    private static final int EXTENT = EnergyFlightPath.EXTENT;
    private double yaw = Math.PI / 4;
    private double pitch = Math.PI / 6;
    private double zoom = 1;
    private double focusX, focusZ;

    void orbit(float dx, float dy) {
        yaw += dx * 0.018;
        pitch = Math.clamp(pitch + dy * 0.012, Math.toRadians(12), Math.toRadians(82));
    }

    float scale(float width, float height) {
        double diameter = 2 * Math.sqrt(2) * EXTENT;
        return (float) (zoom * Math.max(0.01, Math.min((width - 16) / diameter, (height - 18) / (diameter * 0.65))));
    }

    Vector2f project(Vec3 point, int layer) {
        return projectOffset(point.x - focusX, point.y - layer, point.z - focusZ);
    }

    Vector2f projectOffset(double x, double y, double z) {
        double depth = x * Math.sin(yaw) - z * Math.cos(yaw);
        return new Vector2f((float) (x * Math.cos(yaw) + z * Math.sin(yaw)),
            (float) (depth * Math.sin(pitch) - y * Math.cos(pitch)));
    }

    Vec3 onPlane(Vector2f mouse, float width, float height, int layer) {
        double scale = scale(width, height);
        double horizontal = (mouse.x - width / 2) / scale;
        double depth = (mouse.y - height / 2) / (scale * Math.sin(pitch));
        return new Vec3(focusX + horizontal * Math.cos(yaw) + depth * Math.sin(yaw), layer,
            focusZ + horizontal * Math.sin(yaw) - depth * Math.cos(yaw));
    }

    void zoomAt(Vector2f mouse, float width, float height, int layer, float wheel) {
        var before = onPlane(mouse, width, height, layer);
        zoom = Math.clamp(zoom * Math.pow(1.2, wheel), 0.6, 4.0);
        var after = onPlane(mouse, width, height, layer);
        focusX += before.x - after.x;
        focusZ += before.z - after.z;
    }

    void pan(float dx, float dy, float width, float height) {
        var underCenter = onPlane(new Vector2f(width / 2 - dx, height / 2 - dy), width, height, 0);
        focusX = underCenter.x;
        focusZ = underCenter.z;
    }
}
