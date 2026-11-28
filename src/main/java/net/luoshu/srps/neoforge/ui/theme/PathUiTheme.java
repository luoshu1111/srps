package net.luoshu.srps.neoforge.ui.theme;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import java.util.*;

public record PathUiTheme(String name, ResourceLocation stylesheet, ResourceLocation renderer,
                          PathThemeColors colorScheme, List<String> invertedPatterns, boolean solidBackground, boolean animated,
                          Optional<ResourceLocation> backgroundImage, Map<String,ResourceLocation> images,
                          Map<ResourceLocation,ResourceLocation> icons, Map<String,Float> opacity, boolean blurTooltipBackground) {
    public static final ResourceLocation BASE_STYLESHEET = ResourceLocation.parse("srps:lss/path_theme.lss");
    private static final ResourceLocation PLAIN = ResourceLocation.parse("srps:plain");
    public static final Codec<PathUiTheme> CODEC = codec(ResourceLocation.CODEC.fieldOf("stylesheet"));
    public static final Codec<PathUiTheme> PACK_CODEC = codec(ResourceLocation.CODEC.optionalFieldOf("stylesheet", BASE_STYLESHEET));

    private static Codec<PathUiTheme> codec(MapCodec<ResourceLocation> stylesheet) {
        return RecordCodecBuilder.create(instance -> instance.group(
            Codec.string(1,80).fieldOf("name").forGetter(PathUiTheme::name),
            stylesheet.forGetter(PathUiTheme::stylesheet),
            ResourceLocation.CODEC.optionalFieldOf("renderer",PLAIN).forGetter(PathUiTheme::renderer),
            PathThemeColors.CODEC.forGetter(PathUiTheme::colorScheme),
            Codec.STRING.listOf().optionalFieldOf("inverted_patterns",List.of()).forGetter(PathUiTheme::invertedPatterns),
            Codec.BOOL.optionalFieldOf("solid_background",false).forGetter(PathUiTheme::solidBackground),
            Codec.BOOL.optionalFieldOf("animated",true).forGetter(PathUiTheme::animated),
            ResourceLocation.CODEC.optionalFieldOf("background_image").forGetter(PathUiTheme::backgroundImage),
            Codec.unboundedMap(Codec.STRING,ResourceLocation.CODEC).optionalFieldOf("images",Map.of()).forGetter(PathUiTheme::images),
            Codec.unboundedMap(ResourceLocation.CODEC,ResourceLocation.CODEC).optionalFieldOf("icons",Map.of()).forGetter(PathUiTheme::icons),
            Codec.unboundedMap(Codec.STRING,Codec.floatRange(0,1)).optionalFieldOf("opacity",Map.of()).forGetter(PathUiTheme::opacity),
            Codec.BOOL.optionalFieldOf("blur_tooltip_background",false).forGetter(PathUiTheme::blurTooltipBackground)
        ).apply(instance,PathUiTheme::new));
    }
    public PathUiTheme {
        Objects.requireNonNull(backgroundImage);
        Objects.requireNonNull(colorScheme);invertedPatterns=List.copyOf(invertedPatterns);
        images=Map.copyOf(images);icons=Map.copyOf(icons);opacity=Map.copyOf(opacity);
        if(opacity.values().stream().anyMatch(value -> !(value>=0 && value<=1)))throw Texts.error("srps.ui_theme.invalid_opacity");
    }
    public PathUiTheme(String name, ResourceLocation stylesheet, ResourceLocation renderer, PathThemeColors colorScheme,
                       List<String> invertedPatterns, boolean solidBackground, boolean animated, Optional<ResourceLocation> backgroundImage,
                       Map<String,ResourceLocation> images, Map<ResourceLocation,ResourceLocation> icons, Map<String,Float> opacity) {
        this(name, stylesheet, renderer, colorScheme, invertedPatterns, solidBackground, animated,
            backgroundImage, images, icons, opacity, false);
    }
    public PathUiTheme(String name, ResourceLocation stylesheet, ResourceLocation renderer, Map<String,Integer> colors,
                       List<String> invertedPatterns, boolean solidBackground, boolean animated, Optional<ResourceLocation> backgroundImage,
                       Map<String,ResourceLocation> images, Map<ResourceLocation,ResourceLocation> icons, Map<String,Float> opacity) {
        this(name, stylesheet, renderer, new PathThemeColors(Optional.empty(), colors), invertedPatterns, solidBackground,
            animated, backgroundImage, images, icons, opacity);
    }
    public PathUiTheme(String name, ResourceLocation stylesheet, ResourceLocation renderer, Map<String,Integer> colors,
                       List<String> invertedPatterns, boolean solidBackground, boolean animated, Optional<ResourceLocation> backgroundImage) {
        this(name, stylesheet, renderer, colors, invertedPatterns, solidBackground, animated, backgroundImage, Map.of(), Map.of(), Map.of());
    }
    public PathUiTheme(String name, ResourceLocation stylesheet, ResourceLocation renderer, Map<String,Integer> colors,
                       List<String> invertedPatterns, boolean solidBackground, boolean animated) {
        this(name, stylesheet, renderer, colors, invertedPatterns, solidBackground, animated, Optional.empty());
    }
    public PathUiTheme(String name,ResourceLocation stylesheet,ResourceLocation renderer) {
        this(name,stylesheet,renderer,Map.of(),List.of(),false,true);
    }
    public PathUiTheme(String name, DyeColor accent) {
        this(name, BASE_STYLESHEET, PLAIN, new PathThemeColors(Optional.of(new PathThemeColors.Palette(accent.getTextureDiffuseColor() & 0xFFFFFF)), Map.of()),
            List.of(), false, true, Optional.empty(), Map.of(), Map.of(), Map.of());
    }
    public PathUiTheme(String name,ResourceLocation stylesheet,ResourceLocation renderer,
                       Map<String,Integer> colors,List<String> invertedPatterns) {
        this(name,stylesheet,renderer,colors,invertedPatterns,false,true);
    }
    public Map<String,Integer> colors() { return colorScheme.resolved(); }
    public int color(String role,int fallback) {return colors().containsKey(role)?(fallback&0xFF000000)|colors().get(role):fallback;}
    public int patternColor(String pattern,int original) {
        if(pattern.equals("tooltip_watermark") && !colors().containsKey(pattern) && !invertedPatterns.contains(pattern))pattern="watermark";
        int value=invertedPatterns.contains(pattern)?(original&0xFF000000)|(~original&0xFFFFFF):original;
        return color(pattern,value);
    }
}
