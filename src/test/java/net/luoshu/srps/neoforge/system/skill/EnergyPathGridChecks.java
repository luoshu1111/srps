package net.luoshu.srps.neoforge.system.skill;

import java.util.List;
import net.minecraft.world.phys.Vec3;

public final class EnergyPathGridChecks {
    public static void main(String[] args) {
        run();
    }

    public static void run() {
        var grid = new EnergyPathGrid();
        var corner = new Vec3(-8, 8, 8);
        check(grid.append(corner));
        check(!grid.append(Vec3.ZERO) && !grid.append(corner.scale(0.75)));
        for (var outside : List.of(new Vec3(8.01, 0, 0), new Vec3(-8.01, 0, 0), new Vec3(0, 0, 8.01),
            new Vec3(0, 0, -8.01), new Vec3(0, 9, 0), new Vec3(0, -9, 0))) {
            check(!EnergyPathGrid.contains(outside) && !grid.append(outside));
        }
        check(grid.points().equals(List.of(corner)));
        grid.removeLast();
        check(grid.append(corner));

        var edit = new EnergyPathGrid();
        var first = new Vec3(4, 0, 0);
        var second = new Vec3(4, 0, 2);
        var last = new Vec3(2, 0, 0);
        check(edit.append(first) && edit.append(second) && edit.append(last));
        check(!edit.append(new Vec3(-1, 0, 0)) && !edit.append(new Vec3(3.5, 0, 0)));
        check(!edit.moveInterior(1, new Vec3(4, 0, 9)));
        check(!edit.moveInterior(1, new Vec3(6, 0, 0)));
        check(edit.points().equals(List.of(first, second, last)) && !edit.append(second));
        check(edit.moveInterior(1, new Vec3(4, 1, 0)) && edit.append(second));
        edit.removeLast();
        check(edit.append(new Vec3(2, 1, 0)) && edit.append(new Vec3(4, 1, 0)));

        var legacy = new EnergyPathGrid();
        var fraction = new Vec3(1.0 / 256, 0, 1.0 / 256);
        check(!legacy.appendPath(new EnergyFlightPath(List.of(fraction, fraction.scale(4), fraction.scale(2), corner))));
        check(legacy.points().equals(List.of(fraction, fraction.scale(4))));
        check(legacy.append(new Vec3(0, 1, 0)) && legacy.append(Vec3.ZERO));

        var crossing = new EnergyPathGrid();
        check(crossing.append(new Vec3(8, 0, 8)) && crossing.append(new Vec3(0, 0, 8))
            && crossing.append(new Vec3(8, 0, 0)));
        check(crossing.append(new Vec3(8, -8, 0)) && !crossing.append(new Vec3(8, -1, 0)));
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("energy_path_grid");
    }
}
