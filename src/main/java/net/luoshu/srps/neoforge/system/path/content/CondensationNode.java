package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.entity.monster.CondensedZombie;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.luoshu.srps.neoforge.system.path.abundance.ErosionState;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;

public final class CondensationNode extends PathGraphNode<Integer> {
    private static final MapCodec<Integer> FIELDS=Codec.intRange(1,5).optionalFieldOf("tier",1);
    public CondensationNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:condensation"),PathNodeType.Role.RESULT,FIELDS.codec(),1,
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,true)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),SrpsPaths.ABUNDANCE),FIELDS,
            "srps.condensation_node.text_12","srps.condensation_node.text_11",Category.ACTION);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.target=node.kind();}
    public static int cooldownTicks(ErosionState state) {
        return switch(AbundanceErosion.stage(state.points(),state.terminal())) {case 2 -> 600;case 3 -> 300;case 4 -> 200;default -> 1200;};
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(!context.state().ready(node.id(),context.time()))return null;
        int cooldown=cooldownTicks(AbundanceErosion.syncLevel(context.player()));
        var summons=CondensedZombie.summon(context.player(),parameters(node),input.position()==null?null:input.position().pos(),input.hasPathParameter(SrpsPaths.EROSION.id()));
        if(summons.isEmpty())return null;
        context.state().cooldown(node.id(),context.time(),cooldown);
        return input.withTargets(summons).withFilters(0);
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.entities");}
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.position",connected && (flow.position || trigger.hasPosition()),true));
    }
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.position");}
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return !flow.position && parameter.type()==PathNodeType.ValueType.POSITION;
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.entities");}
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node),1,1);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,tier);}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public int defaultCost() {return 4;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return 2*(parameters(node)-1);}
    @Override public double cost(PathAbilityDesign.Node node) {return defaultCost()+parameterExtraCost(node);}
    @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.format("srps.condensation_node.text_10", parameters(node));}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameterText(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("condensation-tier",1,5,1,n -> parameters(n),(n,value) -> configure(n,Math.round(value)),
            new float[]{1,2,3,4,5},new String[]{"1","2","3","4","5"}));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {
        return IntStream.rangeClosed(1,5).mapToObj(node::withActionTier).toList();
    }
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.condensation_node.text_9","srps.condensation_node.text_8","srps.condensation_node.text_7","srps.condensation_node.text_6","srps.condensation_node.text_5","srps.condensation_node.text_4","srps.condensation_node.text_3","srps.condensation_node.text_2","srps.condensation_node.text_1");
    }
}
