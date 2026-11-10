package net.luoshu.srps.neoforge.ui;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.client.ui.PathThemes;
import net.luoshu.srps.neoforge.system.path.general.PathType;

// 验证各命途图标资源独立存在，未配置配色不借用其他主题。
public final class PathThemeChecks {
    public static void run() {
        var trailblaze=PathThemes.forPath(SrpsPaths.TRAILBLAZE);
        if(!trailblaze.equals(new net.luoshu.srps.neoforge.system.path.general.PathDefinition.Palette(0xFEC860,0xAA672D,0x40403E)))throw new AssertionError("Trailblaze palette changed");
        for(var path:PathType.values()) {
            var icon="/assets/srps/textures/path_logo/"+path.getSerializedName()+".png";
            if(PathThemeChecks.class.getResource(icon)==null)throw new AssertionError("Missing path icon: "+icon);
            if(path==SrpsPaths.TRAILBLAZE || path==SrpsPaths.ABUNDANCE)continue;
            try {PathThemes.forPath(path);}
            catch(IllegalArgumentException expected) {continue;}
            throw new AssertionError("Unconfigured path must not inherit a palette: "+path);
        }
    }
}
