package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.resources.ResourceLocation;

public final class AmberCrystalNode extends PathGraphNode<AmberCrystalNode.Settings> {
    public record Settings(int tier,boolean shell) {}
    private static final MapCodec<Settings> FIELDS=RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.intRange(1,10).optionalFieldOf("tier",5).forGetter(Settings::tier),
        Codec.BOOL.optionalFieldOf("shell",false).forGetter(Settings::shell)
    ).apply(i,Settings::new));
    public AmberCrystalNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:amber_create"),PathNodeType.Role.RESULT,FIELDS.codec(),new Settings(5,false),
            List.of(new PathNodeType.Port("direction",PathNodeType.ValueType.VECTOR,true),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,true),new PathNodeType.Port("duration",PathNodeType.ValueType.NUMBER,true)),
            List.of(new PathNodeType.Port("blocks",PathNodeType.ValueType.BLOCK,false),new PathNodeType.Port("crystals",PathNodeType.ValueType.CRYSTALS,false)),SrpsPaths.PRESERVATION),FIELDS,
            "srps.node.amber_create.name","srps.node.amber_create.summary",Category.ACTION);
    }
    public static int count(int capacity,int tier) {
        if(capacity<1 || tier<1 || tier>10)throw Texts.error("srps.amber.invalid_tier");
        return (int)((capacity*(long)tier+9)/10);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        flow.block=true;flow.position=true;flow.crystals=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var player=context.player();
        var origin=input.position()==null?player.position().add(player.getLookAngle().multiply(1,0,1).normalize().scale(3)):input.position().pos();
        int amount=count(AmberCrystals.capacity(PathData.getLevel(player,SrpsPaths.PRESERVATION)),parameters(node).tier());
        var vector=input.hasDirection()?input.motionDirection().resolve(origin):player.getLookAngle();
        var facing=Math.abs(vector.x)>Math.abs(vector.z)?(vector.x<0?net.minecraft.core.Direction.WEST:net.minecraft.core.Direction.EAST)
            :(vector.z<0?net.minecraft.core.Direction.NORTH:net.minecraft.core.Direction.SOUTH);
        var shape=new PathShapeParameter(parameters(node).shell()?PathShapeParameter.Form.SHELL:PathShapeParameter.Form.WALL,facing);
        var created=AmberCrystals.create(player,origin,shape,amount,input.value()==null?3:input.value());
        return created.isEmpty()?null:input.withBlock(new PathBlockParameter(created.stream().map(crystal -> crystal.getBlockPos()).toList(),Optional.of(player)))
            .withCrystals(created.stream().map(crystal -> crystal.id).toList());
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.direction",flow.direction,true),new Requirement("srps.parameter.position",flow.position,true),new Requirement("srps.parameter.number",flow.value,true));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.block","srps.parameter.position","srps.parameter.crystals");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.block") || parameter.equals("srps.parameter.position") || parameter.equals("srps.parameter.crystals");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.direction") || parameter.equals("srps.parameter.position") || parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");}
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node).tier(),1,5);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,new Settings(tier,parameters(node).shell()));}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node).tier()/5.0;}
    @Override public int defaultCost() {return 3;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return parameters(node).tier()<=5?0:Math.round(net.luoshu.srps.neoforge.config.PathAbilityConfig.skillTierExtraCost()*(Math.pow(1.6,parameters(node).tier()-5)-1)/.6*100)/100.0;}
    @Override public double cost(PathAbilityDesign.Node node) {return parameters(node).tier()<=5?Math.round(3*Math.max(.5,setting(node))*100)/100.0:3+parameterExtraCost(node);}
    @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.format("srps.amber.shape_quantity",parameters(node).shell()?"srps.shape.shell":"srps.shape.wall",parameters(node).tier()*10);}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameterText(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(List.of(
            new Option("wall","srps.shape.wall",n -> !parameters(n).shell(),n -> withShape(n,false)),
            new Option("shell","srps.shape.shell",n -> parameters(n).shell(),n -> withShape(n,true)))),new NumberControl("amber-tier",1,10,1,n -> parameters(n).tier(),(n,value) -> withActionTier(n,Math.round(value)),
            new float[]{1,2,3,4,5,6,7,8,9,10},new String[]{"1","2","3","4","5","6","7","8","9","10"}));
    }
    public PathAbilityDesign.Node withShape(PathAbilityDesign.Node node,boolean shell) {return configure(node,new Settings(parameters(node).tier(),shell));}
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {return java.util.stream.IntStream.rangeClosed(1,10).mapToObj(node::withActionTier).toList();}
    @Override public ResourceLocation icon() {return ResourceLocation.parse("srps:textures/ui/ability_nodes/transfigure.png");}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.node.amber_create.usage","srps.node.amber_create.example");}
}
