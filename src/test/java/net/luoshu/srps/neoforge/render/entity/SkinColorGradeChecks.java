package net.luoshu.srps.neoforge.render.entity;

// 验证通用调色保留透明度、亮度顺序与连续色阶。
public final class SkinColorGradeChecks {
    public static void main(String[] args) {
        for(int target:new int[]{0x297281,0xff0000,0x00ff00,0x0000ff,0,0xffffff}) {
            int previous=-1;var colors=new java.util.HashSet<Integer>();
            for(int value=0;value<256;value++) {
                int input=(value<<24)|(value<<16)|(value<<8)|value;
                int output=SkinColorGrade.map(input,target);
                if((output>>>24)!=value)throw new AssertionError("Alpha changed");
                int brightness=(output&255)+((output>>>8)&255)+((output>>>16)&255);
                if(brightness<previous)throw new AssertionError("Reversed tonal order");
                previous=brightness;colors.add(output&0xffffff);
            }
            if(colors.size()<100)throw new AssertionError("Lost tonal gradation");
        }
        int middle=SkinColorGrade.map(0xff808080,0x297281);
        if(Math.abs((middle&255)-0x29)>1 || Math.abs(((middle>>>8)&255)-0x72)>1
            || Math.abs(((middle>>>16)&255)-0x81)>1)throw new AssertionError("Midtone does not match reference");
        System.out.println("Skin color grade checks passed");
    }
}
