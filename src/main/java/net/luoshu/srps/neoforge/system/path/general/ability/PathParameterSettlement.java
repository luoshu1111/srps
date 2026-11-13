package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;

// 每次接口激活独立累计参数，所有同步与延迟分支结束后仅结算一次。
public final class PathParameterSettlement {
    private final List<PathDefinition.Parameter> parameters;
    private final java.util.Map<PathDefinition.Parameter,Double> totals=new java.util.LinkedHashMap<>();
    private final BiConsumer<PathDefinition.Parameter,Double> finish;
    private final java.util.Map<net.minecraft.resources.ResourceLocation,java.util.function.DoubleConsumer> redirects=new java.util.HashMap<>();
    private int pending=1;
    public PathParameterSettlement(List<PathDefinition.Parameter> parameters,BiConsumer<PathDefinition.Parameter,Double> finish) {
        this(parameters,0,finish);
    }
    public PathParameterSettlement(List<PathDefinition.Parameter> parameters,long level,BiConsumer<PathDefinition.Parameter,Double> finish) {
        this.parameters=List.copyOf(parameters);this.finish=Objects.requireNonNull(finish);
        for(var parameter:parameters)totals.put(parameter,parameter.sourcePoints(level));
    }
    public void passed(PathAbilityDesign.Node node) {
        passed(node,parameters);
    }
    public void ensureParameters(List<PathDefinition.Parameter> active) {
        if(pending==0)throw new IllegalStateException("接口已经结算");
        for(var parameter:active)totals.putIfAbsent(parameter,0.0);
    }
    public void passed(PathAbilityDesign.Node node,List<PathDefinition.Parameter> active) {
        ensureParameters(active);
        for(var parameter:active) {
            double points=parameter.contribution().applyAsDouble(node),total=totals.get(parameter)+points;
            if(!Double.isFinite(points) || points<0 || !Double.isFinite(total))throw new IllegalArgumentException("节点参数点数无效");
            totals.put(parameter,total);
        }
    }
    public void retain() {if(pending==0)throw new IllegalStateException("接口已经结算");pending++;}
    public double total(net.minecraft.resources.ResourceLocation id) {
        for(var entry:totals.entrySet())if(entry.getKey().id().equals(id))return entry.getValue();
        return 0;
    }
    public java.util.function.DoubleConsumer redirect(net.minecraft.resources.ResourceLocation id,java.util.function.Supplier<java.util.function.DoubleConsumer> factory) {
        if(pending==0 || totals.keySet().stream().noneMatch(parameter -> parameter.id().equals(id)))throw new IllegalArgumentException("接口参数不可结算");
        return redirects.computeIfAbsent(id,key -> Objects.requireNonNull(factory.get()));
    }
    public void release() {
        if(pending==0)throw new IllegalStateException("接口重复结算");
        if(--pending==0)for(var entry:totals.entrySet())if(entry.getValue()>0) {
            var redirect=redirects.get(entry.getKey().id());
            if(redirect!=null)redirect.accept(entry.getValue());else finish.accept(entry.getKey(),entry.getValue());
        }
    }
}
