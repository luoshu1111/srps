package net.luoshu.srps.neoforge.ui;

import net.neoforged.neoforge.common.ModConfigSpec;

// 命途界面的客户端尺寸偏好，与原版界面缩放共同生效。
public final class PathUiConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue SCALE;
    static {
        var builder=new ModConfigSpec.Builder();
        SCALE=builder.comment("命途 UI 尺寸倍率，与原版界面尺寸叠加。1.0保留界面尺寸5的原布局（窗口不支持5时使用可用上限）；超出窗口时使用原生滚动条。重新打开界面生效。")
            .defineInRange("pathUiScale",1.0,0.5,2.0);
        SPEC=builder.build();
    }
    private PathUiConfig() {}
}
