package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import java.util.*;
import java.util.function.*;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;
import net.minecraft.resources.ResourceLocation;

public final class PathParameterSettlement {
    private final List<PathDefinition.Parameter> parameters;
    private final PathAbilityRule.Trigger<?> trigger;
    private final Map<PathDefinition.Parameter,Double> totals=new LinkedHashMap<>();
    private final BiConsumer<PathDefinition.Parameter,Double> finish;
    private final Map<ResourceLocation,DoubleConsumer> redirects=new HashMap<>();
    private int pending=1;
    public PathParameterSettlement(List<PathDefinition.Parameter> parameters,BiConsumer<PathDefinition.Parameter,Double> finish) {
        this(parameters,0,SrpsTriggers.NONE,finish);
    }
    public PathParameterSettlement(List<PathDefinition.Parameter> parameters,long level,PathAbilityRule.Trigger<?> trigger,BiConsumer<PathDefinition.Parameter,Double> finish) {
        this.trigger=trigger;
        this.parameters=List.copyOf(parameters);this.finish=Objects.requireNonNull(finish);
        for(var parameter:parameters)totals.put(parameter,parameter.sourcePoints(level));
    }
    public void passed(PathAbilityDesign.Node node) {
        passed(node,parameters);
    }
    public void ensureParameters(List<PathDefinition.Parameter> active) {
        if(pending==0)throw new IllegalStateException("srps.path_parameter_settlement.text_3");
        for(var parameter:active)totals.putIfAbsent(parameter,0.0);
    }
    public void passed(PathAbilityDesign.Node node,List<PathDefinition.Parameter> active) {
        ensureParameters(active);
        for(var parameter:active) {
            double points=parameter.contribution().applyAsDouble(node),total=totals.get(parameter)+points;
            if(!Double.isFinite(points) || points<0 || !Double.isFinite(total))throw Texts.error("srps.path_parameter_settlement.text_4");
            totals.put(parameter,total);
        }
    }
    public void retain() {if(pending==0)throw new IllegalStateException("srps.path_parameter_settlement.text_3");pending++;}
    public double totalAfter(PathDefinition.Parameter parameter,PathAbilityDesign.Node node) {
        return settlementPoints(parameter,totals.getOrDefault(parameter,0.0)+parameter.contribution().applyAsDouble(node));
    }
    private double settlementPoints(PathDefinition.Parameter parameter,double raw) {
        return parameter==SrpsPaths.EROSION && trigger==SrpsTriggers.IMAGINARY_ENERGY_HIT ? raw*0.1 : raw;
    }
    public DoubleConsumer redirect(ResourceLocation id,Supplier<DoubleConsumer> factory) {
        if(pending==0 || totals.keySet().stream().noneMatch(parameter -> parameter.id().equals(id)))throw Texts.error("srps.path_parameter_settlement.text_2");
        return redirects.computeIfAbsent(id,key -> Objects.requireNonNull(factory.get()));
    }
    public void release() {
        if(pending==0)throw new IllegalStateException("srps.path_parameter_settlement.text_1");
        if(--pending==0)for(var entry:totals.entrySet())if(entry.getValue()>0) {
            var redirect=redirects.get(entry.getKey().id());
            double points=settlementPoints(entry.getKey(),entry.getValue());
            if(redirect!=null)redirect.accept(points);else finish.accept(entry.getKey(),points);
        }
    }
}
