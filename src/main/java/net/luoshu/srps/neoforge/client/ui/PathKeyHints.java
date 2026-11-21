package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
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
    private static Component tooltipKey(Component name) {
        var theme=PathUiSkin.current();
        return key(name,theme.color("tooltip_key_hint",theme.color("key_hint",0xFFD5B77B)));
    }
    private static Component controlName() {return Texts.component(net.minecraft.client.Minecraft.ON_OSX
        ?"srps.key_hint.command":"srps.key_hint.control");}
    public static Component shift() {return tooltipKey(Texts.component("srps.key_hint.shift"));}
    public static Component control() {return key(controlName());}
    public static Component tooltipControl() {return tooltipKey(controlName());}
}
