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
            .addEntry(builder.entryBuilder().startIntSlider(Component.literal("命途界面尺寸"),
                (int)Math.round(PathUiConfig.SCALE.get()*100),50,200)
                .setDefaultValue(100).setTextGetter(value -> Component.literal(value+"%"))
                .setTooltip(Component.literal("100% 以原版界面尺寸5的旧布局为基准；与原版缩放叠加"),
                    Component.literal("200% 按两倍显示；超出窗口时使用外层滚动条"),
                    Component.literal("保存后重新打开命途界面生效"))
                .setSaveConsumer(value -> PathUiConfig.SCALE.set(value/100.0)).build());
        builder.setSavingRunnable(PathUiConfig.SPEC::save);
        return builder.build();
    }
}
