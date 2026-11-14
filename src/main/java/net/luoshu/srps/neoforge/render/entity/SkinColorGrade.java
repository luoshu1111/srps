package net.luoshu.srps.neoforge.render.entity;

// 按原像素亮度映射目标色的连续明暗色阶，保留 ABGR 像素透明度。
public final class SkinColorGrade {
    private SkinColorGrade() {}
    public static int map(int abgr,int targetRgb) {
        double light=(.2126*(abgr&255)+.7152*((abgr>>>8)&255)+.0722*((abgr>>>16)&255))/255;
        int red=channel((targetRgb>>>16)&255,light),green=channel((targetRgb>>>8)&255,light),blue=channel(targetRgb&255,light);
        return (abgr&0xff000000)|(blue<<16)|(green<<8)|red;
    }
    private static int channel(int target,double light) {
        return (int)Math.round(light<=.5?target*(.15+1.7*light):target+(255-target)*.72*(light-.5)*2);
    }
}
