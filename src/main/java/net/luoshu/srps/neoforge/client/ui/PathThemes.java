package net.luoshu.srps.neoforge.client.ui;

import java.util.EnumMap;
import java.util.Objects;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

// 集中注册命途三色主题，供专属节点与技能的状态光效复用。
@OnlyIn(Dist.CLIENT)
public final class PathThemes {
    public record Palette(int first,int middle,int last) {
        public Palette {
            if(((first|middle|last)&0xFF000000)!=0)throw new IllegalArgumentException("主题色须为六位 RGB");
        }
        public int color(int band) {
            return switch(band) {case 0 -> first;case 1 -> middle;case 2 -> last;default -> throw new IllegalArgumentException("主题色段无效");};
        }
    }

    private static final EnumMap<PathType,Palette> PALETTES=new EnumMap<>(PathType.class);
    static {register(PathType.TRAILBLAZE,new Palette(0xFEC860,0xAA672D,0x40403E));}
    private PathThemes() {}
    public static void register(PathType path,Palette palette) {PALETTES.put(Objects.requireNonNull(path),Objects.requireNonNull(palette));}
    public static Palette forPath(PathType path) {
        var palette=PALETTES.get(Objects.requireNonNull(path));
        if(palette==null)throw new IllegalArgumentException("未配置命途主题："+path.getSerializedName());
        return palette;
    }
}
