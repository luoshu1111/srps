package net.luoshu.srps.neoforge.ui;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.client.ui.*;
import net.luoshu.srps.neoforge.system.path.general.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import net.luoshu.srps.neoforge.ui.theme.PathUiTheme;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.Unit;

public final class PathThemeChecks {
    public static void run() {
        uiThemes();
        PathUiPaletteChecks.run();
        resourcePackPages();
        logoContrast();
        var trailblaze=PathThemes.forPath(SrpsPaths.TRAILBLAZE);
        if(!trailblaze.equals(new PathDefinition.Palette(0xFEC860,0xAA672D,0x40403E)))throw new AssertionError("trailblaze_palette_changed");
        if(!PathThemes.forPath(SrpsPaths.ERUDITION).equals(new PathDefinition.Palette(0xFF0036,0x354354,0x668AA0,List.of(2,1,1,0,0,1,1,2))))throw new AssertionError("erudition_must_use_narrow_red_center_lights_with_wider_dark_blue_sides");
        var preservation = new PathDefinition.Palette(0xF08C49, 0xFFFF87, 0xFFFFD5);
        if (!PathThemes.forPath(SrpsPaths.PRESERVATION).equals(preservation))
            throw new AssertionError("preservation_palette_changed");
        var hunt = new PathDefinition.Palette(0x2C2236, 0x72ACEA, 0xD6E4EF);
        if (!PathThemes.forPath(SrpsPaths.HUNT).equals(hunt))
            throw new AssertionError("hunt_palette_changed");
        for(var path:PathType.values()) {
            var icon="/assets/srps/textures/path_logo/"+path.getSerializedName()+".png";
            if(PathThemeChecks.class.getResource(icon)==null)throw new AssertionError("Missing path icon: "+icon);
            if(path==SrpsPaths.ELATION || path==SrpsPaths.TRAILBLAZE || path==SrpsPaths.ABUNDANCE || path==SrpsPaths.ERUDITION || path==SrpsPaths.PRESERVATION || path==SrpsPaths.HUNT)continue;
            try {PathThemes.forPath(path);}
            catch(IllegalArgumentException expected) {continue;}
            throw new AssertionError("Unconfigured path must not inherit a palette: "+path);
        }
    }
    private static void resourcePackPages() {
        var info = new PackLocationInfo("rose_orbit", Component.empty(), PackSource.BUILT_IN, Optional.empty());
        var path = Path.of("src/main/resources/resourcepacks/rose_orbit");
        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(new PathPackResources(info, path)))) {
            reloadUiPack(manager);
            var theme = PathUiResources.THEMES.entries().get(ResourceLocation.parse("rose_orbit:rose"));
            PathUiPaletteChecks.checkPackIcons();
            var page = PathUiResources.PAGES.entries().get(ResourceLocation.parse("rose_orbit:observatory"));
            for (var image : java.util.stream.Stream.concat(theme.images().values().stream(),theme.icons().values().stream()).toList()) {
                try (var stream = manager.getResourceOrThrow(image).open()) {
                    if (ImageIO.read(stream) == null) throw new AssertionError("theme_image:" + image);
                }
            }
            var lead = page.lead();
            if (!theme.stylesheet().equals(PathUiTheme.BASE_STYLESHEET) || !lead.image().equals(theme.backgroundImage()))
                throw new AssertionError("pack_only_theme_and_page_must_share_the_sample_art");
            try (var image = manager.getResourceOrThrow(lead.image().orElseThrow()).open()) {
                var png = ImageIO.read(image);
                if (Math.abs((float) png.getWidth()/png.getHeight() - lead.imageRatio()) > .02)
                    throw new AssertionError("page_image_aspect_ratio");
            }
            for (var language : List.of("en_us", "zh_cn")) {
                try (var reader = manager.getResourceOrThrow(ResourceLocation.parse("rose_orbit:lang/" + language + ".json")).openAsReader()) {
                    var keys = JsonParser.parseReader(reader).getAsJsonObject();
                    for (var key : List.of(theme.name(), page.title(), lead.body().orElseThrow()))
                        if (!keys.has(key) || keys.get(key).getAsString().isBlank()) throw new AssertionError("page_translation:" + key);
                }
            }
            var minimal = JsonParser.parseString("{\"title\":\"example.page.title\"}");
            var textPage = PathPackPage.CODEC.parse(JsonOps.INSTANCE, minimal).getOrThrow();
            if (textPage.lead().image().isPresent() || textPage.lead().body().isPresent() || !textPage.sections().isEmpty())
                throw new AssertionError("page_optional_fields");
            minimal.getAsJsonObject().add("sections", JsonParser.parseString("[{\"body\":\"example.page.intro\"},{\"image\":\"example:map.png\"}]"));
            var sections = PathPackPage.CODEC.parse(JsonOps.INSTANCE, minimal).getOrThrow().sections();
            if (!sections.getFirst().body().orElseThrow().equals("example.page.intro") || sections.getLast().image().isEmpty())
                throw new AssertionError("page_section_order");
            minimal.getAsJsonObject().addProperty("image_ratio", 0);
            if (PathPackPage.CODEC.parse(JsonOps.INSTANCE, minimal).isSuccess()) throw new AssertionError("page_invalid_aspect_ratio");
            reloadUiPack(ResourceManager.Empty.INSTANCE);
            if (!PathUiResources.THEMES.entries().isEmpty() || !PathUiResources.PAGES.entries().isEmpty())
                throw new AssertionError("disabled_pack_entries_must_be_removed");
            reloadUiPack(manager);
            if (!PathUiResources.PAGES.entries().containsValue(page) || !PathUiResources.THEMES.entries().containsValue(theme))
                throw new AssertionError("re_enabled_pack_entries_must_return");
        } catch (IOException error) {
            throw new AssertionError(error);
        } finally {
            reloadUiPack(ResourceManager.Empty.INSTANCE);
        }
    }

    private static void reloadUiPack(ResourceManager manager) {
        SimpleReloadInstance.of(manager, List.of(PathUiResources.THEMES, PathUiResources.PAGES),
            Runnable::run, Runnable::run, CompletableFuture.completedFuture(Unit.INSTANCE)).done().join();
    }
    private static void logoContrast() {
        if(PathVisuals.logoPixel(0xFF282830,true)>>>24!=0
            || PathVisuals.logoPixel(0xFFFFFFFF,true)!=0xFFFFFFFF
            || PathVisuals.logoPixel(0x80000000,false)!=0x80FFFFFF)
            throw new AssertionError("logo_mask_must_preserve_white_art_gaps_and_legacy_black_silhouettes");
        try(var stream=PathThemeChecks.class.getResourceAsStream("/assets/srps/textures/path_logo/erudition.png")) {
            var source=ImageIO.read(stream);
            boolean lightForeground=false;
            for(int y=0;y<source.getHeight() && !lightForeground;y++)for(int x=0;x<source.getWidth();x++) {
                int pixel=source.getRGB(x,y);
                if((pixel>>>24)>128 && (pixel&255)>192 && (pixel>>8&255)>192 && (pixel>>16&255)>192) {lightForeground=true;break;}
            }
            int transparent=0,kept=0;
            for(int y=0;y<source.getHeight();y++)for(int x=0;x<source.getWidth();x++) {
                int pixel=source.getRGB(x,y),masked=PathVisuals.logoPixel(pixel,lightForeground);
                if((pixel>>>24)==0 && (masked>>>24)==0)transparent++;
                if((masked>>>24)>200)kept++;
            }
            if(transparent<100 || kept<100)throw new AssertionError("erudition_must_retain_transparent_gaps_and_visible_art");
        } catch(IOException error) {throw new AssertionError(error);}
    }
    private static void uiThemes() {
        for(var id:List.of("astral","vanilla")) {
            try(var stream=PathThemeChecks.class.getResourceAsStream("/data/srps/srps/ui_theme/"+id+".json")) {
                if(stream==null)throw new AssertionError("Missing UI theme: "+id);
                var json=JsonParser.parseString(new String(stream.readAllBytes(),StandardCharsets.UTF_8));
                var codec=PathUiTheme.CODEC;
                var theme=codec.parse(JsonOps.INSTANCE,json).getOrThrow();
                var encoded=codec.encodeStart(JsonOps.INSTANCE,theme).getOrThrow();
                if(!codec.parse(JsonOps.INSTANCE,encoded).getOrThrow().equals(theme))throw new AssertionError("Theme round trip: "+id);
                if(PathThemeChecks.class.getResource("/assets/"+theme.stylesheet().getNamespace()+"/"+theme.stylesheet().getPath())==null)
                    throw new AssertionError("Missing UI theme stylesheet: "+id);
            }catch(IOException error) {throw new AssertionError(error);}
        }
        var codec=PathUiTheme.CODEC;
        var custom=JsonParser.parseString("{\"name\":\"srps.content_extension_checks.text_43\",\"stylesheet\":\"custom:lss/test.lss\"}");
        if(!codec.parse(JsonOps.INSTANCE,custom).getOrThrow().renderer().toString().equals("srps:plain"))
            throw new AssertionError("data_only_themes_require_no_custom_java_renderer");
        var defaults=codec.parse(JsonOps.INSTANCE,custom).getOrThrow();
        if (defaults.blurTooltipBackground()) throw new AssertionError("legacy_tooltip_blur_default");
        var glass = custom.deepCopy().getAsJsonObject();
        glass.addProperty("background_image", "example:textures/gui/coast.png");
        glass.addProperty("blur_tooltip_background", true);
        var packTheme = PathUiTheme.PACK_CODEC.parse(JsonOps.INSTANCE, glass).getOrThrow();
        var synced = codec.parse(JsonOps.INSTANCE, codec.encodeStart(JsonOps.INSTANCE, packTheme).getOrThrow()).getOrThrow();
        if (!packTheme.blurTooltipBackground() || !packTheme.equals(synced)) throw new AssertionError("tooltip_blur_pack_sync");
        if(defaults.solidBackground() || !defaults.animated())throw new AssertionError("legacy_themes_must_keep_translucent_animated_defaults");
        custom.getAsJsonObject().addProperty("solid_background",true);
        custom.getAsJsonObject().addProperty("animated",false);
        var registered=codec.parse(JsonOps.INSTANCE,custom).getOrThrow();
        if(!registered.solidBackground() || registered.animated())throw new AssertionError("registration_must_own_background_and_motion");
        if(!codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,registered).getOrThrow()).getOrThrow().equals(registered))
            throw new AssertionError("appearance_flags_lost_in_codec_round_trip");
        var legacy=new PathUiTheme(defaults.name(),defaults.stylesheet(),defaults.renderer());
        if(!legacy.equals(defaults))throw new AssertionError("java_constructor_defaults_differ_from_data_registration");
        custom.getAsJsonObject().add("inverted_patterns",JsonParser.parseString("[\"path_logo\"]"));
        var inverted=codec.parse(JsonOps.INSTANCE,custom).getOrThrow();
        if(inverted.patternColor("path_logo",0x40FFFFFF)!=0x40000000 || inverted.patternColor("galaxy_logo",0x40FFFFFF)!=0x40FFFFFF)
            throw new AssertionError("pattern_inversion_must_preserve_alpha_and_unrelated_art");
        custom.getAsJsonObject().add("colors",JsonParser.parseString("{\"path_logo\":\"123456\",\"port\":\"#ABCDEF\"}"));
        var tinted=codec.parse(JsonOps.INSTANCE,custom).getOrThrow();
        if(tinted.patternColor("path_logo",0x40FFFFFF)!=0x40123456 || tinted.color("port",0x80FFFFFF)!=0x80ABCDEF)
            throw new AssertionError("explicit_rgb_must_override_inversion_and_preserve_alpha");
        custom.getAsJsonObject().getAsJsonObject("colors").addProperty("port","GGGGGG");
        if(codec.parse(JsonOps.INSTANCE,custom).result().isPresent())throw new AssertionError("invalid_rgb_accepted");
        custom.getAsJsonObject().remove("colors");
        custom.getAsJsonObject().addProperty("stylesheet","Invalid Resource");
        if(codec.parse(JsonOps.INSTANCE,custom).result().isPresent())throw new AssertionError("invalid_theme_resource_accepted");
    }
}
