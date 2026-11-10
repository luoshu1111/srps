package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.world.entity.Entity;

// 按指定命途增加或扣除实体的命途点数。
public final class PathEXPManager {
    private PathEXPManager() {}

    public static PathProgress change(Entity entity, PathType path, double amount) {
        PathData.addPathExp(entity, path, amount);
        return PathData.get(entity).progress(path);
    }

    public static PathProgress increase(Entity entity, PathType path, double amount) {
        requireNonNegative(amount);
        return change(entity, path, amount);
    }

    public static PathProgress decrease(Entity entity, PathType path, double amount) {
        requireNonNegative(amount);
        return change(entity, path, -amount);
    }

    private static void requireNonNegative(double amount) {
        if (!Double.isFinite(amount) || amount < 0) {
            throw new IllegalArgumentException("amount must be finite and non-negative");
        }
    }
}
