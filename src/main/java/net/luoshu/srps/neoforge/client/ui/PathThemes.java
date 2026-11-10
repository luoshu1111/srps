package net.luoshu.srps.neoforge.client.ui;

import java.util.Objects;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

// 读取命途定义中的三色主题，供专属节点与技能的状态光效复用。
@OnlyIn(Dist.CLIENT)
public final class PathThemes {
    private PathThemes() {}
    public static net.luoshu.srps.neoforge.system.path.general.PathDefinition.Palette forPath(PathType path) {
        return Objects.requireNonNull(path).definition().palette().orElseThrow(() -> new IllegalArgumentException("未配置命途主题："+path.getSerializedName()));
    }
}
