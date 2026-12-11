package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.world.entity.*;
import net.minecraft.util.Unit;

public final class DamageRatioNode extends DestructionNode<Unit> {
    public DamageRatioNode() {
        super("damage_ratio",MapCodec.unit(Unit.INSTANCE),Unit.INSTANCE,PathNodeType.Role.REGISTRAR,
            List.of(new PathNodeType.Port("damage",PathNodeType.ValueType.NUMBER,false),new PathNodeType.Port("entity",PathNodeType.ValueType.ENTITY,true),
                new PathNodeType.Port("ravage",PathNodeType.ValueType.PATH_PARAMETER,false)),
            List.of(new PathNodeType.Port("number",PathNodeType.ValueType.NUMBER,false)),Category.NUMBER);
    }
    private static boolean damageSource(PathAbilityRule.Trigger<?> trigger) {return trigger==SrpsTriggers.HURT || trigger==SrpsTriggers.HIT;}
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(!flow.value && !damageSource(trigger))throw Texts.error("srps.destruction.requires_damage");
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.value=true;flow.stores=0;}
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        boolean eventEntity=trigger!=SrpsTriggers.HURT && trigger.hasEventEntity();
        return List.of(new Requirement("srps.srps_triggers.text_15",connected && (flow.value || damageSource(trigger)),false,
                !flow.value && damageSource(trigger)?PathNodeType.ValueType.NUMBER:null),
            new Requirement("srps.parameter.entities",connected && (flow.target!=null || eventEntity),true,
                flow.target==null && eventEntity?PathNodeType.ValueType.ENTITY:null));
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var entity=input.hasTargets()?input.targets().stream().filter(LivingEntity.class::isInstance).findFirst().orElse(null):context.injuredEntity();
        if(!input.hasTargets() && entity==null)entity=context.targetOrSelf(input);
        if(!(entity instanceof LivingEntity living) || living.level()!=context.player().level())return null;
        double damage=input.value()==null?context.eventValue():input.value();
        return input.withValue(Math.clamp(Math.floor(10*damage/living.getMaxHealth()),0,10)).withCharge(null);
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.number");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {
        return parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");
    }
    @Override public int defaultCost() {return 2;}
}
