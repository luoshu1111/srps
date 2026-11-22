package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import net.luoshu.srps.neoforge.config.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;

public final class PathConfigScreen {
    private PathConfigScreen() {}
    public static Screen create(Screen parent) {
        var builder=ConfigBuilder.create().setParentScreen(parent).setTitle(Component.translatable("srps.config.title"));
        builder.getOrCreateCategory(Texts.component("srps.path_config_screen.text_8"))
            .addEntry(builder.entryBuilder().startIntSlider(Texts.component("srps.path_config_screen.text_7"),
                (int)Math.round(PathUiConfig.SCALE.get()*100),50,200)
                .setDefaultValue(100).setTextGetter(value -> Texts.component(value+"%"))
                .setSaveConsumer(value -> PathUiConfig.SCALE.set(value/100.0)).build())
            .addEntry(builder.entryBuilder().startIntSlider(Texts.component("srps.path_config_screen.text_6"),
                (int)Math.round(PathUiConfig.SUB_UI_SCALE.get()*100),25,200)
                .setDefaultValue(100).setTextGetter(value -> Texts.component(value+"%"))
                .setSaveConsumer(value -> PathUiConfig.SUB_UI_SCALE.set(value/100.0)).build());
        var media = builder.getOrCreateCategory(Texts.component("srps.config.media"));
        media.addEntry(builder.entryBuilder().startBooleanToggle(Texts.component("srps.config.other_particles"),PathUiConfig.OTHER_PLAYER_PARTICLES.get())
            .setDefaultValue(true).setSaveConsumer(PathUiConfig.OTHER_PLAYER_PARTICLES::set).build());
        media.addEntry(builder.entryBuilder().startBooleanToggle(Texts.component("srps.config.other_audio"),PathUiConfig.OTHER_PLAYER_AUDIO.get())
            .setDefaultValue(true).setSaveConsumer(PathUiConfig.OTHER_PLAYER_AUDIO::set).build());
        boolean editable=Minecraft.getInstance().hasSingleplayerServer() && PathAbilityConfig.SPEC.isLoaded();
        var nodeLimitEntry=builder.entryBuilder().startIntField(Component.translatable("srps.config.nodeLimit"),PathAbilityConfig.nodeLimit())
            .setDefaultValue(PathAbilityConfig.NODE_LIMIT.getDefault()).setMin(1).setMax(PathAbilityConfig.MAX_NODE_LIMIT)
            .setTooltip(Texts.component("srps.path_config_screen.text_5"))
            .setSaveConsumer(value -> {if(editable)PathAbilityConfig.NODE_LIMIT.set(value);}).build();
        nodeLimitEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(nodeLimitEntry);
        var edgeLimitEntry=builder.entryBuilder().startIntField(Component.translatable("srps.config.edgeLimit"),PathAbilityConfig.edgeLimit())
            .setDefaultValue(PathAbilityConfig.EDGE_LIMIT.getDefault()).setMin(1).setMax(PathAbilityConfig.MAX_EDGE_LIMIT)
            .setTooltip(Texts.component("srps.path_config_screen.text_4"))
            .setSaveConsumer(value -> {if(editable)PathAbilityConfig.EDGE_LIMIT.set(value);}).build();
        edgeLimitEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(edgeLimitEntry);
        var affinityEntry=builder.entryBuilder().startDoubleField(Component.translatable("srps.config.affinityMismatchPercent"),PathAbilityConfig.mismatchPercent())
                .setDefaultValue(30.0).setMin(0).setMax(1000)
                .setTooltip(Texts.component("srps.path_config_screen.text_3"))
                .setSaveConsumer(value -> {if(editable)PathAbilityConfig.MISMATCH_PERCENT.set(value);}).build();
        affinityEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(affinityEntry);
        var conflictEntry=builder.entryBuilder().startDoubleField(Component.translatable("srps.config.affinityConflictPercent"),PathAbilityConfig.conflictPercent())
            .setDefaultValue(80.0).setMin(0).setMax(1000)
            .setTooltip(Texts.component("srps.path_config_screen.text_2"))
            .setSaveConsumer(value -> {if(editable)PathAbilityConfig.CONFLICT_PERCENT.set(value);}).build();
        conflictEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(conflictEntry);
        var interfaceEntry=builder.entryBuilder().startIntField(Component.translatable("srps.config.interfaceCapacityLimit"),PathAbilityConfig.interfaceCapacityLimit())
            .setDefaultValue(30).setMin(1).setMax(1000)
            .setTooltip(Texts.component("srps.path_config_screen.text_1"))
            .setSaveConsumer(value -> {if(editable)PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(value);}).build();
        interfaceEntry.setEditable(editable);
        builder.getOrCreateCategory(Component.translatable("srps.config.abilityNodes")).addEntry(interfaceEntry);
        builder.setSavingRunnable(() -> {PathUiConfig.SPEC.save();if(editable)PathAbilityConfig.SPEC.save();});
        return builder.build();
    }
}
