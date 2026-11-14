package net.luoshu.srps.neoforge.config;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class PathAbilityConfig {
    public static final int MAX_NODE_LIMIT=256,MAX_EDGE_LIMIT=512;
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue MISMATCH_PERCENT;
    public static final ModConfigSpec.DoubleValue CONFLICT_PERCENT;
    public static final ModConfigSpec.DoubleValue SKILL_TIER_EXTRA_COST;
    public static final ModConfigSpec.IntValue INTERFACE_CAPACITY_LIMIT;
    public static final ModConfigSpec.IntValue NODE_LIMIT;
    public static final ModConfigSpec.IntValue EDGE_LIMIT;
    static {
        var builder=new ModConfigSpec.Builder();
        builder.comment(Texts.resolve("srps.path_ability_config.text_7")).translation("srps.config.abilityNodes").push("abilityNodes");
        NODE_LIMIT=builder.comment(Texts.resolve("srps.path_ability_config.text_6"))
            .translation("srps.config.nodeLimit").defineInRange("nodeLimit",48,1,MAX_NODE_LIMIT);
        EDGE_LIMIT=builder.comment(Texts.resolve("srps.path_ability_config.text_5"))
            .translation("srps.config.edgeLimit").defineInRange("edgeLimit",64,1,MAX_EDGE_LIMIT);
        MISMATCH_PERCENT=builder.comment(Texts.resolve("srps.path_ability_config.text_4"))
            .translation("srps.config.affinityMismatchPercent").defineInRange("affinityMismatchPercent",30.0,0.0,1000.0);
        CONFLICT_PERCENT=builder.comment(Texts.resolve("srps.path_ability_config.text_3"))
            .translation("srps.config.affinityConflictPercent").defineInRange("affinityConflictPercent",80.0,0.0,1000.0);
        INTERFACE_CAPACITY_LIMIT=builder.comment(Texts.resolve("srps.path_ability_config.text_2"))
            .translation("srps.config.interfaceCapacityLimit").defineInRange("interfaceCapacityLimit",30,1,1000);
        SKILL_TIER_EXTRA_COST=builder.comment(Texts.resolve("srps.path_ability_config.text_1"))
            .translation("srps.config.skillTierExtraCost").defineInRange("skillTierExtraCost",.5,0.0,1000.0);
        builder.pop();SPEC=builder.build();
    }
    private PathAbilityConfig() {}
    public static int nodeLimit() {return SPEC.isLoaded()?NODE_LIMIT.get():NODE_LIMIT.getDefault();}
    public static int edgeLimit() {return SPEC.isLoaded()?EDGE_LIMIT.get():EDGE_LIMIT.getDefault();}
    public static int interfaceCapacityLimit() {return SPEC.isLoaded()?INTERFACE_CAPACITY_LIMIT.get():INTERFACE_CAPACITY_LIMIT.getDefault();}
    public static double mismatchPercent() {return SPEC.isLoaded()?MISMATCH_PERCENT.get():MISMATCH_PERCENT.getDefault();}
    public static double conflictPercent() {return SPEC.isLoaded()?CONFLICT_PERCENT.get():CONFLICT_PERCENT.getDefault();}
    public static double skillTierExtraCost() {return SPEC.isLoaded()?SKILL_TIER_EXTRA_COST.get():SKILL_TIER_EXTRA_COST.getDefault();}
}
