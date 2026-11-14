package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.world.entity.Entity;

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
            throw Texts.error("srps.path_e_x_p_manager.text_1");
        }
    }
}
