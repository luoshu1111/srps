package net.luoshu.srps.neoforge.client.ui;

import net.minecraft.client.Minecraft;

// 在客户端剪贴板交换预设分享码。
public final class AbilityPresetClipboard {
    private AbilityPresetClipboard() {}
    public static void copy(String code) {Minecraft.getInstance().keyboardHandler.setClipboard(code);}
    public static String read() {return Minecraft.getInstance().keyboardHandler.getClipboard();}
}
