package net.luoshu.srps.neoforge.system.path.general.ability;

import com.mojang.serialization.MapCodec;
import java.util.*;
import java.util.function.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

// 节点注册契约贯通类型参数、图编辑、连线校验与真实执行。
public abstract class PathGraphNode<P> {
    public enum Category { NUMBER,TARGET,JUDGMENT,ACTION,OPERATOR }
    public record Requirement(String label,boolean available,boolean optional) {}
    public record Tier(int current,int minimum,int baseline) {
        public Tier {if(minimum<1 || baseline<minimum || current<minimum)throw new IllegalArgumentException("节点档位无效");}
    }
    public sealed interface Control permits Choice,NumberControl {}
    public record Option(String id,String label,Predicate<PathAbilityDesign.Node> selected,UnaryOperator<PathAbilityDesign.Node> update) {}
    public record Choice(List<Option> options) implements Control {public Choice {options=List.copyOf(options);}}
    public record NumberControl(String id,float min,float max,float step,ToDoubleFunction<PathAbilityDesign.Node> value,
        BiFunction<PathAbilityDesign.Node,Float,PathAbilityDesign.Node> update,float[] marks,String[] labels) implements Control {
        public NumberControl {
            Objects.requireNonNull(id);Objects.requireNonNull(value);Objects.requireNonNull(update);
            marks=marks.clone();labels=labels.clone();
            if(!Float.isFinite(min) || !Float.isFinite(max) || !Float.isFinite(step) || min>=max || step<=0 || marks.length!=labels.length)
                throw new IllegalArgumentException("数值控件范围或刻度无效");
            for(float mark:marks)if(!Float.isFinite(mark) || mark<min || mark>max)throw new IllegalArgumentException("数值控件刻度越界");
        }
        @Override public float[] marks() {return marks.clone();}
        @Override public String[] labels() {return labels.clone();}
    }
    private final PathNodeType<P> type;
    private final MapCodec<P> fields;
    private final String label,description;
    private final Category category;
    protected PathGraphNode(PathNodeType<P> type,MapCodec<P> fields,String label,String description,Category category) {
        this.type=Objects.requireNonNull(type);this.fields=Objects.requireNonNull(fields);this.label=Objects.requireNonNull(label);
        this.description=Objects.requireNonNull(description);this.category=Objects.requireNonNull(category);
    }
    public PathNodeType<P> type() {return type;}
    public MapCodec<PathNodeType.Instance<P>> parametersCodec() {
        return fields.flatXmap(parameters -> type.parametersCodec().encodeStart(com.mojang.serialization.JsonOps.INSTANCE,parameters).map(encoded -> type.instantiate(parameters)),
            instance -> type.parametersCodec().encodeStart(com.mojang.serialization.JsonOps.INSTANCE,instance.parameters()).map(encoded -> instance.parameters()));
    }
    public PathNodeType.Instance<P> defaults() {return type.instantiate();}
    @SuppressWarnings("unchecked")
    public P parameters(PathAbilityDesign.Node node) {
        if(node.configuration().type()!=type)throw new IllegalArgumentException("节点参数类型不匹配");
        return (P)node.configuration().parameters();
    }
    public PathAbilityDesign.Node configure(PathAbilityDesign.Node node,P parameters) {return new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y(),type.instantiate(parameters));}
    public String label() {return label;}
    public String label(PathAbilityDesign.Node node) {return label;}
    public String description() {return description;}
    public String summary(PathAbilityDesign.Node node) {return description;}
    public List<String> details(PathAbilityDesign.Node node) {return List.of();}
    public ResourceLocation icon() {return type.id().withPath("textures/ui/ability_nodes/"+type.id().getPath()+".png");}
    public Category category() {return category;}
    public boolean terminal() {return type.role()==PathNodeType.Role.RESULT;}
    public boolean judgment() {return false;}
    public boolean matches(Player player,PathAbilityDesign.Node node) {throw new IllegalArgumentException("不是判定节点");}
    public boolean matches(Player player,PathAbilityDesign.Node node,List<PathDefinition.Parameter> parameters) {return matches(player,node);}
    public boolean configurable() {return true;}
    public PathNodeType.Instance<P> numericConfiguration(int preset,PathAbilityDesign.RangeSettings range) {throw new IllegalArgumentException("此节点不使用数字预设");}
    public PathAbilityDesign.Node withPreset(PathAbilityDesign.Node node,int preset) {return new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y(),numericConfiguration(preset,null));}
    public int motionMode(PathAbilityDesign.Node node) {return 0;}
    public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {throw new IllegalArgumentException("此节点不使用动作档位");}
    public PathAbilityDesign.Node withMotion(PathAbilityDesign.Node node,int mode,int tier) {throw new IllegalArgumentException("此节点不使用运动参数");}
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
    public String presetLabel(PathAbilityDesign.Node node) {return "";}
    public double setting(PathAbilityDesign.Node node) {return 1;}
    public double parameterExtraCost(PathAbilityDesign.Node node) {return 0;}
    public int defaultCost() {return 1;}
    public double cost(PathAbilityDesign.Node node) {return defaultCost();}
    public double initialValue() {return 1;}
    public PathAbilityDesign.Kind initialTarget() {return null;}
    public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of();}
    public String parameterText(PathAbilityDesign.Node node) {return presetLabel(node);}
    public PathAbilityDesign.Node reset(PathAbilityDesign.Node node) {return new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y());}
    public PathType exclusivePath(PathAbilityDesign.Node node) {return node.configuration().exclusivePath();}
    public List<PathDefinition.Parameter> requiredPathParameters(PathAbilityDesign.Node node) {
        var owner=exclusivePath(node);return owner==null?List.of():owner.definition().parameters();
    }
    public List<PathDefinition.Parameter> providedPathParameters(PathAbilityDesign.Node node) {return List.of();}
    public final void validateParameters(PathAbilityDesign.Node node,List<PathDefinition.Parameter> parameters) {
        for(var required:requiredPathParameters(node))if(parameters.stream().noneMatch(parameter -> parameter.id().equals(required.id())))
            throw new IllegalArgumentException(node.label()+"需要"+required.label());
    }
    public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {}
    public abstract void advance(PathAbilityDesign.Node node,PathNodeFlow flow);
    public abstract PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input);
    public Iterable<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var frame=execute(context,node,input);return frame==null?List.of():List.of(frame);
    }
    public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("触发",connected,false));
    }
    public List<String> provided(PathAbilityDesign.Node node) {return List.of("触发");}
    public boolean consumes(PathAbilityDesign.Node node,String parameter) {return parameter.equals("触发");}
    public boolean stacks(PathAbilityDesign.Node node,String parameter) {return false;}
    public boolean consumes(PathAbilityDesign.Node node,PathNodeFlow flow,String parameter) {return stacks(node,parameter) || consumes(node,parameter);}
    public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return false;}
    public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {return false;}
}
