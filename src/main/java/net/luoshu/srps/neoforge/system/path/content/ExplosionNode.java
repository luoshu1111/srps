package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;

public final class ExplosionNode extends PathGraphNode<ExplosionNode.Settings> {
    public enum Mode implements StringRepresentable {
        TNT("tnt","srps.node.explosion.mode.tnt",Level.ExplosionInteraction.TNT),
        UNTYPED("untyped","srps.node.explosion.mode.untyped",Level.ExplosionInteraction.BLOCK),
        DAMAGE_ONLY("damage_only","srps.node.explosion.mode.damage_only",Level.ExplosionInteraction.NONE);
        private final String id;
        private final String label;
        private final Level.ExplosionInteraction interaction;
        Mode(String id,String label,Level.ExplosionInteraction interaction) {this.id=id;this.label=label;this.interaction=interaction;}
        @Override public String getSerializedName() {return id;}
        public String label() {return label;}
        public Level.ExplosionInteraction interaction() {return interaction;}
    }
    public record Settings(Mode mode,int tier) {
        public Settings {if(tier==6)tier=5;}
        public int strength() {return tier==1?1:1<<tier;}
    }
    private static final MapCodec<Settings> FIELDS=RecordCodecBuilder.mapCodec(i -> i.group(
        StringRepresentable.fromEnum(Mode::values).optionalFieldOf("mode",Mode.TNT).forGetter(Settings::mode),
        Codec.intRange(1,6).optionalFieldOf("tier",1).forGetter(Settings::tier)
    ).apply(i,Settings::new));
    public ExplosionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:explosion"),PathNodeType.Role.RESULT,FIELDS.codec(),new Settings(Mode.TNT,1),
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,true),new PathNodeType.Port("direction",PathNodeType.ValueType.VECTOR,true)),
            List.of(),SrpsPaths.ELATION),FIELDS,"srps.node.explosion.name","srps.node.explosion.description",Category.ACTION);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        return NodeExplosions.apply(context.player(),parameters(node),input)?input:null;
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),
            new Requirement("srps.parameter.position",connected && (flow.position || trigger.hasPosition()),true),
            new Requirement("srps.parameter.direction",connected && (flow.direction || trigger.outputs().stream().anyMatch(p -> p.type()==PathNodeType.ValueType.VECTOR)),true));
    }
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("srps.parameter.position") || parameter.equals("srps.parameter.direction");
    }
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return !flow.position && parameter.type()==PathNodeType.ValueType.POSITION || !flow.direction && parameter.type()==PathNodeType.ValueType.VECTOR;
    }
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of(SrpsPaths.ELATION);}
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node).tier(),1,1);}
    @Override public int actionTier(PathAbilityDesign.Node node) {return parameters(node).tier();}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {return configure(node,new Settings(parameters(node).mode(),tier));}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node).strength();}
    @Override public int defaultCost() {return 5;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return 3*(parameters(node).tier()-1);}
    @Override public double cost(PathAbilityDesign.Node node) {return defaultCost()+parameterExtraCost(node);}
    @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.format("srps.node.explosion.settings",parameters(node).mode().label(),parameters(node).strength());}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameterText(node);}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.node.explosion.usage","srps.node.explosion.example");}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(Arrays.stream(Mode.values()).map(mode -> new Option("explosion-"+mode.id,mode.label(),
            n -> parameters(n).mode()==mode,n -> configure(n,new Settings(mode,parameters(n).tier())))).toList()),
            new NumberControl("explosion-tier",1,5,1,n -> parameters(n).tier(),(n,value) -> withActionTier(n,Math.round(value)),
                new float[]{1,2,3,4,5},new String[]{"1","4","8","16","32"}));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {return IntStream.rangeClosed(1,5).mapToObj(node::withActionTier).toList();}
}
