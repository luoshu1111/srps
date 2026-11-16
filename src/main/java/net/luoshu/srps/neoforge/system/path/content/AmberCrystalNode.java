package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Optional;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.resources.ResourceLocation;

public final class AmberCrystalNode extends PathGraphNode<Integer> {
    private static final MapCodec<Integer> FIELDS=Codec.intRange(1,10).optionalFieldOf("tier",5);
    public AmberCrystalNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:amber_create"),PathNodeType.Role.RESULT,FIELDS.codec(),5,
            List.of(new PathNodeType.Port("shape",PathNodeType.ValueType.SHAPE,false),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,true)),
            List.of(new PathNodeType.Port("blocks",PathNodeType.ValueType.BLOCK,false)),SrpsPaths.PRESERVATION),FIELDS,
            "srps.node.amber_create.name","srps.node.amber_create.summary",Category.ACTION);
    }
    public static int count(int capacity,int tier) {
        if(capacity<1 || tier<1 || tier>10)throw Texts.error("srps.amber.invalid_tier");
        return (int)((capacity*(long)tier+9)/10);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(!flow.shape)throw Texts.error("srps.amber.requires_shape");flow.block=true;flow.position=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(input.shape()==null)return null;
        var player=context.player();
        var origin=input.position()==null?player.position().add(player.getLookAngle().multiply(1,0,1).normalize().scale(3)):input.position().pos();
        int amount=count(AmberCrystals.capacity(PathData.getLevel(player,SrpsPaths.PRESERVATION)),parameters(node));
        var created=AmberCrystals.create(player,origin,input.shape(),amount);
        return created.isEmpty()?null:input.withBlock(new PathBlockParameter(created.stream().map(crystal -> crystal.getBlockPos()).toList(),Optional.of(player)));
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.shape",flow.shape,false),new Requirement("srps.parameter.position",flow.position,true));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.block","srps.parameter.position");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.block") || parameter.equals("srps.parameter.position");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.shape") || parameter.equals("srps.parameter.position");}
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node),1,5);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,tier);}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node)/5.0;}
    @Override public int defaultCost() {return 3;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return parameters(node)<=5?0:Math.round(net.luoshu.srps.neoforge.config.PathAbilityConfig.skillTierExtraCost()*(Math.pow(1.6,parameters(node)-5)-1)/.6*100)/100.0;}
    @Override public double cost(PathAbilityDesign.Node node) {return parameters(node)<=5?Math.round(3*Math.max(.5,setting(node))*100)/100.0:3+parameterExtraCost(node);}
    @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.format("srps.amber.quantity_ratio",parameters(node)*10);}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameterText(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("amber-tier",1,10,1,this::parameters,(n,value) -> configure(n,Math.round(value)),
            new float[]{1,2,3,4,5,6,7,8,9,10},new String[]{"1","2","3","4","5","6","7","8","9","10"}));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {return java.util.stream.IntStream.rangeClosed(1,10).mapToObj(node::withActionTier).toList();}
    @Override public ResourceLocation icon() {return ResourceLocation.parse("srps:textures/ui/ability_nodes/transfigure.png");}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.node.amber_create.usage","srps.node.amber_create.example");}
}
