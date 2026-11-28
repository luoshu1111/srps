package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.hunt.HuntMark;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import java.util.*;
import java.util.stream.IntStream;

public final class HuntMarkNode extends PathGraphNode<Integer> {
    private final boolean apply;

    public HuntMarkNode(boolean apply) {
        this(apply,apply?"apply_hunt_mark":"detonate_hunt_mark",
            apply?Codec.intRange(1,5).optionalFieldOf("tier",1):MapCodec.unit(1));
    }
    private HuntMarkNode(boolean apply,String id,MapCodec<Integer> fields) {
        super(new PathNodeType<>(ResourceLocation.fromNamespaceAndPath("srps",id),PathNodeType.Role.RESULT,fields.codec(),1,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false),
                new PathNodeType.Port("amount",PathNodeType.ValueType.NUMBER,false)),SrpsPaths.HUNT),
            fields,"srps.hunt."+id,"srps.hunt."+id+".summary",Category.ACTION);
        this.apply=apply;
    }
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
            double result=apply?HuntMark.apply(living,parameters(node)):HuntMark.detonate(context.player(),living);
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
    @Override public Tier tier(PathAbilityDesign.Node node) {return apply?new Tier(parameters(node),1,1):null;}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,tier);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        if(!apply)return List.of();
        return List.of(new NumberControl("hunt-mark-tier",1,5,1,this::parameters,(n,v) -> configure(n,Math.round(v)),
            new float[]{1,2,3,4,5},new String[]{"1","2","3","4","5"}));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {
        return apply?IntStream.rangeClosed(1,5).mapToObj(t -> configure(node,t)).toList():List.of(node);
    }
    @Override public String presetLabel(PathAbilityDesign.Node node) {return apply?Texts.format("srps.hunt.layers",parameters(node)):"";}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of(apply?"srps.hunt.apply.example":"srps.hunt.detonate.example");}
}
