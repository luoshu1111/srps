package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import com.mojang.serialization.*;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;

public final class EntityPositionNode extends PathGraphNode<Boolean> {
    private static final MapCodec<Boolean> FIELDS=Codec.BOOL.optionalFieldOf("self",false);
    public EntityPositionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:entity_position"),PathNodeType.Role.REGISTRAR,FIELDS.codec(),false,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true)),
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false))),FIELDS,
            "srps.entity_position_node.text_4","srps.entity_position_node.text_3",Category.TARGET);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.position=true;}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var target=parameters(node)?context.player():context.targetOrSelf(input);
        if(target==null || !target.isAlive() || target.level()!=context.player().level())return null;
        return input.withPosition(new PathPositionParameter(target.position(),Optional.of(target)));
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        var activation=new Requirement("srps.parameter.flow",connected,false);
        if(parameters(node))return List.of(activation);
        return List.of(activation,flow.optionalInput(trigger,connected,PathNodeType.ValueType.ENTITY));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.position");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities") && !parameters(node);}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.position");}
    @Override public List<Component> details(PathAbilityDesign.Node node) {
        return NodeExamples.details(parameters(node)?"srps.node.entity_position.self.usage":"srps.node.entity_position.usage", NodeExamples.SELECT_BLOCKS);
    }
    @Override public String parameterText(PathAbilityDesign.Node node) {return parameters(node)?"srps.builtin_node.text_28":"srps.entity_position_node.text_1";}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(List.of(new Option("target","srps.entity_position_node.text_1",n -> !parameters(n),n -> configure(n,false)),
            new Option("self","srps.builtin_node.text_28",this::parameters,n -> configure(n,true)))));
    }
}
