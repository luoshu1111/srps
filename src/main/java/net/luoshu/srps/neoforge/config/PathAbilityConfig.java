package net.luoshu.srps.neoforge.config;

import net.neoforged.neoforge.common.ModConfigSpec;

// 服务端统一配置节点相性与接口费用。
public final class PathAbilityConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue MISMATCH_PERCENT;
    public static final ModConfigSpec.DoubleValue CONFLICT_PERCENT;
    public static final ModConfigSpec.DoubleValue SKILL_TIER_EXTRA_COST;
    public static final ModConfigSpec.IntValue INTERFACE_CAPACITY_LIMIT;
    static {
        var builder=new ModConfigSpec.Builder();
        builder.comment("命途模拟 · 能力节点设置 / Ability node settings").translation("srps.config.abilityNodes").push("abilityNodes");
        MISMATCH_PERCENT=builder.comment("不良相性节点费用增加百分比，30 表示增加30%，0 表示关闭。")
            .translation("srps.config.affinityMismatchPercent").defineInRange("affinityMismatchPercent",30.0,0.0,1000.0);
        CONFLICT_PERCENT=builder.comment("冲突相性节点费用增加百分比，80 表示增加80%，0 表示关闭。")
            .translation("srps.config.affinityConflictPercent").defineInRange("affinityConflictPercent",80.0,0.0,1000.0);
        INTERFACE_CAPACITY_LIMIT=builder.comment("接口费用上限：仅20级首个接口赠送最多12点，后续接口从0开始；20～100级升级与命途成长分支恰好补满五个接口。配置降低时退还多购的命途点数。")
            .translation("srps.config.interfaceCapacityLimit").defineInRange("interfaceCapacityLimit",30,1,1000);
        SKILL_TIER_EXTRA_COST=builder.comment("动作强度从100%升至120%的首档附加费用，后续每档的增量为前档的1.6倍；第5档为100%，附加费用不乘相性倍率。")
            .translation("srps.config.skillTierExtraCost").defineInRange("skillTierExtraCost",.5,0.0,1000.0);
        builder.pop();SPEC=builder.build();
    }
    private PathAbilityConfig() {}
    public static int interfaceCapacityLimit() {return SPEC.isLoaded()?INTERFACE_CAPACITY_LIMIT.get():INTERFACE_CAPACITY_LIMIT.getDefault();}
    public static double mismatchPercent() {return SPEC.isLoaded()?MISMATCH_PERCENT.get():MISMATCH_PERCENT.getDefault();}
    public static double conflictPercent() {return SPEC.isLoaded()?CONFLICT_PERCENT.get():CONFLICT_PERCENT.getDefault();}
    public static double skillTierExtraCost() {return SPEC.isLoaded()?SKILL_TIER_EXTRA_COST.get():SKILL_TIER_EXTRA_COST.getDefault();}
}
