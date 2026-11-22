package net.luoshu.srps.neoforge.client.ui;

import org.joml.Vector3f;

public final class PathGalaxyChecks {
    public static void run() {
        if (PathGalaxy.advance(3, false) != 0 || PathGalaxy.advance(3, true) != .1
            || PathGalaxy.advance(-1, true) != 0) throw new AssertionError("galaxy_clock_must_pause_and_clamp_stalls");
        var point = new Vector3f();
        if (PathGalaxy.entryProgress(0) != 0 || PathGalaxy.entryProgress(396_000_000L) != .75f
            || PathGalaxy.entryProgress(792_000_000L) != 1 || PathGalaxy.entryProgress(2_000_000_000L) != 1)
            throw new AssertionError("galaxy_entry_must_finish_on_original_schedule");
        var expected = new Vector3f();
        for (int count : new int[]{1, 2, 9, 16, 24}) {
            for (float width : new float[]{220, 394, 624}) for (float height : new float[]{145, 260}) {
                for (int frame = 0; frame < 120; frame++) for (int i = 0; i < count; i++) {
                    PathGalaxy.nodePosition(width, height, i, count, frame * Math.PI / 60, 1, point);
                    if (!point.isFinite() || point.x - 27 * point.z < 0 || point.x + 27 * point.z > width
                        || point.y - 23 * point.z < 0 || point.y + 23 * point.z > height)
                        throw new AssertionError("Projected path escaped the canvas: " + point);
                }
            }
        }
        for (int i = 0; i < 4; i++) {
            PathGalaxy.nodePosition(394, 180, i, 4, 0, 0, point);
            if (!point.equals(197, 90, 1)) throw new AssertionError("galaxy_entry_must_start_at_center");
            for (float entry : new float[]{.25f, .75f, 1}) {
                double angle = -.55 + i * Math.PI / 2 - (1 - entry) * Math.PI / 2;
                PathGalaxy.project(394, 180, entry, angle, 0, expected);
                PathGalaxy.nodePosition(394, 180, i, 4, 0, entry, point);
                if (point.distance(expected) > .0001f) throw new AssertionError("galaxy_entry_orbit_mismatch");
            }
        }
        PathGalaxy.project(394, 180, 1, Math.PI / 2, 0, point);
        float front = point.z;
        PathGalaxy.project(394, 180, 1, -Math.PI / 2, 0, point);
        if (front <= point.z) throw new AssertionError("near_paths_must_be_larger_than_distant_paths");
    }
}
