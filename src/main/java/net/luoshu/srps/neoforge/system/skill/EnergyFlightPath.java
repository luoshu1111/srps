package net.luoshu.srps.neoforge.system.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public record EnergyFlightPath(List<Vec3> points) {
    public static final int EXTENT = 8;
    private static final int PRECISION = 256;
    public static final int PERCENT_PER_TURN = 5;
    public static final EnergyFlightPath STRAIGHT = new EnergyFlightPath(List.of());
    private static final Codec<EnergyFlightPath> PACKED = Codec.INT_STREAM.comapFlatMap(stream -> {
        int[] coordinates = stream.toArray();
        if (coordinates.length % 3 != 0) return DataResult.error(() -> "srps.energy_config.invalid_path");
        var points = new ArrayList<Vec3>(coordinates.length / 3);
        for (int i = 0; i < coordinates.length; i += 3) {
            points.add(new Vec3(unpack(coordinates[i]), unpack(coordinates[i + 1]), unpack(coordinates[i + 2])));
        }
        return DataResult.success(new EnergyFlightPath(points));
    }, path -> path.points.stream().flatMapToInt(p -> IntStream.of(pack(p.x), pack(p.y), pack(p.z))));
    public static final Codec<EnergyFlightPath> CODEC = Codec.withAlternative(PACKED, BlockPos.CODEC.listOf(),
        positions -> new EnergyFlightPath(positions.stream().map(Vec3::atLowerCornerOf).toList()))
        .validate(path -> path.valid() ? DataResult.success(path) : DataResult.error(() -> "srps.energy_config.invalid_path"));

    public EnergyFlightPath {
        points = List.copyOf(points);
    }

    private static int pack(double value) { return Math.toIntExact(Math.round(value * PRECISION)); }
    private static double unpack(int value) { return (double) value / PRECISION; }

    public static Vec3 snapToGrid(Vec3 position) {
        return new Vec3(Math.round(position.x), position.y, Math.round(position.z));
    }

    public boolean valid() {
        var previous = Vec3.ZERO;
        for (var p : points) {
            if (p.equals(previous) || !representable(p.x) || !representable(p.z)
                || !(Math.abs(p.y) <= EXTENT && p.y == Math.rint(p.y))) return false;
            previous = p;
        }
        return true;
    }

    private static boolean representable(double value) {
        double fixed = value * PRECISION;
        return fixed >= Integer.MIN_VALUE && fixed <= Integer.MAX_VALUE && fixed == Math.rint(fixed);
    }

    public static int turnCost(Vec3 incoming, Vec3 outgoing) {
        return incoming.dot(outgoing) <= 0 || incoming.cross(outgoing).lengthSqr() != 0 ? PERCENT_PER_TURN : 0;
    }

    public long extraCostPercent() {
        var previous = Vec3.ZERO;
        var heading = new Vec3(0, 0, 1);
        long cost = 0;
        for (var point : points) {
            var step = point.subtract(previous);
            cost += turnCost(heading, step);
            heading = step;
            previous = point;
        }
        return cost;
    }

    public List<Vec3> worldPoints(Vec3 origin, Vec3 right, Vec3 up, Vec3 forward) {
        return points.stream().map(point -> origin.add(right.scale(point.x))
            .add(up.scale(point.y)).add(forward.scale(point.z))).toList();
    }

    public List<Vec3> airPreview(double range) {
        var result = new ArrayList<Vec3>();
        var previous = Vec3.ZERO;
        var direction = new Vec3(0, 0, 1);
        result.add(previous);
        for (var next : points) {
            var delta = next.subtract(previous);
            direction = delta.normalize();
            double length = delta.length();
            if (range <= length) break;
            result.add(next);
            range -= length;
            previous = next;
        }
        result.add(previous.add(direction.scale(range)));
        return result;
    }
}
