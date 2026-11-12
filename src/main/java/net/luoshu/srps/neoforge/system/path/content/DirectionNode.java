package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

// 保留方向预设，并支持逐目标朝向位置及水平、反向变换。
public final class DirectionNode extends PathGraphNode<Integer> {
    private static final List<String> MODES=List.of("运动方向","视线方向","水平运动","向上","向下","反向","目标位置");
    private static final MapCodec<Integer> FIELDS=Codec.intRange(0,6).fieldOf("preset");
    public DirectionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:direction"),PathNodeType.Role.MODIFIER,FIELDS.codec(),0,
            List.of(new PathNodeType.Port("in",PathNodeType.ValueType.FLOW,false)),
            List.of(new PathNodeType.Port("next",PathNodeType.ValueType.FLOW,false))),FIELDS,
            "方向","提供运动、视线或目标位置方向",Category.OPERATOR);
    }
    private boolean transforms(PathAbilityDesign.Node node) {return node.preset()==2 || stacks(node,"方向");}
    private boolean transforms(PathAbilityDesign.Node node,PathNodeFlow flow) {return transforms(node,flow.direction,flow.positionalDirection);}
    private boolean transforms(PathAbilityDesign.Node node,boolean direction,boolean positional) {
        return stacks(node,"方向") && direction || node.preset()==2 && positional;
    }
    private boolean needsMovement(PathAbilityDesign.Node node,PathNodeFlow flow) {
        return node.preset()==0 || transforms(node) && !transforms(node,flow);
    }
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(node.preset()==6 && !flow.position && !trigger.hasPosition())throw new IllegalArgumentException("目标位置需要位置参数");
        if(needsMovement(node,flow) && trigger!=SrpsTriggers.MOVE)throw new IllegalArgumentException("此参数需要移动触发");
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        flow.positionalDirection=node.preset()==6 || flow.positionalDirection && transforms(node,flow);flow.direction=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(node.preset()==6)return input.position()==null?null:input.withMotionDirection(PathDirectionParameter.toward(input.position().pos()));
        if(transforms(node,input.hasDirection(),input.motionDirection().positional()))return input.withMotionDirection(node.preset()==2
            ?input.motionDirection().horizontally():input.motionDirection().reverse());
        return input.withDirection(switch(node.preset()) {
            case 0 -> context.movement().movement().normalize();case 1 -> context.player().getLookAngle();
            case 2 -> context.movement().movement().multiply(1,0,1).normalize();
            case 3 -> new Vec3(0,1,0);case 4 -> new Vec3(0,-1,0);
            default -> context.movement().movement().normalize().scale(-1);
        });
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        if(node.preset()==6)return List.of(new Requirement("触发",connected,false),new Requirement("位置",connected && (flow.position || trigger.hasPosition()),false));
        if(transforms(node,flow))return List.of(new Requirement("触发",connected,false),new Requirement("方向",flow.direction,false));
        boolean movement=needsMovement(node,flow);
        return List.of(new Requirement(movement?"运动方向":"触发",connected && (!movement || trigger==SrpsTriggers.MOVE),false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("方向");}
    @Override public boolean stacks(PathAbilityDesign.Node node,String parameter) {return node.preset()==5 && parameter.equals("方向");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("位置") && node.preset()==6;}
    @Override public boolean consumes(PathAbilityDesign.Node node,PathNodeFlow flow,String parameter) {return super.consumes(node,flow,parameter) || parameter.equals("方向") && transforms(node,flow);}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("方向") && !stacks(node,parameter);}
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return parameter.id().equals("position") && node.preset()==6 && !flow.position
            || parameter.id().equals("motion_direction") && needsMovement(node,flow);
    }
    @Override public String summary(PathAbilityDesign.Node node) {return switch(node.preset()) {
        case 6 -> "让每个目标朝给定位置运动";
        case 2 -> "取目标位置方向的水平分量，缺省取水平运动";
        case 5 -> "反转上游方向，缺省反转自身运动";
        default -> description();
    };}
    @Override public List<String> details(PathAbilityDesign.Node node) {return node.preset()==6?List.of("后接反向可向外排斥，后接水平运动可去掉竖直分量"):List.of();}
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of(SrpsPaths.TRAILBLAZE);}
    @Override public boolean discrete() {return true;}
    @Override public List<String> presets() {return MODES;}
    @Override public int preset(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public double setting(PathAbilityDesign.Node node) {return node.preset()+1;}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return MODES.get(node.preset());}
    @Override public String label(PathAbilityDesign.Node node) {return label()+"·"+presetLabel(node);}
    @Override public String parameterText(PathAbilityDesign.Node node) {return "参数 "+presetLabel(node);}
    @Override public PathNodeType.Instance<Integer> numericConfiguration(int preset,PathAbilityDesign.RangeSettings range) {return type().instantiate(preset);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(IntStream.range(0,MODES.size()).mapToObj(mode -> new Option("graph-choice-"+node.id()+"-"+mode,MODES.get(mode),
            n -> n.preset()==mode,n -> n.withPreset(mode))).toList()));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {return IntStream.range(0,MODES.size()).mapToObj(node::withPreset).toList();}
}
