package net.luoshu.srps.neoforge.client.ui;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import net.luoshu.srps.neoforge.ui.PathUiConfig;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

// 通过 Cloth Config API 编辑并保存命途客户端界面尺寸。
public final class PathConfigScreen {
    private PathConfigScreen() {}
    public static Screen create(Screen parent) {
        var builder=ConfigBuilder.create().setParentScreen(parent).setTitle(Component.translatable("srps.config.title"));
        builder.getOrCreateCategory(Component.literal("界面"))
            .addEntry(builder.entryBuilder().startIntSlider(Component.literal("UI大小"),
                (int)Math.round(PathUiConfig.SCALE.get()*100),50,200)
                .setDefaultValue(100).setTextGetter(value -> Component.literal(value+"%"))
                .setSaveConsumer(value -> PathUiConfig.SCALE.set(value/100.0)).build())
            .addEntry(builder.entryBuilder().startIntSlider(Component.literal("子UI大小"),
                (int)Math.round(PathUiConfig.SUB_UI_SCALE.get()*100),25,200)
                .setDefaultValue(100).setTextGetter(value -> Component.literal(value+"%"))
                .setSaveConsumer(value -> PathUiConfig.SUB_UI_SCALE.set(value/100.0)).build());
        boolean editable=net.minecraft.client.Minecraft.getInstance().hasSingleplayerServer() && PathAbilityConfig.SPEC.isLoaded();
        var affinityEntry=builder.entryBuilder().startDoubleField(Component.translatable("srps.config.affinityMismatchPercent"),PathAbilityConfig.mismatchPercent())
                .setDefaultValue(20.0).setMin(0).setMax(1000)
                .setTooltip(Component.literal("不良相性节点额外占用费用的百分比，冲突相性使用两倍增幅。由服务端决定；单人世界内可编辑。"))
                .setSaveConsumer(value -> {if(editable)PathAbilityConfig.MISMATCH_PERCENT.set(value);}).build();
        affinityEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(affinityEntry);
        var tierFeeEntry=builder.entryBuilder().startDoubleField(Component.translatable("srps.config.skillTierExtraCost"),PathAbilityConfig.skillTierExtraCost())
            .setDefaultValue(0.5).setMin(0).setMax(100)
            .setTooltip(Component.literal("每升一档增加的固定费用，第0档不加费；独立于相性。"))
            .setSaveConsumer(value -> {if(editable)PathAbilityConfig.SKILL_TIER_EXTRA_COST.set(value);}).build();
        tierFeeEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(tierFeeEntry);
        builder.setSavingRunnable(() -> {PathUiConfig.SPEC.save();if(editable)PathAbilityConfig.SPEC.save();});
        return builder.build();
    }
}
