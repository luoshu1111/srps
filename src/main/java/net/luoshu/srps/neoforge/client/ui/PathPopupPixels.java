package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import net.minecraft.client.Minecraft;

public final class PathPopupPixels {
    private PathPopupPixels() {}

    public static float guiScale() {
        return (float)Minecraft.getInstance().getWindow().getGuiScale();
    }

    public static boolean nativeSize(Label label) {
        return label.getTextStyle().fontSize()==label.getFont().lineHeight;
    }

    public static float fit(float preferred,float maximum,float pixelsPerUnit,Label text) {
        float glyphPixels=pixelsPerUnit*text.getTextStyle().fontSize()/text.getFont().lineHeight;
        return fit(preferred,maximum,glyphPixels,true);
    }

    public static float fit(float preferred,float maximum,float pixelsPerUnit,boolean nativeSize) {
        float scale=Math.min(preferred,maximum);
        float pitch=scale*pixelsPerUnit;
        if(!nativeSize || pitch<1)return scale;
        int limit=(int)Math.floor(maximum*pixelsPerUnit+0.00001f);
        int step=limit>=2 && pitch*pitch>=2?2:1;
        int nearest=step*Math.max(1,Math.round(pitch/step));
        return Math.min(nearest,limit-limit%step)/pixelsPerUnit;
    }

    public static float snap(float coordinate,float pixelOrigin,float pixelsPerUnit) {
        return (Math.round(pixelOrigin+coordinate*pixelsPerUnit)-pixelOrigin)/pixelsPerUnit;
    }
}
