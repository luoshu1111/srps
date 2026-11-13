package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.abundance.ErosionTransfer;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;

// 丰饶专属转移节点按接口侵蚀分摊，并输出当前转移量与目标位置。
public final class ErosionTransferNode extends PathGraphNode<Integer> {
    private static final MapCodec<Integer> FIELDS=Codec.intRange(1,10).optionalFieldOf("tier",2);
    private static final double[] RATIOS={-.4,.1,.2,.4,.6,.8,1,1.2,1.4,1.6};
    public ErosionTransferNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:erosion_transfer"),PathNodeType.Role.RESULT,FIELDS.codec(),2,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),
            List.of(new PathNodeType.Port("amount",PathNodeType.ValueType.NUMBER,false),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false),
                new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),SrpsPaths.ABUNDANCE),FIELDS,
            "侵蚀转移","将本次接口侵蚀均摊给目标",Category.ACTION);
    }
    public static double ratio(int tier) {if(tier<1 || tier>10)throw new IllegalArgumentException("转移档位无效");return RATIOS[tier-1];}
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(flow.target==null)throw new IllegalArgumentException("侵蚀转移需要实体");
        flow.value=true;flow.position=true;flow.target=node.kind();
    }
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(trigger.pathParameters(SrpsPaths.ABUNDANCE).stream().noneMatch(parameter -> parameter.id().equals(SrpsPaths.EROSION.id())))
            throw new IllegalArgumentException("当前接口不产生侵蚀");
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var targets=input.targets().stream().filter(target -> ErosionTransfer.accepts(context.player(),target)).distinct().toList();
        if(targets.isEmpty())return null;
        var settlement=context.settlement();
        var transfer=(ErosionTransfer)settlement.redirect(SrpsPaths.EROSION.id(),() -> new ErosionTransfer(context.player()));
        double amount=transfer.add(targets,ratio(parameters(node)),settlement.total(SrpsPaths.EROSION.id())+SrpsPaths.EROSION.contribution().applyAsDouble(node));
        var first=targets.getFirst();
        return input.withValue(amount).withTargets(targets).withPosition(new PathPositionParameter(first.position(),Optional.of(first)));
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("触发",connected,false),new Requirement("任何生物",flow.target!=null,false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("实际效果数字","位置","任何生物");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("任何生物");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return List.of("数字","实际效果数字","位置","任何生物").contains(parameter);}
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node),1,2);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,tier);}
    @Override public double setting(PathAbilityDesign.Node node) {return ratio(parameters(node));}
    @Override public int defaultCost() {return 4;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return parameters(node)<=2?0:Math.round(.5*(Math.pow(1.6,(parameters(node)-2)*5.0/8)-1)/.6*100)/100.0;}
    @Override public double cost(PathAbilityDesign.Node node) {return parameters(node)==1?2:defaultCost()+parameterExtraCost(node);}
    @Override public String parameterText(PathAbilityDesign.Node node) {return "分摊 "+PathAbilityDesign.Node.number(setting(node)*100)+"%";}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameterText(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        float[] marks={1,2,3,4,5,6,7,8,9,10};String[] labels={"-40%","10%","20%","40%","60%","80%","100%","120%","140%","160%"};
        return List.of(new NumberControl("erosion-transfer-tier",1,10,1,n -> parameters(n),(n,value) -> configure(n,Math.round(value)),marks,labels));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(node),IntStream.rangeClosed(1,10).filter(tier -> tier!=parameters(node)).mapToObj(node::withActionTier)).toList();
    }
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("多个目标均摊，承受不了的部分留给自身","负档使自身本次侵蚀增加40%","超过100%扣自身累计侵蚀，保留等级底值","后续节点参与分摊，数字输出当前已知转移量","位置取第一个目标，多次转移按剩余份额计算",
            "生物侵蚀上限100，增加生命上限与攻击","20点被动转中立，40点中立转敌对","40点起无法繁殖","80点起主动攻击其他生物，减速变为加速",
            "避让更高侵蚀阶段，同阶段不攻击同类","100点死亡时恢复一半生命，冷却2分钟");
    }
}
