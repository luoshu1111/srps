package net.luoshu.srps.neoforge.path.general.talent;

import net.neoforged.neoforge.common.ModConfigSpec;

// 服务端统一配置节点相性与技能档位费用。
public final class PathAbilityConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue MISMATCH_PERCENT;
    public static final ModConfigSpec.DoubleValue SKILL_TIER_EXTRA_COST;
    public static final ModConfigSpec.IntValue INTERFACE_CAPACITY_LIMIT;
    static {
        var builder=new ModConfigSpec.Builder();
        builder.comment("命途模拟 · 能力节点设置 / Ability node settings").translation("srps.config.abilityNodes").push("abilityNodes");
        MISMATCH_PERCENT=builder.comment("不良相性节点额外占用费用的百分比，冲突相性使用两倍增幅；20 表示增加20%，0 表示关闭。仅对已定义概念的命途生效。")
            .translation("srps.config.affinityMismatchPercent").defineInRange("affinityMismatchPercent",20.0,0.0,1000.0);
        SKILL_TIER_EXTRA_COST=builder.comment("技能挡位额外费用：每升一档增加的固定费用，第0档不加费；独立于相性。")
            .translation("srps.config.skillTierExtraCost").defineInRange("skillTierExtraCost",0.5,0.0,100.0);
        INTERFACE_CAPACITY_LIMIT=builder.comment("接口费用上限：仅20级首个接口赠送最多12点，后续接口从0开始；20～100级升级与命途成长分支恰好补满五个接口。配置降低或旧记录超额时退还多购的命途点数。")
            .translation("srps.config.interfaceCapacityLimit").defineInRange("interfaceCapacityLimit",30,1,1000);
        builder.pop();SPEC=builder.build();
    }
    private PathAbilityConfig() {}
    public static int interfaceCapacityLimit() {return SPEC.isLoaded()?INTERFACE_CAPACITY_LIMIT.get():INTERFACE_CAPACITY_LIMIT.getDefault();}
    public static double skillTierExtraCost() {return SPEC.isLoaded()?SKILL_TIER_EXTRA_COST.get():SKILL_TIER_EXTRA_COST.getDefault();}
    public static double mismatchPercent() {return SPEC.isLoaded()?MISMATCH_PERCENT.get():MISMATCH_PERCENT.getDefault();}
}
