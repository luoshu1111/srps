package net.luoshu.srps.neoforge.client.ui;

import org.joml.Vector3f;

// 验证星系投影边界、任意命途数量与暂停时钟。
public final class PathGalaxyChecks {
    public static void run() {
        if (PathGalaxy.advance(3, false) != 0 || PathGalaxy.advance(3, true) != .1
            || PathGalaxy.advance(-1, true) != 0) throw new AssertionError("Galaxy clock must pause and clamp stalls");
        var point = new Vector3f();
        for (int count : new int[]{1, 2, 9, 16, 24}) {
            for (float width : new float[]{220, 394, 624}) for (float height : new float[]{145, 260}) {
                for (int frame = 0; frame < 120; frame++) for (int i = 0; i < count; i++) {
                    PathGalaxy.nodePosition(width, height, i, count, frame * Math.PI / 60, point);
                    if (!point.isFinite() || point.x - 27 * point.z < 0 || point.x + 27 * point.z > width
                        || point.y - 23 * point.z < 0 || point.y + 23 * point.z > height)
                        throw new AssertionError("Projected path escaped the canvas: " + point);
                }
            }
        }
        PathGalaxy.project(394, 180, 1, Math.PI / 2, 0, point);
        float front = point.z;
        PathGalaxy.project(394, 180, 1, -Math.PI / 2, 0, point);
        if (front <= point.z) throw new AssertionError("Near paths must be larger than distant paths");
    }
}
