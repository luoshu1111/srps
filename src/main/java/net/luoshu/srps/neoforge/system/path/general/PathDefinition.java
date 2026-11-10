package net.luoshu.srps.neoforge.system.path.general;

import net.luoshu.srps.neoforge.system.path.general.ability.PathNodeAffinities;
import java.util.*;
import java.util.function.Consumer;
import net.neoforged.bus.api.IEventBus;

// 命途静态定义不依赖客户端组件或玩家运行状态。
public record PathDefinition(String label,net.minecraft.resources.ResourceLocation icon,boolean enabled,boolean abilities,List<Integer> growthWeights,
    boolean fallbackUnlock,List<String> unlockConditions,List<String> pointSources,List<Milestone> milestones,
    Consumer<IEventBus> events,Optional<Palette> palette,PathNodeAffinities.Status defaultAffinity) {
    public record Milestone(long level,String title,String description) {}
    public record Palette(int first,int middle,int last) {
        public Palette {if(((first|middle|last)&0xFF000000)!=0)throw new IllegalArgumentException("主题色须为六位 RGB");}
        public int color(int index) {return List.of(first,middle,last).get(index);}
    }
    public PathDefinition {
        Objects.requireNonNull(label);Objects.requireNonNull(icon);Objects.requireNonNull(events);Objects.requireNonNull(palette);Objects.requireNonNull(defaultAffinity);
        growthWeights=List.copyOf(growthWeights);unlockConditions=List.copyOf(unlockConditions);
        pointSources=List.copyOf(pointSources);milestones=List.copyOf(milestones);
        if(growthWeights.size()!=5 || growthWeights.stream().anyMatch(n -> n<0) || growthWeights.stream().mapToInt(Integer::intValue).sum()!=90)
            throw new IllegalArgumentException("命途成长权重必须为五项非负数且合计90");
    }
}
