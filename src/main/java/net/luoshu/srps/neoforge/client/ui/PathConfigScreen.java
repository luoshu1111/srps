package net.luoshu.srps.neoforge.client.ui;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import net.luoshu.srps.neoforge.ui.PathUiConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

// 通过 Cloth Config API 编辑并保存命途客户端界面尺寸。
public final class PathConfigScreen {
    private PathConfigScreen() {}
    public static Screen create(Screen parent) {
        var builder=ConfigBuilder.create().setParentScreen(parent).setTitle(Component.literal("命途模拟 · 界面设置"));
        builder.getOrCreateCategory(Component.literal("界面"))
            .addEntry(builder.entryBuilder().startIntSlider(Component.literal("UI大小"),
                (int)Math.round(PathUiConfig.SCALE.get()*100),50,200)
                .setDefaultValue(100).setTextGetter(value -> Component.literal(value+"%"))
                .setSaveConsumer(value -> PathUiConfig.SCALE.set(value/100.0)).build())
            .addEntry(builder.entryBuilder().startIntSlider(Component.literal("子UI大小"),
                (int)Math.round(PathUiConfig.SUB_UI_SCALE.get()*100),25,200)
                .setDefaultValue(100).setTextGetter(value -> Component.literal(value+"%"))
                .setSaveConsumer(value -> PathUiConfig.SUB_UI_SCALE.set(value/100.0)).build());
        builder.setSavingRunnable(PathUiConfig.SPEC::save);
        return builder.build();
    }
}
