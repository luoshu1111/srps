package net.luoshu.srps.neoforge.path.propagation;

import com.mojang.serialization.Codec;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.talent.AffixType;

// 保存对非玩家生效的通用词条及原始档位。
public record InheritedGenes(Map<AffixType,Integer> tiers) {
    public static final Set<AffixType> POOL=Set.of(AffixType.SPEED,AffixType.DEFENSE,AffixType.DAMAGE,AffixType.HEALING);
    public static final InheritedGenes EMPTY=new InheritedGenes(Map.of());
    public static final Codec<InheritedGenes> CODEC=Codec.unboundedMap(AffixType.CODEC,Codec.intRange(0,9)).xmap(InheritedGenes::new,InheritedGenes::tiers);
    public InheritedGenes {
        var copy=new EnumMap<AffixType,Integer>(AffixType.class);
        tiers.forEach((a,t) -> {if(POOL.contains(a) && t>=0 && t<=9)copy.put(a,t);});
        tiers=Map.copyOf(copy);
        if(tiers.size()>3)throw new IllegalArgumentException("Too many inherited affixes");
    }
    public int tier(AffixType affix) {return tiers.getOrDefault(affix,-1);}
}
