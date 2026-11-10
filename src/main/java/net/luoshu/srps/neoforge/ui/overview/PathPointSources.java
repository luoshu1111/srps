package net.luoshu.srps.neoforge.ui.overview;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.PathType;

// 按实际奖励规则提供九命途点数获取说明。
public final class PathPointSources {
    private PathPointSources() {}

    public static List<String> entries(PathType path) {
        return path.definition().pointSources();
    }

    public static String note(PathType path) {
        return "点数倍率：未选主命途×1，主命途×1.5，其他×0.5。首次奖励按个人记录，各命途可同时获得奖励。"
            + (path == SrpsPaths.NIHILITY ? "点数转化不受倍率影响。" : "");
    }
}
