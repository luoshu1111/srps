package net.luoshu.srps.neoforge.client.ui;

import net.minecraft.client.Minecraft;

public final class AbilityPresetClipboard {
    private AbilityPresetClipboard() {}
    public static void copy(String code) {Minecraft.getInstance().keyboardHandler.setClipboard(code);}
    public static String read() {return Minecraft.getInstance().keyboardHandler.getClipboard();}
}
