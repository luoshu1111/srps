package net.luoshu.srps.neoforge.system.path.general;

import net.luoshu.srps.neoforge.system.path.general.ability.PathNodeAffinities;
import java.util.*;
import java.util.function.Consumer;
import net.neoforged.bus.api.IEventBus;

// 命途静态定义不依赖客户端组件或玩家运行状态。
public record PathDefinition(String label,net.minecraft.resources.ResourceLocation icon,boolean enabled,boolean abilities,List<Integer> growthWeights,
    boolean fallbackUnlock,List<String> unlockConditions,List<String> pointSources,List<Milestone> milestones,
    Consumer<IEventBus> events,Optional<Palette> palette,PathNodeAffinities.Status defaultAffinity,List<Parameter> parameters) {
    public record Parameter(net.minecraft.resources.ResourceLocation id,String label,double sourcePoints,
        java.util.function.ToDoubleFunction<net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Node> contribution,
        java.util.function.BiConsumer<net.minecraft.server.level.ServerPlayer,Double> settle,
        java.util.function.LongToDoubleFunction sourceGrowth,java.util.function.LongFunction<String> levelDescription) {
        public Parameter(net.minecraft.resources.ResourceLocation id,String label) {this(id,label,0,node -> 0,(player,points) -> {});}
        public Parameter(net.minecraft.resources.ResourceLocation id,String label,double sourcePoints,
            java.util.function.ToDoubleFunction<net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Node> contribution,
            java.util.function.BiConsumer<net.minecraft.server.level.ServerPlayer,Double> settle) {
            this(id,label,sourcePoints,contribution,settle,level -> 0);
        }
        public Parameter(net.minecraft.resources.ResourceLocation id,String label,double sourcePoints,
            java.util.function.ToDoubleFunction<net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Node> contribution,
            java.util.function.BiConsumer<net.minecraft.server.level.ServerPlayer,Double> settle,
            java.util.function.LongToDoubleFunction sourceGrowth) {
            this(id,label,sourcePoints,contribution,settle,sourceGrowth,level -> "");
        }
        public double sourcePoints(long level) {
            double points=sourcePoints+sourceGrowth.applyAsDouble(level);
            if(!Double.isFinite(points) || points<0)throw new IllegalArgumentException("来源成长点数无效");
            return points;
        }
        public Parameter {
            Objects.requireNonNull(id);Objects.requireNonNull(label);Objects.requireNonNull(contribution);Objects.requireNonNull(settle);Objects.requireNonNull(sourceGrowth);Objects.requireNonNull(levelDescription);
            if(!Double.isFinite(sourcePoints) || sourcePoints<0)throw new IllegalArgumentException("来源参数点数无效");
            if(label.isBlank())throw new IllegalArgumentException("命途参数名称不能为空");
        }
    }
    public record Milestone(long level,String title,String description) {}
    public record Palette(int first,int middle,int last) {
        public Palette {if(((first|middle|last)&0xFF000000)!=0)throw new IllegalArgumentException("主题色须为六位 RGB");}
        public int color(int index) {return List.of(first,middle,last).get(index);}
    }
    public PathDefinition {
        Objects.requireNonNull(label);Objects.requireNonNull(icon);Objects.requireNonNull(events);Objects.requireNonNull(palette);Objects.requireNonNull(defaultAffinity);
        growthWeights=List.copyOf(growthWeights);unlockConditions=List.copyOf(unlockConditions);
        pointSources=List.copyOf(pointSources);milestones=List.copyOf(milestones);
        parameters=List.copyOf(parameters);
        if(parameters.stream().map(Parameter::id).distinct().count()!=parameters.size())throw new IllegalArgumentException("命途参数标识重复");
        if(growthWeights.size()!=5 || growthWeights.stream().anyMatch(n -> n<0) || growthWeights.stream().mapToInt(Integer::intValue).sum()!=90)
            throw new IllegalArgumentException("命途成长权重必须为五项非负数且合计90");
    }
    public PathDefinition(String label,net.minecraft.resources.ResourceLocation icon,boolean enabled,boolean abilities,List<Integer> growthWeights,
        boolean fallbackUnlock,List<String> unlockConditions,List<String> pointSources,List<Milestone> milestones,
        Consumer<IEventBus> events,Optional<Palette> palette,PathNodeAffinities.Status defaultAffinity) {
        this(label,icon,enabled,abilities,growthWeights,fallbackUnlock,unlockConditions,pointSources,milestones,events,palette,defaultAffinity,List.of());
    }
}
