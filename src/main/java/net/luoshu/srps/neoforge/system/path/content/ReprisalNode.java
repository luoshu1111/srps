package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.world.entity.*;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.system.path.destruction.Ravage;

public final class ReprisalNode extends DestructionNode<Integer> {
    public ReprisalNode() {
        super("reprisal",Codec.intRange(1,5).optionalFieldOf("tier",1),1,PathNodeType.Role.RESULT,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false),new PathNodeType.Port("ravage",PathNodeType.ValueType.PATH_PARAMETER,false)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),Category.ACTION);
    }
    @Override public Iterable<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        return () -> context.optionalTargets(input,null).stream().distinct()
            .map(target -> reflect(context,node,input,target)).filter(Objects::nonNull).iterator();
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var targets=context.optionalTargets(input,null);
        return targets.isEmpty()?null:reflect(context,node,input,targets.getFirst());
    }
    private PathAbilityExecution.Frame reflect(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input,Entity target) {
        if(!(target instanceof LivingEntity living))return null;
        var actual=Ravage.reflect(context.player(),living,input.hits(),setting(node),context::allowStep);
        return actual.isEmpty()?null:input.withTargets(List.of(target)).withHits(actual);
    }
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node),1,1);}
    @Override public boolean configurable() {return true;}
    @Override public int actionTier(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node)*.04;}
    @Override public int defaultCost() {return 2;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return parameters(node)-1;}
    @Override public double cost(PathAbilityDesign.Node node) {return defaultCost()+parameterExtraCost(node);}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return Texts.format("srps.destruction.reflection_percent",parameters(node)*4);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,tier);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("reprisal-tier",1,5,1,this::parameters,(n,v) -> configure(n,Math.round(v)),
            new float[]{1,2,3,4,5},IntStream.rangeClosed(1,5).mapToObj(t -> Texts.format("srps.destruction.reflection_percent",t*4)).toArray(String[]::new)));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {
        return IntStream.rangeClosed(1,5).mapToObj(t -> configure(node,t)).toList();
    }
}
