package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import java.util.*;


abstract class HuntTargetNode<P> extends PathGraphNode<P> {
    HuntTargetNode(String id,MapCodec<P> fields,P defaults) {
        super(new PathNodeType<>(ResourceLocation.fromNamespaceAndPath("srps",id),PathNodeType.Role.RESULT,fields.codec(),defaults,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false),
                new PathNodeType.Port("amount",PathNodeType.ValueType.NUMBER,false)),SrpsPaths.HUNT),
            fields,"srps.hunt."+id,"srps.hunt."+id+".summary",Category.ACTION);
    }
    abstract double affect(PathAbilityExecution context,PathAbilityDesign.Node node,LivingEntity target);
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(!flow.hasEntityInput())throw Texts.error("srps.hunt.requires_entity");
        flow.target=node.kind();
        flow.value=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        List<Entity> affected=new ArrayList<>();
        double amount=0;
        for(var target:context.optionalTargets(input,null).stream().distinct().toList()) {
            if(!(target instanceof LivingEntity living) || !PathAbilityExecution.canHarm(context.player(),living))continue;
            double result=affect(context,node,living);
            if(result>0) {
                amount+=result;
                affected.add(target);
            }
        }
        return affected.isEmpty()?null:input.withValue(amount).withTargets(affected).withCharge(null);
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.entities",
            flow.target!=null || trigger.provides(PathNodeType.ValueType.ENTITY),false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.result_number","srps.parameter.entities");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return provided(node).contains(parameter) || parameter.equals("srps.parameter.number");}
}
