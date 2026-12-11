package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;

abstract class DestructionNode<P> extends PathGraphNode<P> {
    DestructionNode(String id,MapCodec<P> fields,P defaults,PathNodeType.Role role,List<PathNodeType.Port> inputs,List<PathNodeType.Port> outputs,Category category) {
        super(new PathNodeType<>(ResourceLocation.fromNamespaceAndPath("srps",id),role,fields.codec(),defaults,
            inputs,outputs,SrpsPaths.DESTRUCTION),fields,"srps.node."+id+".name","srps.node."+id+".summary",category,
            Texts.lines("srps.node."+id+".usage","srps.node."+id+".example"));
    }
    @Override public List<PathDefinition.Parameter> requiredPathParameters(PathAbilityDesign.Node node) {return List.of(SrpsPaths.RAVAGE);}
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(!flow.hasEntityInput())throw Texts.error("srps.destruction.requires_entity");
        flow.target=node.kind();
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.entities",connected && (flow.target!=null || trigger.hasEventEntity()),false,
            flow.target==null?PathNodeType.ValueType.ENTITY:null));
    }
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities");}
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.entities");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return provided(node).contains(parameter);}
    @Override public boolean configurable() {return false;}
}
