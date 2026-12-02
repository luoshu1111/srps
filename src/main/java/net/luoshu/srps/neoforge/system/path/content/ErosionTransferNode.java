package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.*;
import java.util.*;
import java.util.stream.*;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.abundance.ErosionTransfer;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;

public final class ErosionTransferNode extends PathGraphNode<Integer> {
    private static final List<Component> DETAILS = NodeExamples.details("srps.node.erosion_transfer.usage",
        NodeExamples.chain(
            "srps.srps_triggers.text_16",
            "srps.srps_triggers.text_14",
            "srps.erosion_transfer_node.text_16"));

    private static final MapCodec<Integer> FIELDS=Codec.intRange(1,10).optionalFieldOf("tier",2);
    private static final double[] RATIOS={-.4,.1,.2,.4,.6,.8,1,1.2,1.4,1.6};
    public ErosionTransferNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:erosion_transfer"),PathNodeType.Role.RESULT,FIELDS.codec(),2,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),
            List.of(new PathNodeType.Port("amount",PathNodeType.ValueType.NUMBER,false),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false),
                new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),SrpsPaths.ABUNDANCE),FIELDS,
            "srps.erosion_transfer_node.text_16","srps.erosion_transfer_node.text_15",Category.ACTION, DETAILS);
    }
    public static double ratio(int tier) {if(tier<1 || tier>10)throw Texts.error("srps.erosion_transfer_node.text_14");return RATIOS[tier-1];}
    @Override public List<net.luoshu.srps.neoforge.system.path.general.PathDefinition.Parameter> requiredPathParameters(PathAbilityDesign.Node node) {return List.of(SrpsPaths.EROSION);}
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(flow.target==null)throw Texts.error("srps.erosion_transfer_node.text_13");
        flow.value=true;flow.position=true;flow.target=node.kind();
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var targets=input.targets().stream().filter(target -> ErosionTransfer.accepts(context.player(),target)).distinct().toList();
        if(targets.isEmpty())return null;
        var settlement=context.settlement();
        var transfer=(ErosionTransfer)settlement.redirect(SrpsPaths.EROSION.id(),() -> new ErosionTransfer(context.player()));
        double amount=transfer.add(targets,ratio(parameters(node)),settlement.totalAfter(SrpsPaths.EROSION,node));
        var first=targets.getFirst();
        return input.withValue(amount).withTargets(targets).withPosition(new PathPositionParameter(first.position(),Optional.of(first)));
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.entities",flow.target!=null,false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.result_number","srps.parameter.position","srps.parameter.entities");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return List.of("srps.parameter.number","srps.parameter.result_number","srps.parameter.position","srps.parameter.entities").contains(parameter);}
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node),1,2);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,tier);}
    @Override public double setting(PathAbilityDesign.Node node) {return ratio(parameters(node));}
    @Override public int defaultCost() {return 4;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return parameters(node)<=2?0:Math.round(.5*(Math.pow(1.6,(parameters(node)-2)*5.0/8)-1)/.6*100)/100.0;}
    @Override public double cost(PathAbilityDesign.Node node) {return parameters(node)==1?2:defaultCost()+parameterExtraCost(node);}
    @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.format("srps.erosion_transfer_node.text_12", PathAbilityDesign.Node.number(setting(node)*100));}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameterText(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        float[] marks={1,2,3,4,5,6,7,8,9,10};String[] labels={"-40%","10%","20%","40%","60%","80%","100%","120%","140%","160%"};
        return List.of(new NumberControl("erosion-transfer-tier",1,10,1,n -> parameters(n),(n,value) -> configure(n,Math.round(value)),marks,labels));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {
        return Stream.concat(Stream.of(node),IntStream.rangeClosed(1,10).filter(tier -> tier!=parameters(node)).mapToObj(node::withActionTier)).toList();
    }
}
