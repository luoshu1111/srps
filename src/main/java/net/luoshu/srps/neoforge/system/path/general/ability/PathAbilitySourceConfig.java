package net.luoshu.srps.neoforge.system.path.general.ability;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.network.codec.*;

// 独立保存五个来源接口的触发器和条件。
public record PathAbilitySourceConfig(Map<PathType,List<PathAbilityRule>> paths) {
    public static final int SLOT_COUNT=5;
    public static final PathAbilitySourceConfig EMPTY=new PathAbilitySourceConfig(Map.of());
    private static final List<PathAbilityRule> DEFAULTS=Collections.nCopies(SLOT_COUNT,PathAbilityRule.DEFAULT);
    public static final Codec<PathAbilitySourceConfig> CODEC=Codec.unboundedMap(PathType.CODEC,PathAbilityRule.CODEC.sizeLimitedListOf(SLOT_COUNT))
        .xmap(PathAbilitySourceConfig::new,PathAbilitySourceConfig::paths);
    public static final StreamCodec<ByteBuf,PathAbilitySourceConfig> STREAM_CODEC=ByteBufCodecs.fromCodec(CODEC);
    public PathAbilitySourceConfig {
        var copy=new java.util.LinkedHashMap<PathType,List<PathAbilityRule>>();
        paths.forEach((path,rules) -> {
            if(rules.size()!=SLOT_COUNT)throw new IllegalArgumentException("来源配置需要五个接口");
            rules.forEach(PathAbilityRule::validateAvailable);copy.put(path,List.copyOf(rules));
        });
        paths=Map.copyOf(copy);
    }
    public List<PathAbilityRule> rules(PathType path) {return paths.getOrDefault(path,DEFAULTS);}
    public PathAbilitySourceConfig with(PathType path,List<PathAbilityRule> rules) {
        var copy=new java.util.LinkedHashMap<PathType,List<PathAbilityRule>>();copy.putAll(paths);copy.put(path,rules);
        return new PathAbilitySourceConfig(copy);
    }
    public PathAbilitySourceConfig with(PathType path,int index,PathAbilityRule rule) {
        var rules=new ArrayList<>(rules(path));rules.set(index,rule);return with(path,rules);
    }
}
