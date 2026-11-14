package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import net.minecraft.server.level.ServerPlayer;

public final class PathLeveling {
    private PathLeveling() {}
    public static long nextCost(long level) {
        if (level < 0 || level >= PathProgress.MAX_LEVEL) throw Texts.error("srps.path_leveling.text_2");
        return 2 * level + 1;
    }
    public static PathProgress upgrade(PathProgress progress) {
        long cost = nextCost(progress.level());
        if (progress.pathExp() < cost) throw Texts.error("srps.path_leveling.text_1", (progress.level() + 1), cost, progress.pathExp());
        return progress.add(-cost).withLevel(progress.level() + 1);
    }
    public static void upgrade(ServerPlayer player, PathType path) {
        path.requireEnabled();
        PathData.set(player, PathData.get(player).withProgress(path, upgrade(PathData.get(player).progress(path))));
    }
}
