package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import net.minecraft.server.level.ServerPlayer;

// 消耗平方差成本主动提升命途等级，余额变化不影响已有等级。
public final class PathLeveling {
    private PathLeveling() {}
    public static long nextCost(long level) {
        if (level < 0 || level >= PathProgress.MAX_LEVEL) throw new IllegalArgumentException("命途等级已达到上限");
        return 2 * level + 1;
    }
    public static PathProgress upgrade(PathProgress progress) {
        long cost = nextCost(progress.level());
        if (progress.pathExp() < cost) throw new IllegalArgumentException("命途点数不足：升至" + (progress.level() + 1)
            + "级需要" + cost + "点，当前" + progress.pathExp() + "点");
        return progress.add(-cost).withLevel(progress.level() + 1);
    }
    public static void upgrade(ServerPlayer player, PathType path) {
        path.requireEnabled();
        PathData.set(player, PathData.get(player).withProgress(path, upgrade(PathData.get(player).progress(path))));
    }
}
