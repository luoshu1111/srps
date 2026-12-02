package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import com.mojang.serialization.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.hunt.HuntMark;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import java.util.*;
import java.util.stream.IntStream;

public final class HuntMarkNode extends HuntTargetNode<Integer> {
    private static final int[] APPLY_COSTS = {1, 2, 4, 6, 8};
    private final boolean apply;

    public HuntMarkNode(boolean apply) {
        this(apply,apply?"apply_hunt_mark":"detonate_hunt_mark",
            apply?Codec.intRange(1,5).optionalFieldOf("tier",1):MapCodec.unit(1));
    }
    private HuntMarkNode(boolean apply,String id,MapCodec<Integer> fields) {
        super(id,fields,1);
        this.apply=apply;
    }
    @Override double affect(PathAbilityExecution context,PathAbilityDesign.Node node,LivingEntity target) {
        return apply?HuntMark.apply(target,parameters(node)):HuntMark.detonate(context.player(),target);
    }
    @Override public Tier tier(PathAbilityDesign.Node node) {return apply?new Tier(parameters(node),1,1):null;}
    @Override public boolean configurable() {return apply;}
    @Override public double cost(PathAbilityDesign.Node node) {return apply?APPLY_COSTS[parameters(node)-1]:defaultCost();}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return cost(node)-defaultCost();}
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
    @Override public List<Component> details(PathAbilityDesign.Node node) {return Texts.lines(apply?"srps.hunt.apply.example":"srps.hunt.detonate.example");}
}
