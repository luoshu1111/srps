package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.minecraft.world.phys.Vec3;

public final class AmberCrystalNode extends PathGraphNode<AmberCrystalNode.Settings> {
    public record Settings(int tier,PathShapeParameter.Form shape) {
        public boolean shell() {return shape==PathShapeParameter.Form.SHELL;}
    }
    private static final MapCodec<Settings> FIELDS=RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.intRange(1,10).optionalFieldOf("tier",5).forGetter(Settings::tier),
        Codec.BOOL.optionalFieldOf("shell",false).forGetter(Settings::shell),
        PathShapeParameter.Form.CODEC.optionalFieldOf("shape").forGetter(settings -> Optional.of(settings.shape()))
    ).apply(i,(tier,shell,shape) -> new Settings(tier,shape.orElse(shell?PathShapeParameter.Form.SHELL:PathShapeParameter.Form.WALL))));
    public AmberCrystalNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:amber_create"),PathNodeType.Role.RESULT,FIELDS.codec(),new Settings(5,PathShapeParameter.Form.WALL),
            List.of(new PathNodeType.Port("direction",PathNodeType.ValueType.VECTOR,true),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,true),new PathNodeType.Port("duration",PathNodeType.ValueType.NUMBER,true),new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true)),
            List.of(new PathNodeType.Port("blocks",PathNodeType.ValueType.BLOCK,false),new PathNodeType.Port("crystals",PathNodeType.ValueType.CRYSTALS,false)),SrpsPaths.PRESERVATION),FIELDS,
            "srps.node.amber_create.name","srps.node.amber_create.summary",Category.ACTION);
    }
    public static int count(int capacity,int tier) {
        if(capacity<1 || tier<1 || tier>10)throw Texts.error("srps.amber.invalid_tier");
        return (int)((capacity*(long)tier+9)/10);
    }
    @Override public boolean usesResultCooldown(PathAbilityRule.Trigger<?> trigger) {return false;}
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        flow.block=true;flow.position=true;flow.crystals=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var player=context.player();
        var target=context.targetOrSelf(input);
        if(target==null || !target.isAlive() || target.level()!=player.level())return null;
        if (input.position()!=null && !input.position().isIn(player.level())) return null;
        var origin=input.position()==null?target.position().add(target.getLookAngle().multiply(1,0,1).normalize().scale(3)):input.position().pos();
        int amount=count(AmberCrystals.capacity(PathData.getLevel(player,SrpsPaths.PRESERVATION)),parameters(node).tier());
        var form=parameters(node).shape();
        var fallback=form==PathShapeParameter.Form.WALL?target.getLookAngle().multiply(1,0,1):new Vec3(0,1,0);
        var direction=context.optionalDirection(input);
        var vector=direction!=null && !parameters(node).shell()?direction.resolve(origin):fallback;
        if(vector.lengthSqr()<1.0E-12)vector=fallback;
        var shape=new PathShapeParameter(form,vector);
        var generation=new PathBlockParameter.Generation(node.id(),BlockPos.containing(origin));
        var previous=new HashSet<UUID>();
        for(var selection:context.previousSelections(node.id())) {
            var preserved=selection.previousGrowth(player,generation,input);
            if(preserved!=null)return preserved;
            previous.addAll(selection.crystalIds());
        }
        var created=AmberCrystals.create(player,origin,shape,amount,context.optionalNumber(input,3),previous,generation);
        if(created.isEmpty())return null;
        return input.withBlock(new PathBlockParameter(created.stream().map(crystal -> crystal.getBlockPos()).toList(),Optional.of(player),List.of(),generation))
            .withCrystals(created.stream().map(crystal -> crystal.id).toList());
    }
    @Override public Iterable<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(input.targets().size()<=1 || input.position()!=null)return super.executeFrames(context,node,input);
        return () -> input.targets().stream().map(target -> execute(context,node,input.withTargets(List.of(target)))).filter(Objects::nonNull).iterator();
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        var requirements=new ArrayList<Requirement>();
        requirements.add(new Requirement("srps.parameter.flow",connected,false));
        requirements.add(flow.optionalInput(trigger,connected,PathNodeType.ValueType.ENTITY));
        if(!parameters(node).shell())requirements.add(flow.optionalInput(trigger,connected,PathNodeType.ValueType.VECTOR));
        requirements.add(flow.optionalInput(trigger,connected,PathNodeType.ValueType.POSITION));
        requirements.add(flow.optionalInput(trigger,connected,PathNodeType.ValueType.NUMBER));
        return List.copyOf(requirements);
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.block","srps.parameter.position","srps.parameter.crystals");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.block") || parameter.equals("srps.parameter.position") || parameter.equals("srps.parameter.crystals");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities") || parameter.equals("srps.parameter.direction") && !parameters(node).shell() || parameter.equals("srps.parameter.position") || parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");}
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node).tier(),1,5);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,new Settings(tier,parameters(node).shape()));}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node).tier()/5.0;}
    @Override public int defaultCost() {return 3;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return parameters(node).tier()<=5?0:Math.round(PathAbilityConfig.skillTierExtraCost()*(Math.pow(1.6,parameters(node).tier()-5)-1)/.6*100)/100.0;}
    @Override public double cost(PathAbilityDesign.Node node) {return parameters(node).tier()<=5?Math.round(3*Math.max(.5,setting(node))*100)/100.0:3+parameterExtraCost(node);}
    @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.format("srps.amber.shape_quantity",parameters(node).shape().label(),parameters(node).tier()*10);}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameterText(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(Arrays.stream(PathShapeParameter.Form.values()).map(shape ->
            new Option(shape.getSerializedName(),shape.label(),n -> parameters(n).shape()==shape,n -> withShape(n,shape))).toList()),new NumberControl("amber-tier",1,10,1,n -> parameters(n).tier(),(n,value) -> withActionTier(n,Math.round(value)),
            new float[]{1,2,3,4,5,6,7,8,9,10},new String[]{"1","2","3","4","5","6","7","8","9","10"}));
    }
    public PathAbilityDesign.Node withShape(PathAbilityDesign.Node node,boolean shell) {return withShape(node,shell?PathShapeParameter.Form.SHELL:PathShapeParameter.Form.WALL);}
    public PathAbilityDesign.Node withShape(PathAbilityDesign.Node node,PathShapeParameter.Form shape) {return configure(node,new Settings(parameters(node).tier(),shape));}
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {return IntStream.rangeClosed(1,10).mapToObj(node::withActionTier).toList();}
    @Override public ResourceLocation icon() {return ResourceLocation.parse("srps:textures/ui/ability_nodes/transfigure.png");}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.node.amber_create.usage","srps.node.amber_create.example");}
}
