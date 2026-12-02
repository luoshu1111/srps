package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;

public final class CollisionNode extends PathGraphNode<Integer> {
    private static final MapCodec<Integer> FIELDS=Codec.intRange(1,5).fieldOf("limit");

    public CollisionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:collision"),PathNodeType.Role.MODIFIER,FIELDS.codec(),1,
            List.of(new PathNodeType.Port("sources",PathNodeType.ValueType.ENTITIES,true)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false),
                new PathNodeType.Port("strength",PathNodeType.ValueType.NUMBER,false))),FIELDS,
            "srps.node.collision.name","srps.node.collision.summary",Category.OPERATOR,
            NodeExamples.details("srps.node.collision.usage",NodeExamples.chain("srps.builtin_node.text_28",
                "srps.node.collision.name","srps.srps_triggers.text_15")));
    }

    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.target=node.kind();flow.value=true;flow.stores=0;}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        throw Texts.error("srps.node.collision.separate_hits");
    }
    @Override public List<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        return CollisionWindow.start(context,node,input,parameters(node));
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(flow.optionalInput(trigger,connected,PathNodeType.ValueType.ENTITY));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.entities","srps.parameter.number");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities");
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {
        return parameter.equals("srps.parameter.entities") || parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");
    }
    @Override public PathAbilityDesign.Kind initialTarget() {return SrpsAbilityNodes.SELF;}
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of(SrpsPaths.TRAILBLAZE);}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public double cost(PathAbilityDesign.Node node) {return defaultCost()*setting(node);}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return Texts.format("srps.node.collision.limit",parameters(node));}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("collision-limit",1,5,1,this::setting,(n,v) -> configure(n,Math.round(v)),
            new float[]{1,2,3,4,5},new String[]{"1","2","3","4","5"}));
    }
}
