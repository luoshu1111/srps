package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.List;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystalGrowth.Mode;
import net.minecraft.resources.ResourceLocation;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;

public final class AmberGrowthNode extends PathGraphNode<AmberGrowthNode.Settings> {
    public record Settings(int waves, Mode mode) {}

    private static final Codec<Integer> WAVES = Codec.withAlternative(Codec.intRange(1,5),Codec.intRange(6,10).xmap(value -> 5,value -> value));
    private static final MapCodec<Settings> FIELDS = RecordCodecBuilder.mapCodec(instance -> instance.group(
        WAVES.optionalFieldOf("tier", 3).forGetter(Settings::waves),
        Mode.CODEC.optionalFieldOf("growth_mode", Mode.ALGORITHM).forGetter(Settings::mode)
    ).apply(instance, Settings::new));
    public AmberGrowthNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:amber_growth"),PathNodeType.Role.RESULT,FIELDS.codec(),new Settings(3, Mode.ALGORITHM),
            List.of(new PathNodeType.Port("crystals",PathNodeType.ValueType.CRYSTALS,false)),
            List.of(new PathNodeType.Port("blocks",PathNodeType.ValueType.BLOCK,false),
                new PathNodeType.Port("crystals",PathNodeType.ValueType.CRYSTALS,false)),SrpsPaths.PRESERVATION),FIELDS,
            "srps.node.amber_growth.name","srps.node.amber_growth.summary",Category.ACTION);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(!flow.crystals)throw Texts.error("srps.amber.requires_crystals");flow.growth=true;flow.block=true;flow.position=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var generation=input.block()==null?null:input.block().generation();
        if(generation!=null && generation.movingGrowth)return input.withGrowth(input.crystals());
        if(generation!=null)generation.confirm();
        var settings = parameters(node);
        var growing=AmberCrystals.startGrowth(context.player(),input.crystals(),settings.waves(),settings.mode());
        if(growing.isEmpty())return null;
        if(generation!=null)generation.growthStarted=true;
        var output=input.withGrowth(growing).withDeadline(AmberCrystals.growthDeadline(context.player(),growing));
        AmberCrystals.followGrowth(context.player(),growing,output,() -> context.continueAfter(node));
        return output;
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.crystals",flow.crystals,false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.block","srps.parameter.position","srps.parameter.crystals");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return provided(node).contains(parameter);}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("srps.parameter.crystals");
    }
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node).waves(),1,3);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,new Settings(tier, parameters(node).mode()));}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node).waves()/5.0;}
    @Override public int defaultCost() {return 3;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return parameters(node).waves()<=5?0:Math.round(PathAbilityConfig.skillTierExtraCost()*(Math.pow(1.6,parameters(node).waves()-5)-1)/.6*100)/100.0;}
    @Override public double cost(PathAbilityDesign.Node node) {return parameters(node).waves()<=5?Math.round(3*Math.max(.5,setting(node))*100)/100.0:3+parameterExtraCost(node);}
    @Override public String parameterText(PathAbilityDesign.Node node) {
        var settings = parameters(node);
        return Texts.format("srps.amber.growth_settings", Texts.resolve(settings.mode().label()), settings.waves());
    }
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameterText(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(Arrays.stream(Mode.values()).map(mode -> new Option(
                mode.getSerializedName(), mode.label(), n -> parameters(n).mode() == mode,
                n -> configure(n, new Settings(parameters(n).waves(), mode)))).toList()),
            new NumberControl("amber-growth-tier",1,5,1,n -> parameters(n).waves(),(n,value) -> withActionTier(n, Math.round(value)),
            new float[]{1,2,3,4,5},new String[]{"1","2","3","4","5"}));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {return IntStream.rangeClosed(1,5).mapToObj(node::withActionTier).toList();}
    @Override public ResourceLocation icon() {return ResourceLocation.parse("srps:textures/ui/ability_nodes/amber_growth.png");}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.node.amber_growth.usage","srps.node.amber_growth.example");}
}
