package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class PathKeyHints {
    private PathKeyHints() {}
    public static MutableComponent key(Component name) {
        return name.copy().withStyle(s -> s.withBold(true)
            .withColor(PathUiSkin.color("key_hint",0xFFD5B77B)&0xFFFFFF));
    }
    public static Component shift() {return key(Texts.component("srps.key_hint.shift"));}
    public static Component control() {return key(Texts.component(net.minecraft.client.Minecraft.ON_OSX
        ?"srps.key_hint.command":"srps.key_hint.control"));}
}
