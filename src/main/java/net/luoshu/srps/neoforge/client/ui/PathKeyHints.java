package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class PathKeyHints {
    private PathKeyHints() {}
    public static MutableComponent key(Component name) {
        return key(name,PathUiSkin.color("key_hint",0xFFD5B77B));
    }
    private static MutableComponent key(Component name,int color) {
        return name.copy().withStyle(s -> s.withBold(true).withColor(color&0xFFFFFF));
    }
    public static Component tooltipKey(Component name) {
        var theme=PathUiSkin.current();
        return key(name,theme.color("tooltip_key_hint",theme.color("key_hint",0xFFD5B77B)));
    }
    private static Component controlName() {return Texts.component(net.minecraft.client.Minecraft.ON_OSX
        ?"srps.key_hint.command":"srps.key_hint.control");}
    public static Component pageShift() {return key(Texts.component("srps.key_hint.shift"));}
    public static Component shift() {return tooltipKey(Texts.component("srps.key_hint.shift"));}
    public static Component control() {return key(controlName());}
    public static Component tooltipControl() {return tooltipKey(controlName());}

    public static void refreshWithTheme(UIElement element, Runnable refresh) {
        var previous = new PathUiTheme[]{PathUiSkin.current()};
        refresh.run();
        element.addEventListener(UIEvents.TICK, event -> {
            var theme = PathUiSkin.current();
            if (theme != previous[0]) {
                previous[0] = theme;
                refresh.run();
            }
        });
    }
}
