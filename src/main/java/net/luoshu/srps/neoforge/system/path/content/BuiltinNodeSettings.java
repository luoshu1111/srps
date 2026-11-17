package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import java.util.Optional;

public record BuiltinNodeSettings(int preset,Optional<PathAbilityDesign.RangeSettings> range) {
    public BuiltinNodeSettings(int preset) {this(preset,Optional.empty());}
    public static final BuiltinNodeSettings DEFAULT=new BuiltinNodeSettings(0);
    public static final MapCodec<BuiltinNodeSettings> FIELDS=RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.intRange(0,2000).fieldOf("preset").forGetter(BuiltinNodeSettings::preset),
        PathAbilityDesign.RangeSettings.CODEC.optionalFieldOf("range").forGetter(BuiltinNodeSettings::range)
    ).apply(i,BuiltinNodeSettings::new));
    public static final Codec<BuiltinNodeSettings> CODEC=FIELDS.codec();
    public PathAbilityDesign.Node node(String id,PathAbilityDesign.Kind kind,int x,int y) {
        return new PathAbilityDesign.Node(id,kind,x,y,preset,range.orElse(null));
    }
}

