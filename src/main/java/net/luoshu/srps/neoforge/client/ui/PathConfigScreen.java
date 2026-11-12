package net.luoshu.srps.neoforge.client.ui;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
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
        var nodeLimitEntry=builder.entryBuilder().startIntField(Component.translatable("srps.config.nodeLimit"),PathAbilityConfig.nodeLimit())
            .setDefaultValue(PathAbilityConfig.NODE_LIMIT.getDefault()).setMin(1).setMax(PathAbilityConfig.MAX_NODE_LIMIT)
            .setTooltip(Component.literal("单人世界内可编辑。降低上限保留已有节点，超限时不能继续增加。"))
            .setSaveConsumer(value -> {if(editable)PathAbilityConfig.NODE_LIMIT.set(value);}).build();
        nodeLimitEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(nodeLimitEntry);
        var edgeLimitEntry=builder.entryBuilder().startIntField(Component.translatable("srps.config.edgeLimit"),PathAbilityConfig.edgeLimit())
            .setDefaultValue(PathAbilityConfig.EDGE_LIMIT.getDefault()).setMin(1).setMax(PathAbilityConfig.MAX_EDGE_LIMIT)
            .setTooltip(Component.literal("单人世界内可编辑。降低上限保留已有连线，超限时不能继续增加。"))
            .setSaveConsumer(value -> {if(editable)PathAbilityConfig.EDGE_LIMIT.set(value);}).build();
        edgeLimitEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(edgeLimitEntry);
        var affinityEntry=builder.entryBuilder().startDoubleField(Component.translatable("srps.config.affinityMismatchPercent"),PathAbilityConfig.mismatchPercent())
                .setDefaultValue(30.0).setMin(0).setMax(1000)
                .setTooltip(Component.literal("不良相性节点费用增加百分比。由服务端决定；单人世界内可编辑。"))
                .setSaveConsumer(value -> {if(editable)PathAbilityConfig.MISMATCH_PERCENT.set(value);}).build();
        affinityEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(affinityEntry);
        var conflictEntry=builder.entryBuilder().startDoubleField(Component.translatable("srps.config.affinityConflictPercent"),PathAbilityConfig.conflictPercent())
            .setDefaultValue(80.0).setMin(0).setMax(1000)
            .setTooltip(Component.literal("冲突相性节点费用增加百分比。由服务端决定；单人世界内可编辑。"))
            .setSaveConsumer(value -> {if(editable)PathAbilityConfig.CONFLICT_PERCENT.set(value);}).build();
        conflictEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(conflictEntry);
        var interfaceEntry=builder.entryBuilder().startIntField(Component.translatable("srps.config.interfaceCapacityLimit"),PathAbilityConfig.interfaceCapacityLimit())
            .setDefaultValue(30).setMin(1).setMax(1000)
            .setTooltip(Component.literal("仅首个接口赠送初始费用，后续接口从0开始；升级与命途分支总量恰好补满五个接口，多购部分自动退还命途点数。"))
            .setSaveConsumer(value -> {if(editable)PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(value);}).build();
        interfaceEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(interfaceEntry);
        builder.setSavingRunnable(() -> {PathUiConfig.SPEC.save();if(editable)PathAbilityConfig.SPEC.save();});
        return builder.build();
    }
}
