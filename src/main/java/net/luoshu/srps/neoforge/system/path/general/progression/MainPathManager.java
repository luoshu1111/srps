package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import net.minecraft.server.level.ServerPlayer;

// 服务端统一处理主命途选择与放弃。
public final class MainPathManager {
    private MainPathManager() {}
    public static void select(ServerPlayer player, PathType path) {
        path.requireEnabled();
        var state = PathData.get(player);
        var selection = state.selection().select(path);
        PathData.set(player, state.withSelection(selection));
    }
    public static void abandon(ServerPlayer player, PathType path) {
        path.requireEnabled();
        var state = PathData.get(player);
        PathData.set(player, state.withSelection(state.selection().abandon(path)));
    }
}
