package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberStates;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

public final class AmberStateNode extends PathGraphNode<AmberStateNode.Mode> {
    public enum Mode implements StringRepresentable {
        PERSIST("persist","srps.amber.state.persist"),DISSOLVE("dissolve","srps.amber.state.dissolve");
        private final String id,label;
        Mode(String id,String label) {this.id=id;this.label=label;}
        @Override public String getSerializedName() {return id;}
    }
    private static final MapCodec<Mode> FIELDS=StringRepresentable.fromEnum(Mode::values).optionalFieldOf("mode",Mode.PERSIST);
    public AmberStateNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:amber_state"),PathNodeType.Role.RESULT,FIELDS.codec(),Mode.PERSIST,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true),new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,true),new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,true)),
            List.of(),SrpsPaths.PRESERVATION),FIELDS,"srps.node.amber_state.name","srps.node.amber_state.summary",Category.ACTION);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        return AmberStates.apply(context.player(),input,parameters(node)==Mode.DISSOLVE)?input:null;
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),
            new Requirement("srps.parameter.entities",flow.target!=null,true),
            new Requirement("srps.parameter.block",flow.block || trigger.outputs().stream().anyMatch(port -> port.type()==PathNodeType.ValueType.BLOCK),true),
            new Requirement("srps.parameter.position",flow.position || trigger.outputs().stream().anyMatch(port -> port.type()==PathNodeType.ValueType.POSITION),true));
    }
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities") || parameter.equals("srps.parameter.block") || parameter.equals("srps.parameter.position");
    }
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return flow.target==null && parameter.type()==PathNodeType.ValueType.ENTITIES || !flow.block && parameter.type()==PathNodeType.ValueType.BLOCK || !flow.position && parameter.type()==PathNodeType.ValueType.POSITION;
    }
    @Override public double graphExtraCost(PathAbilityDesign.Graph graph,PathAbilityDesign.Node node,long level) {
        var visited=new HashSet<String>();String current=node.id();
        while(visited.add(current)) {
            String id=current;
            var parentId=graph.edges().stream().filter(edge -> edge.to().equals(id)).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
            if(parentId==null)return 0;
            var parent=graph.nodes().stream().filter(candidate -> candidate.id().equals(parentId)).findFirst().orElse(null);
            if(parent==null)return 0;
            if(parent.kind().definition() instanceof AmberCrystalNode crystal) {
                double divisor=1200-Math.round((Math.clamp(level,20,80)-20)*1180.0/60);
                return 48*(Math.pow(2,120/divisor)-Math.pow(2,.1))/(64-Math.pow(2,.1))*crystal.parameters(parent).tier()/10.0;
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
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.node.amber_state.usage","srps.node.amber_state.example");}
}
