package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;

public final class BoxSelectNode extends PathGraphNode<Unit> {
    private static final MapCodec<Unit> FIELDS=MapCodec.unit(Unit.INSTANCE);
    public BoxSelectNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:box_select"),PathNodeType.Role.RESULT,FIELDS.codec(),Unit.INSTANCE,
            List.of(PathNodeType.Port.IMAGINARY_ENERGY,new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false)),
            List.of(new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false))),FIELDS,
            "srps.node.box_select.name","srps.node.box_select.summary",Category.ACTION);
    }
    @Override public boolean configurable() {return false;}
    @Override public boolean usesResultCooldown(PathAbilityRule.Trigger<?> trigger) {return false;}
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.block=true;}
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(!hasBlocks(flow,trigger))throw Texts.error("srps.node.box_select.requires_blocks");
        if(!flow.position && !trigger.hasPosition())throw Texts.error("srps.block_range_node.text_12");
    }
    private boolean hasBlocks(PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        return flow.block || trigger.outputs().stream().anyMatch(p -> p.type()==PathNodeType.ValueType.BLOCK);
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        return context.boxSelect(node,input);
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        var required=new ArrayList<>(super.requirements(node,flow,trigger,connected,energy));
        required.add(new Requirement("srps.parameter.flow",connected,false));
        required.add(new Requirement("srps.parameter.block",connected && hasBlocks(flow,trigger),false));
        required.add(new Requirement("srps.parameter.position",connected && (flow.position || trigger.hasPosition()),false));
        return List.copyOf(required);
    }
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return super.consumesTriggerParameter(node,flow,parameter) || !flow.position && parameter.type()==PathNodeType.ValueType.POSITION || !flow.block && parameter.type()==PathNodeType.ValueType.BLOCK;
    }
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("srps.parameter.block") || parameter.equals("srps.parameter.position");
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.block");}
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.block");}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.node.box_select.usage","srps.node.box_select.example");}
}
