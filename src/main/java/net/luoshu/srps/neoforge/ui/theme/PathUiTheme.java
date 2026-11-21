package net.luoshu.srps.neoforge.ui.theme;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

public record PathUiTheme(String name, ResourceLocation stylesheet, ResourceLocation renderer,
                          Map<String,Integer> colors, List<String> invertedPatterns, boolean solidBackground, boolean animated) {
    private static final Codec<Integer> RGB=Codec.STRING.comapFlatMap(value -> {
        if(!value.matches("#?[0-9a-fA-F]{6}"))return DataResult.error(() -> Texts.format("srps.path_ui_theme.text_2", value));
        return DataResult.success(Integer.parseInt(value.replace("#",""),16));
    },value -> String.format(Locale.ROOT,"%06X",value));
    public static final Codec<PathUiTheme> CODEC=RecordCodecBuilder.create(instance -> instance.group(
        Codec.string(1,80).fieldOf("name").forGetter(PathUiTheme::name),
        ResourceLocation.CODEC.fieldOf("stylesheet").forGetter(PathUiTheme::stylesheet),
        ResourceLocation.CODEC.optionalFieldOf("renderer",ResourceLocation.parse("srps:plain")).forGetter(PathUiTheme::renderer),
        Codec.unboundedMap(Codec.STRING,RGB).optionalFieldOf("colors",Map.of()).forGetter(PathUiTheme::colors),
        Codec.STRING.listOf().optionalFieldOf("inverted_patterns",List.of()).forGetter(PathUiTheme::invertedPatterns),
        Codec.BOOL.optionalFieldOf("solid_background",false).forGetter(PathUiTheme::solidBackground),
        Codec.BOOL.optionalFieldOf("animated",true).forGetter(PathUiTheme::animated)
    ).apply(instance,PathUiTheme::new));
    public PathUiTheme {
        colors=Map.copyOf(colors);invertedPatterns=List.copyOf(invertedPatterns);
        if(colors.values().stream().anyMatch(value -> value<0 || value>0xFFFFFF))throw Texts.error("srps.path_ui_theme.text_1");
    }
    public PathUiTheme(String name,ResourceLocation stylesheet,ResourceLocation renderer) {
        this(name,stylesheet,renderer,Map.of(),List.of(),false,true);
    }
    public PathUiTheme(String name,ResourceLocation stylesheet,ResourceLocation renderer,
                       Map<String,Integer> colors,List<String> invertedPatterns) {
        this(name,stylesheet,renderer,colors,invertedPatterns,false,true);
    }
    public int color(String role,int fallback) {return colors.containsKey(role)?(fallback&0xFF000000)|colors.get(role):fallback;}
    public int patternColor(String pattern,int original) {
        if(pattern.equals("tooltip_watermark") && !colors.containsKey(pattern) && !invertedPatterns.contains(pattern))pattern="watermark";
        int value=invertedPatterns.contains(pattern)?(original&0xFF000000)|(~original&0xFFFFFF):original;
        return color(pattern,value);
    }
}
