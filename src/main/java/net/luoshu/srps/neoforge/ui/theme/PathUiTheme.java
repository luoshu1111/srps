package net.luoshu.srps.neoforge.ui.theme;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

public record PathUiTheme(String name, ResourceLocation stylesheet, ResourceLocation renderer,
                          java.util.Map<String,Integer> colors, java.util.List<String> invertedPatterns, boolean solidBackground, boolean animated) {
    private static final Codec<Integer> RGB=Codec.STRING.comapFlatMap(value -> {
        if(!value.matches("#?[0-9a-fA-F]{6}"))return com.mojang.serialization.DataResult.error(() -> Texts.format("srps.path_ui_theme.text_2", value));
        return com.mojang.serialization.DataResult.success(Integer.parseInt(value.replace("#",""),16));
    },value -> String.format(java.util.Locale.ROOT,"%06X",value));
    public static final Codec<PathUiTheme> CODEC=RecordCodecBuilder.create(instance -> instance.group(
        Codec.string(1,80).fieldOf("name").forGetter(PathUiTheme::name),
        ResourceLocation.CODEC.fieldOf("stylesheet").forGetter(PathUiTheme::stylesheet),
        ResourceLocation.CODEC.optionalFieldOf("renderer",ResourceLocation.parse("srps:plain")).forGetter(PathUiTheme::renderer),
        Codec.unboundedMap(Codec.STRING,RGB).optionalFieldOf("colors",java.util.Map.of()).forGetter(PathUiTheme::colors),
        Codec.STRING.listOf().optionalFieldOf("inverted_patterns",java.util.List.of()).forGetter(PathUiTheme::invertedPatterns),
        Codec.BOOL.optionalFieldOf("solid_background",false).forGetter(PathUiTheme::solidBackground),
        Codec.BOOL.optionalFieldOf("animated",true).forGetter(PathUiTheme::animated)
    ).apply(instance,PathUiTheme::new));
    public PathUiTheme {
        colors=java.util.Map.copyOf(colors);invertedPatterns=java.util.List.copyOf(invertedPatterns);
        if(colors.values().stream().anyMatch(value -> value<0 || value>0xFFFFFF))throw Texts.error("srps.path_ui_theme.text_1");
    }
    public PathUiTheme(String name,ResourceLocation stylesheet,ResourceLocation renderer) {
        this(name,stylesheet,renderer,java.util.Map.of(),java.util.List.of(),false,true);
    }
    public PathUiTheme(String name,ResourceLocation stylesheet,ResourceLocation renderer,
                       java.util.Map<String,Integer> colors,java.util.List<String> invertedPatterns) {
        this(name,stylesheet,renderer,colors,invertedPatterns,false,true);
    }
    public int color(String role,int fallback) {return colors.containsKey(role)?(fallback&0xFF000000)|colors.get(role):fallback;}
    public int patternColor(String pattern,int original) {
        int value=invertedPatterns.contains(pattern)?(original&0xFF000000)|(~original&0xFFFFFF):original;
        return color(pattern,value);
    }
}
