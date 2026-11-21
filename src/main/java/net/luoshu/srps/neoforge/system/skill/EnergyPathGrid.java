package net.luoshu.srps.neoforge.system.skill;

import com.google.common.math.IntMath;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.world.phys.Vec3;

public final class EnergyPathGrid {
    private final ArrayList<Vec3> points = new ArrayList<>();
    private final List<Vec3> view = Collections.unmodifiableList(points);
    private final HashMap<Line, TreeMap<Integer, Integer>> occupied = new HashMap<>();

    public List<Vec3> points() {
        return view;
    }

    public static boolean contains(Vec3 point) {
        int limit = EnergyFlightPath.EXTENT;
        return Math.abs(point.x) <= limit && Math.abs(point.y) <= limit && Math.abs(point.z) <= limit;
    }

    public boolean appendPath(EnergyFlightPath path) {
        for (var point : path.points()) {
            if (!append(point)) return false;
        }
        return true;
    }

    public boolean append(Vec3 point) {
        Vec3 start = points.isEmpty() ? Vec3.ZERO : points.getLast();
        if (!editablePoint(point) || start.distanceToSqr(point) == 0) return false;
        var segment = Segment.between(start, point);
        if (!reserve(segment)) return false;
        points.add(point);
        return true;
    }

    public void removeLast() {
        Vec3 end = points.removeLast();
        release(Segment.between(points.isEmpty() ? Vec3.ZERO : points.getLast(), end));
    }

    public boolean moveInterior(int index, Vec3 point) {
        Vec3 old = points.get(index);
        Vec3 before = index == 0 ? Vec3.ZERO : points.get(index - 1);
        Vec3 after = points.get(index + 1);
        if (!editablePoint(point) || point.distanceToSqr(old) == 0 || point.distanceToSqr(before) == 0
            || point.distanceToSqr(after) == 0) return false;
        var oldIn = Segment.between(before, old);
        var oldOut = Segment.between(old, after);
        release(oldIn);
        release(oldOut);
        var newIn = Segment.between(before, point);
        if (reserve(newIn)) {
            if (reserve(Segment.between(point, after))) {
                points.set(index, point);
                return true;
            }
            release(newIn);
        }
        reserve(oldIn);
        reserve(oldOut);
        return false;
    }

    private static boolean editablePoint(Vec3 point) {
        return contains(point) && point.y == Math.rint(point.y)
            && EnergyFlightPath.representable(point.x) && EnergyFlightPath.representable(point.z);
    }

    private boolean reserve(Segment segment) {
        var intervals = occupied.computeIfAbsent(segment.line, key -> new TreeMap<>());
        var previous = intervals.lowerEntry(segment.end);
        if (previous != null && previous.getValue() > segment.start) return false;
        intervals.put(segment.start, segment.end);
        return true;
    }

    private void release(Segment segment) {
        var intervals = occupied.get(segment.line);
        intervals.remove(segment.start);
        if (intervals.isEmpty()) occupied.remove(segment.line);
    }

    private record Line(int dx, int dy, int dz, int momentX, int momentY, int momentZ) {}

    private record Segment(Line line, int start, int end) {
        static Segment between(Vec3 a, Vec3 b) {
            int x = EnergyFlightPath.pack(a.x), y = EnergyFlightPath.pack(a.y), z = EnergyFlightPath.pack(a.z);
            int dx = EnergyFlightPath.pack(b.x) - x, dy = EnergyFlightPath.pack(b.y) - y, dz = EnergyFlightPath.pack(b.z) - z;
            int delta = dx != 0 ? dx : dy != 0 ? dy : dz;
            int start = dx != 0 ? x : dy != 0 ? y : z;
            int end = start + delta;
            int divisor = Integer.signum(delta) * IntMath.gcd(Math.abs(dx), IntMath.gcd(Math.abs(dy), Math.abs(dz)));
            dx /= divisor;
            dy /= divisor;
            dz /= divisor;
            var line = new Line(dx, dy, dz, y * dz - z * dy, z * dx - x * dz, x * dy - y * dx);
            return new Segment(line, Math.min(start, end), Math.max(start, end));
        }
    }
}
