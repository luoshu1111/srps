package net.luoshu.srps.neoforge.ui.common;

import net.neoforged.neoforge.common.ModConfigSpec;

// 命途界面的客户端尺寸偏好，与原版界面缩放共同生效。
public final class PathUiConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue SCALE;
    public static final ModConfigSpec.DoubleValue SUB_UI_SCALE;
    static {
        var builder=new ModConfigSpec.Builder();
        SCALE=builder.defineInRange("pathUiScale",1.0,0.5,2.0);
        SUB_UI_SCALE=builder.defineInRange("subUiScale",1.0,0.25,2.0);
        SPEC=builder.build();
    }
    private PathUiConfig() {}
}
