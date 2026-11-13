package net.luoshu.srps.neoforge.ui;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.client.ui.PathThemes;
import net.luoshu.srps.neoforge.system.path.general.PathType;

// 验证各命途图标资源独立存在，未配置配色不借用其他主题。
public final class PathThemeChecks {
    public static void run() {
        uiThemes();
        logoContrast();
        var trailblaze=PathThemes.forPath(SrpsPaths.TRAILBLAZE);
        if(!trailblaze.equals(new net.luoshu.srps.neoforge.system.path.general.PathDefinition.Palette(0xFEC860,0xAA672D,0x40403E)))throw new AssertionError("Trailblaze palette changed");
        if(!PathThemes.forPath(SrpsPaths.ERUDITION).equals(new net.luoshu.srps.neoforge.system.path.general.PathDefinition.Palette(0xFF0036,0x354354,0x668AA0,java.util.List.of(2,1,1,0,0,1,1,2))))throw new AssertionError("Erudition must use narrow red center lights with wider dark blue sides");
        for(var path:PathType.values()) {
            var icon="/assets/srps/textures/path_logo/"+path.getSerializedName()+".png";
            if(PathThemeChecks.class.getResource(icon)==null)throw new AssertionError("Missing path icon: "+icon);
            if(path==SrpsPaths.TRAILBLAZE || path==SrpsPaths.ABUNDANCE || path==SrpsPaths.ERUDITION)continue;
            try {PathThemes.forPath(path);}
            catch(IllegalArgumentException expected) {continue;}
            throw new AssertionError("Unconfigured path must not inherit a palette: "+path);
        }
    }
    private static void logoContrast() {
        if(net.luoshu.srps.neoforge.client.ui.PathVisuals.logoPixel(0xFF282830,true)>>>24!=0
            || net.luoshu.srps.neoforge.client.ui.PathVisuals.logoPixel(0xFFFFFFFF,true)!=0xFFFFFFFF
            || net.luoshu.srps.neoforge.client.ui.PathVisuals.logoPixel(0x80000000,false)!=0x80FFFFFF)
            throw new AssertionError("Logo mask must preserve white art gaps and legacy black silhouettes");
        try(var stream=PathThemeChecks.class.getResourceAsStream("/assets/srps/textures/path_logo/erudition.png")) {
            var source=javax.imageio.ImageIO.read(stream);
            int transparent=0,kept=0;
            for(int y=0;y<source.getHeight();y++)for(int x=0;x<source.getWidth();x++) {
                int pixel=source.getRGB(x,y),masked=net.luoshu.srps.neoforge.client.ui.PathVisuals.logoPixel(pixel,true);
                if((pixel>>>24)==0)transparent++;
                if((masked>>>24)>200)kept++;
            }
            if(transparent<100 || kept<100)throw new AssertionError("Erudition must retain transparent gaps and visible art");
        } catch(java.io.IOException error) {throw new AssertionError(error);}
    }
    private static void uiThemes() {
        for(var id:java.util.List.of("astral","vanilla")) {
            try(var stream=PathThemeChecks.class.getResourceAsStream("/data/srps/srps/ui_theme/"+id+".json")) {
                if(stream==null)throw new AssertionError("Missing UI theme: "+id);
                var json=com.google.gson.JsonParser.parseString(new String(stream.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
                var codec=net.luoshu.srps.neoforge.ui.theme.PathUiTheme.CODEC;
                var theme=codec.parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow();
                var encoded=codec.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,theme).getOrThrow();
                if(!codec.parse(com.mojang.serialization.JsonOps.INSTANCE,encoded).getOrThrow().equals(theme))throw new AssertionError("Theme round trip: "+id);
                if(PathThemeChecks.class.getResource("/assets/"+theme.stylesheet().getNamespace()+"/"+theme.stylesheet().getPath())==null)
                    throw new AssertionError("Missing UI theme stylesheet: "+id);
            }catch(java.io.IOException error) {throw new AssertionError(error);}
        }
        var codec=net.luoshu.srps.neoforge.ui.theme.PathUiTheme.CODEC;
        var custom=com.google.gson.JsonParser.parseString("{\"name\":\"测试\",\"stylesheet\":\"custom:lss/test.lss\"}");
        if(!codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow().renderer().toString().equals("srps:plain"))
            throw new AssertionError("Data-only themes require no custom Java renderer");
        var defaults=codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow();
        if(defaults.solidBackground() || !defaults.animated())throw new AssertionError("Legacy themes must keep translucent animated defaults");
        custom.getAsJsonObject().addProperty("solid_background",true);
        custom.getAsJsonObject().addProperty("animated",false);
        var registered=codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow();
        if(!registered.solidBackground() || registered.animated())throw new AssertionError("Registration must own background and motion");
        if(!codec.parse(com.mojang.serialization.JsonOps.INSTANCE,codec.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,registered).getOrThrow()).getOrThrow().equals(registered))
            throw new AssertionError("Appearance flags lost in codec round trip");
        var legacy=new net.luoshu.srps.neoforge.ui.theme.PathUiTheme(defaults.name(),defaults.stylesheet(),defaults.renderer());
        if(!legacy.equals(defaults))throw new AssertionError("Java constructor defaults differ from data registration");
        custom.getAsJsonObject().add("inverted_patterns",com.google.gson.JsonParser.parseString("[\"path_logo\"]"));
        var inverted=codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow();
        if(inverted.patternColor("path_logo",0x40FFFFFF)!=0x40000000 || inverted.patternColor("galaxy_logo",0x40FFFFFF)!=0x40FFFFFF)
            throw new AssertionError("Pattern inversion must preserve alpha and unrelated art");
        custom.getAsJsonObject().add("colors",com.google.gson.JsonParser.parseString("{\"path_logo\":\"123456\",\"port\":\"#ABCDEF\"}"));
        var tinted=codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow();
        if(tinted.patternColor("path_logo",0x40FFFFFF)!=0x40123456 || tinted.color("port",0x80FFFFFF)!=0x80ABCDEF)
            throw new AssertionError("Explicit RGB must override inversion and preserve alpha");
        custom.getAsJsonObject().getAsJsonObject("colors").addProperty("port","GGGGGG");
        if(codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).result().isPresent())throw new AssertionError("Invalid RGB accepted");
        custom.getAsJsonObject().remove("colors");
        custom.getAsJsonObject().addProperty("stylesheet","Invalid Resource");
        if(codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).result().isPresent())throw new AssertionError("Invalid theme resource accepted");
    }
}
