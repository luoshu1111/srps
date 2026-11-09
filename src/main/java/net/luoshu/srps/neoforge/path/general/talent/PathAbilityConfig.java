package net.luoshu.srps.neoforge.path.general.talent;

import net.neoforged.neoforge.common.ModConfigSpec;

// 服务端统一配置节点相性与技能档位费用。
public final class PathAbilityConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue MISMATCH_PERCENT;
    public static final ModConfigSpec.DoubleValue SKILL_TIER_EXTRA_COST;
    static {
        var builder=new ModConfigSpec.Builder();
        builder.comment("命途模拟 · 能力节点设置 / Ability node settings").translation("srps.config.abilityNodes").push("abilityNodes");
        MISMATCH_PERCENT=builder.comment("不良相性节点额外占用费用的百分比，冲突相性使用两倍增幅；20 表示增加20%，0 表示关闭。仅对已定义概念的命途生效。")
            .translation("srps.config.affinityMismatchPercent").defineInRange("affinityMismatchPercent",20.0,0.0,1000.0);
        SKILL_TIER_EXTRA_COST=builder.comment("技能挡位额外费用：每升一档增加的固定费用，第0档不加费；独立于相性。")
            .translation("srps.config.skillTierExtraCost").defineInRange("skillTierExtraCost",0.5,0.0,100.0);
        builder.pop();SPEC=builder.build();
    }
    private PathAbilityConfig() {}
    public static double skillTierExtraCost() {return SPEC.isLoaded()?SKILL_TIER_EXTRA_COST.get():SKILL_TIER_EXTRA_COST.getDefault();}
    public static double mismatchPercent() {return SPEC.isLoaded()?MISMATCH_PERCENT.get():MISMATCH_PERCENT.getDefault();}
}
