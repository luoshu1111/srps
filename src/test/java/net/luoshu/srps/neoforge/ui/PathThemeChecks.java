package net.luoshu.srps.neoforge.ui;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.client.ui.PathThemes;
import net.luoshu.srps.neoforge.system.path.general.PathType;

public final class PathThemeChecks {
    public static void run() {
        uiThemes();
        logoContrast();
        var trailblaze=PathThemes.forPath(SrpsPaths.TRAILBLAZE);
        if(!trailblaze.equals(new net.luoshu.srps.neoforge.system.path.general.PathDefinition.Palette(0xFEC860,0xAA672D,0x40403E)))throw new AssertionError("trailblaze_palette_changed");
        if(!PathThemes.forPath(SrpsPaths.ERUDITION).equals(new net.luoshu.srps.neoforge.system.path.general.PathDefinition.Palette(0xFF0036,0x354354,0x668AA0,java.util.List.of(2,1,1,0,0,1,1,2))))throw new AssertionError("erudition_must_use_narrow_red_center_lights_with_wider_dark_blue_sides");
        if(!PathThemes.forPath(SrpsPaths.PRESERVATION).equals(new net.luoshu.srps.neoforge.system.path.general.PathDefinition.Palette(0xFFFFFF,0xFFFFFF,0xFFFFFF)))throw new AssertionError("preservation_palette_white");
        for(var path:PathType.values()) {
            var icon="/assets/srps/textures/path_logo/"+path.getSerializedName()+".png";
            if(PathThemeChecks.class.getResource(icon)==null)throw new AssertionError("Missing path icon: "+icon);
            if(path==SrpsPaths.ELATION || path==SrpsPaths.TRAILBLAZE || path==SrpsPaths.ABUNDANCE || path==SrpsPaths.ERUDITION || path==SrpsPaths.PRESERVATION)continue;
            try {PathThemes.forPath(path);}
            catch(IllegalArgumentException expected) {continue;}
            throw new AssertionError("Unconfigured path must not inherit a palette: "+path);
        }
    }
    private static void logoContrast() {
        if(net.luoshu.srps.neoforge.client.ui.PathVisuals.logoPixel(0xFF282830,true)>>>24!=0
            || net.luoshu.srps.neoforge.client.ui.PathVisuals.logoPixel(0xFFFFFFFF,true)!=0xFFFFFFFF
            || net.luoshu.srps.neoforge.client.ui.PathVisuals.logoPixel(0x80000000,false)!=0x80FFFFFF)
            throw new AssertionError("logo_mask_must_preserve_white_art_gaps_and_legacy_black_silhouettes");
        try(var stream=PathThemeChecks.class.getResourceAsStream("/assets/srps/textures/path_logo/erudition.png")) {
            var source=javax.imageio.ImageIO.read(stream);
            boolean lightForeground=false;
            for(int y=0;y<source.getHeight() && !lightForeground;y++)for(int x=0;x<source.getWidth();x++) {
                int pixel=source.getRGB(x,y);
                if((pixel>>>24)>128 && (pixel&255)>192 && (pixel>>8&255)>192 && (pixel>>16&255)>192) {lightForeground=true;break;}
            }
            int transparent=0,kept=0;
            for(int y=0;y<source.getHeight();y++)for(int x=0;x<source.getWidth();x++) {
                int pixel=source.getRGB(x,y),masked=net.luoshu.srps.neoforge.client.ui.PathVisuals.logoPixel(pixel,lightForeground);
                if((pixel>>>24)==0 && (masked>>>24)==0)transparent++;
                if((masked>>>24)>200)kept++;
            }
            if(transparent<100 || kept<100)throw new AssertionError("erudition_must_retain_transparent_gaps_and_visible_art");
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
        var custom=com.google.gson.JsonParser.parseString("{\"name\":\"srps.content_extension_checks.text_43\",\"stylesheet\":\"custom:lss/test.lss\"}");
        if(!codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow().renderer().toString().equals("srps:plain"))
            throw new AssertionError("data_only_themes_require_no_custom_java_renderer");
        var defaults=codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow();
        if(defaults.solidBackground() || !defaults.animated())throw new AssertionError("legacy_themes_must_keep_translucent_animated_defaults");
        custom.getAsJsonObject().addProperty("solid_background",true);
        custom.getAsJsonObject().addProperty("animated",false);
        var registered=codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow();
        if(!registered.solidBackground() || registered.animated())throw new AssertionError("registration_must_own_background_and_motion");
        if(!codec.parse(com.mojang.serialization.JsonOps.INSTANCE,codec.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,registered).getOrThrow()).getOrThrow().equals(registered))
            throw new AssertionError("appearance_flags_lost_in_codec_round_trip");
        var legacy=new net.luoshu.srps.neoforge.ui.theme.PathUiTheme(defaults.name(),defaults.stylesheet(),defaults.renderer());
        if(!legacy.equals(defaults))throw new AssertionError("java_constructor_defaults_differ_from_data_registration");
        custom.getAsJsonObject().add("inverted_patterns",com.google.gson.JsonParser.parseString("[\"path_logo\"]"));
        var inverted=codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow();
        if(inverted.patternColor("path_logo",0x40FFFFFF)!=0x40000000 || inverted.patternColor("galaxy_logo",0x40FFFFFF)!=0x40FFFFFF)
            throw new AssertionError("pattern_inversion_must_preserve_alpha_and_unrelated_art");
        custom.getAsJsonObject().add("colors",com.google.gson.JsonParser.parseString("{\"path_logo\":\"123456\",\"port\":\"#ABCDEF\"}"));
        var tinted=codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).getOrThrow();
        if(tinted.patternColor("path_logo",0x40FFFFFF)!=0x40123456 || tinted.color("port",0x80FFFFFF)!=0x80ABCDEF)
            throw new AssertionError("explicit_rgb_must_override_inversion_and_preserve_alpha");
        custom.getAsJsonObject().getAsJsonObject("colors").addProperty("port","GGGGGG");
        if(codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).result().isPresent())throw new AssertionError("invalid_rgb_accepted");
        custom.getAsJsonObject().remove("colors");
        custom.getAsJsonObject().addProperty("stylesheet","Invalid Resource");
        if(codec.parse(com.mojang.serialization.JsonOps.INSTANCE,custom).result().isPresent())throw new AssertionError("invalid_theme_resource_accepted");
    }
}
