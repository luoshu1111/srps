package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import com.mojang.serialization.MapCodec;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberStates;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

public final class AmberStateNode extends PathGraphNode<AmberStateNode.Mode> {
    private static final List<Component> DETAILS = NodeExamples.details("srps.node.amber_state.usage",
        NodeExamples.chain(
            Texts.component("srps.srps_triggers.text_24"),
            NodeExamples.setting("srps.node.amber_state.name", "srps.amber.state.dissolve")));

    public enum Mode implements StringRepresentable {
        PERSIST("persist","srps.amber.state.persist"),DISSOLVE("dissolve","srps.amber.state.dissolve");
        private final String id,label;
        Mode(String id,String label) {this.id=id;this.label=label;}
        @Override public String getSerializedName() {return id;}
    }
    private static final MapCodec<Mode> FIELDS=StringRepresentable.fromEnum(Mode::values).optionalFieldOf("mode",Mode.PERSIST);
    public AmberStateNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:amber_state"),PathNodeType.Role.RESULT,FIELDS.codec(),Mode.PERSIST,
            List.of(new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,true),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,true)),
            List.of(),SrpsPaths.PRESERVATION),FIELDS,"srps.node.amber_state.name","srps.node.amber_state.summary",Category.ACTION, DETAILS);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(input.block()!=null)input.block().confirmGeneration();
        return AmberStates.apply(context.player(),input,parameters(node)==Mode.DISSOLVE)?input:null;
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),
            flow.optionalInput(trigger,connected,PathNodeType.ValueType.BLOCK),
            flow.optionalInput(trigger,connected,PathNodeType.ValueType.POSITION));
    }
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("srps.parameter.block") || parameter.equals("srps.parameter.position");
    }
    @Override public double graphExtraCost(PathAbilityDesign.Graph graph,PathAbilityDesign.Node node,long level) {
        return graphExtraCost(graph,node,level,null);
    }
    @Override public double graphExtraCost(PathAbilityDesign.Graph graph,PathAbilityDesign.Node node,long level,PathType path) {
        return graphExtraCost(graph,node,new PathNodePricing(path,level,false));
    }
    @Override public double graphExtraCost(PathAbilityDesign.Graph graph,PathAbilityDesign.Node node,PathNodePricing pricing) {
        var visited=new HashSet<String>();String current=node.id();
        while(visited.add(current)) {
            String id=current;
            var parentId=graph.edges().stream().filter(edge -> edge.to().equals(id)).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
            if(parentId==null)return 0;
            var parent=graph.nodes().stream().filter(candidate -> candidate.id().equals(parentId)).findFirst().orElse(null);
            if(parent==null)return 0;
            if(parent.kind().definition() instanceof AmberCrystalNode crystal) {
                double divisor=1200-Math.round((Math.clamp(pricing.level(),20,80)-20)*1180.0/60);
                var priced=pricing.nodeForCost(parent);
                return 48*(Math.pow(2,120/divisor)-Math.pow(2,.1))/(64-Math.pow(2,.1))*crystal.parameters(priced).tier()/10.0;
            }
            current=parentId;
        }
        return 0;
    }
    @Override public int defaultCost() {return 3;}
    @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.resolve(parameters(node).label);}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameterText(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(Arrays.stream(Mode.values()).map(mode -> new Option(mode.id,mode.label,n -> parameters(n)==mode,n -> configure(n,mode))).toList()));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {return Arrays.stream(Mode.values()).map(mode -> configure(node,mode)).toList();}
}
