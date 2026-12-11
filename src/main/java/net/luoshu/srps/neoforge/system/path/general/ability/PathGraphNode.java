package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.*;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.destruction.Ravage;
import java.util.function.*;
import net.luoshu.srps.neoforge.system.path.general.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;

public abstract class PathGraphNode<P> {
    public enum Category { NUMBER,TARGET,JUDGMENT,ACTION,OPERATOR }
    public record Requirement(String label,boolean available,boolean optional,PathNodeType.ValueType triggerInput) {
        public Requirement(String label,boolean available,boolean optional) {this(label,available,optional,null);}
    }
    public record Tier(int current,int minimum,int baseline) {
        public Tier {if(minimum<1 || baseline<minimum || current<minimum)throw Texts.error("srps.path_graph_node.text_8");}
    }
    public sealed interface Control permits Choice,NumberControl,KeyBinding,ResourceChoice,Adjustment {}
    public record KeyBinding(ToIntFunction<PathAbilityDesign.Node> value,
        BiFunction<PathAbilityDesign.Node,Integer,PathAbilityDesign.Node> update) implements Control {}
    public enum ResourceKind { SOUND, PARTICLE }
    public record ResourceValue(ResourceLocation id, String options) {}
    public record ResourceChoice(ResourceKind kind, Function<PathAbilityDesign.Node,ResourceValue> value,
        BiFunction<PathAbilityDesign.Node,ResourceValue,PathAbilityDesign.Node> update) implements Control {}
    public record Adjustment(String label, int min, int max, ToIntFunction<PathAbilityDesign.Node> value,
        BiFunction<PathAbilityDesign.Node,Integer,PathAbilityDesign.Node> update) implements Control {}
    public sealed interface ChoiceEntry permits Option,ItemBinding {
        String id();
        Component label();
        Predicate<PathAbilityDesign.Node> selected();
    }
    public record ItemBinding(String id,Component label,Function<PathAbilityDesign.Node,Optional<UUID>> current,
        BiFunction<PathAbilityDesign.Node,UUID,PathAbilityDesign.Node> update) implements ChoiceEntry {
        @Override public Predicate<PathAbilityDesign.Node> selected() { return n -> current.apply(n).isPresent(); }
    }
    public record Option(String id,Component label,Predicate<PathAbilityDesign.Node> selected,UnaryOperator<PathAbilityDesign.Node> update) implements ChoiceEntry {
        public Option(String id,String label,Predicate<PathAbilityDesign.Node> selected,UnaryOperator<PathAbilityDesign.Node> update) {this(id,Texts.component(label),selected,update);}
    }
    public record Choice(List<? extends ChoiceEntry> options) implements Control {public Choice {options=List.copyOf(options);}}
    public record NumberControl(String id,float min,float max,float step,ToDoubleFunction<PathAbilityDesign.Node> value,
        BiFunction<PathAbilityDesign.Node,Float,PathAbilityDesign.Node> update,float[] marks,String[] labels) implements Control {
        public NumberControl {
            Objects.requireNonNull(id);Objects.requireNonNull(value);Objects.requireNonNull(update);
            marks=marks.clone();labels=labels.clone();
            if(!Float.isFinite(min) || !Float.isFinite(max) || !Float.isFinite(step) || min>=max || step<=0 || marks.length!=labels.length)
                throw Texts.error("srps.path_graph_node.text_7");
            for(float mark:marks)if(!Float.isFinite(mark) || mark<min || mark>max)throw Texts.error("srps.path_graph_node.text_6");
        }
        @Override public float[] marks() {return marks.clone();}
        @Override public String[] labels() {return labels.clone();}
    }
    private final PathNodeType<P> type;
    private final MapCodec<P> fields;
    private final String label,description;
    private final Category category;
    private final List<Component> details;

    protected PathGraphNode(PathNodeType<P> type,MapCodec<P> fields,String label,String description,Category category) {
        this(type, fields, label, description, category, List.of());
    }

    protected PathGraphNode(PathNodeType<P> type, MapCodec<P> fields, String label, String description,
                            Category category, List<Component> details) {
        this.details = List.copyOf(details);
        this.type=Objects.requireNonNull(type);this.fields=Objects.requireNonNull(fields);this.label=Objects.requireNonNull(label);
        this.description=Objects.requireNonNull(description);this.category=Objects.requireNonNull(category);
    }
    public PathNodeType<P> type() {return type;}
    public MapCodec<PathNodeType.Instance<P>> parametersCodec() {
        return fields.flatXmap(parameters -> type.parametersCodec().encodeStart(JsonOps.INSTANCE,parameters).map(encoded -> type.instantiate(parameters)),
            instance -> type.parametersCodec().encodeStart(JsonOps.INSTANCE,instance.parameters()).map(encoded -> instance.parameters()));
    }
    public PathNodeType.Instance<P> defaults() {return type.instantiate();}
    @SuppressWarnings("unchecked")
    public P parameters(PathAbilityDesign.Node node) {
        if(node.configuration().type()!=type)throw Texts.error("srps.path_graph_node.text_5");
        return (P)node.configuration().parameters();
    }
    public PathAbilityDesign.Node configure(PathAbilityDesign.Node node,P parameters) {return new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y(),type.instantiate(parameters));}
    public String label() {return label;}
    public String label(PathAbilityDesign.Node node) {return label;}
    public String description() {return description;}
    public String summary(PathAbilityDesign.Node node) {return description;}
    public List<Component> details(PathAbilityDesign.Node node) {return details;}
    public ResourceLocation icon() {return type.id().withPath("textures/ui/ability_nodes/"+type.id().getPath()+".png");}
    public Category category() {return category;}
    public boolean terminal() {return type.role()==PathNodeType.Role.RESULT;}
    public boolean usesResultCooldown(PathAbilityRule.Trigger<?> trigger) {return true;}
    public boolean judgment() {return false;}
    public boolean matches(Player player,PathAbilityDesign.Node node) {throw Texts.error("srps.builtin_graph_node.text_66");}
    public boolean matches(Player player,PathAbilityDesign.Node node,List<PathDefinition.Parameter> parameters) {return matches(player,node);}
    public boolean configurable() {return true;}
    public PathNodeType.Instance<P> numericConfiguration(int preset,PathAbilityDesign.RangeSettings range) {throw Texts.error("srps.path_graph_node.text_4");}
    public PathAbilityDesign.Node withPreset(PathAbilityDesign.Node node,int preset) {return new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y(),numericConfiguration(preset,null));}
    public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {throw Texts.error("srps.path_graph_node.text_3");}
    public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {return List.of(node);}
    public List<List<PathAbilityDesign.Kind>> completionPrefixes() {return List.of(List.of());}
    public int preset(PathAbilityDesign.Node node) {return 0;}
    public PathAbilityDesign.RangeSettings range(PathAbilityDesign.Node node) {return new PathAbilityDesign.RangeSettings(3,false,true);}
    public int actionTier(PathAbilityDesign.Node node) {return 0;}
    public Tier tier(PathAbilityDesign.Node node) {return null;}
    public boolean discrete() {return false;}
    public int maximumPreset() {return 0;}
    public List<String> presets() {return List.of();}
    public List<Control> controls(PathAbilityDesign.Node node) {return List.of();}
    public List<Control> controls(PathAbilityDesign.Node node,Player player) {return controls(node);}
    public PathAbilityDesign.Node randomizeNumbers(PathAbilityDesign.Node node,RandomSource random) {
        return selectNumbers(node,random::nextIntBetweenInclusive);
    }
    PathAbilityDesign.Node fixedNumbers(PathAbilityDesign.Node node,int divisor) {
        return selectNumbers(node,(min,max) -> min+(int)(((long)max-min)/divisor));
    }
    private PathAbilityDesign.Node selectNumbers(PathAbilityDesign.Node node,IntBinaryOperator select) {
        for(var control:controls(node)) {
            if(control instanceof NumberControl number) {
                int steps=Math.round((number.max()-number.min())/number.step());
                int index=select.applyAsInt(0,steps);
                float value=index==steps?number.max():number.min()+index*number.step();
                node=number.update().apply(node,value);
            } else if(control instanceof Adjustment adjustment) {
                node=adjustment.update().apply(node,select.applyAsInt(adjustment.min(),adjustment.max()));
            }
        }
        return node;
    }
    public String presetLabel(PathAbilityDesign.Node node) {return "";}
    public boolean presetShowsTier() {return false;}
    public double setting(PathAbilityDesign.Node node) {return 1;}
    public double parameterExtraCost(PathAbilityDesign.Node node) {return 0;}
    public int defaultCost() {return 1;}
    public double cost(PathAbilityDesign.Node node) {return defaultCost();}
    public double graphExtraCost(PathAbilityDesign.Graph graph,PathAbilityDesign.Node node,long level) {return 0;}
    public double graphExtraCost(PathAbilityDesign.Graph graph,PathAbilityDesign.Node node,long level,PathType path) {
        return graphExtraCost(graph,node,level);
    }
    public double graphExtraCost(PathAbilityDesign.Graph graph,PathAbilityDesign.Node node,PathNodePricing pricing) {
        return graphExtraCost(graph,node,pricing.level(),pricing.path());
    }
    public double initialValue() {return 1;}
    public PathAbilityDesign.Kind initialTarget() {return null;}
    public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of();}
    public String parameterText(PathAbilityDesign.Node node) {return presetLabel(node);}
    public PathAbilityDesign.Node reset(PathAbilityDesign.Node node) {return new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y());}
    public PathType exclusivePath(PathAbilityDesign.Node node) {return node.configuration().exclusivePath();}
    public List<PathDefinition.Parameter> requiredPathParameters(PathAbilityDesign.Node node) {
        return List.of();
    }
    public boolean showsAmbientPathParameters() {return true;}
    public List<PathDefinition.Parameter> providedPathParameters(PathAbilityDesign.Node node) {return List.of();}
    public final void validateParameters(PathAbilityDesign.Node node,List<PathDefinition.Parameter> parameters) {
        for(var required:requiredPathParameters(node))if(parameters.stream().noneMatch(parameter -> parameter.id().equals(required.id())))
            throw Texts.error("srps.path_graph_node.text_1", node.label(), required.label());
    }
    public boolean imaginaryEnergyExclusive() {return type.inputs().contains(PathNodeType.Port.IMAGINARY_ENERGY);}
    public final void validateOrigin(PathAbilityRule.Trigger<?> trigger) {
        if(imaginaryEnergyExclusive() && !trigger.imaginaryEnergy())throw Texts.error("srps.node.imaginary_energy.requires_source");
    }
    public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {}
    public abstract void advance(PathAbilityDesign.Node node,PathNodeFlow flow);
    public abstract PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input);
    public Iterable<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var frame=terminal() && input.hasPathParameter(SrpsPaths.RAVAGE.id())
            ?Ravage.recordHits(context.player(),() -> execute(context,node,input))
            :execute(context,node,input);
        return frame==null?List.of():List.of(frame);
    }
    public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        if(imaginaryEnergyExclusive())return List.of(new Requirement(PathAbilityRule.Trigger.Parameter.IMAGINARY_ENERGY.label(),connected && trigger.imaginaryEnergy(),false));
        return List.of(new Requirement("srps.parameter.flow",connected,false));
    }
    public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.flow");}
    public boolean consumes(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.flow");}
    public boolean stacks(PathAbilityDesign.Node node,String parameter) {return false;}
    public boolean consumes(PathAbilityDesign.Node node,PathNodeFlow flow,String parameter) {return stacks(node,parameter) || consumes(node,parameter);}
    public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return false;}
    public final boolean usesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,PathAbilityRule.Trigger.Parameter parameter) {
        return consumesTriggerParameter(node,flow,parameter) || requirements(node,flow,trigger,true,true).stream()
            .anyMatch(input -> input.triggerInput()==parameter.type());
    }
    public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return imaginaryEnergyExclusive() && parameter.equals(PathAbilityRule.Trigger.Parameter.IMAGINARY_ENERGY);
    }
}
