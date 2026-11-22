package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.*;
import java.util.*;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public final class DirectionNode extends PathGraphNode<Integer> {
    private static final List<String> MODES=List.of("srps.srps_triggers.text_9","srps.direction_node.text_13","srps.direction_node.text_12","srps.direction_node.text_11","srps.direction_node.text_10","srps.direction_node.text_9","srps.direction_node.text_8");
    private static final MapCodec<Integer> FIELDS=Codec.intRange(0,6).fieldOf("preset");
    public DirectionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:direction"),PathNodeType.Role.MODIFIER,FIELDS.codec(),0,
            List.of(new PathNodeType.Port("in",PathNodeType.ValueType.FLOW,false)),
            List.of(new PathNodeType.Port("next",PathNodeType.ValueType.FLOW,false))),FIELDS,
            "srps.parameter.direction","srps.direction_node.text_7",Category.OPERATOR);
    }
    private boolean transforms(PathAbilityDesign.Node node) {return node.preset()==2 || stacks(node,"srps.parameter.direction");}
    private boolean transforms(PathAbilityDesign.Node node,PathNodeFlow flow) {return transforms(node,flow.direction,flow.positionalDirection);}
    private boolean transforms(PathAbilityDesign.Node node,boolean direction,boolean positional) {
        return stacks(node,"srps.parameter.direction") && direction || node.preset()==2 && positional;
    }
    private boolean needsMovement(PathAbilityDesign.Node node,PathNodeFlow flow) {
        return node.preset()==0 || transforms(node) && !transforms(node,flow);
    }
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(node.preset()==6 && !flow.position && !trigger.hasPosition())throw Texts.error("srps.direction_node.text_6");
        if(needsMovement(node,flow) && trigger!=SrpsTriggers.MOVE)throw Texts.error("srps.builtin_graph_node.text_62");
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        flow.positionalDirection=node.preset()==6 || flow.positionalDirection && transforms(node,flow);flow.direction=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if (node.preset() == 6) {
            var position = input.position();
            if (position == null || position.dimension().isPresent() && !position.isIn(context.player().level())) return null;
            return input.withMotionDirection(PathDirectionParameter.toward(position.pos()));
        }
        if(transforms(node,input.hasDirection(),input.motionDirection().positional()))return input.withMotionDirection(node.preset()==2
            ?input.motionDirection().horizontally():input.motionDirection().reverse());
        if(node.preset()==1) {
            var target=context.targetOrSelf(input);
            return target==null || !target.isAlive() || target.level()!=context.player().level()?null:input.withDirection(target.getLookAngle());
        }
        return input.withDirection(switch(node.preset()) {
            case 0 -> context.movement().movement().normalize();
            case 2 -> context.movement().movement().multiply(1,0,1).normalize();
            case 3 -> new Vec3(0,1,0);case 4 -> new Vec3(0,-1,0);
            default -> context.movement().movement().normalize().scale(-1);
        });
    }
    @Override public Iterable<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(node.preset()!=1 || input.targets().size()<=1)return super.executeFrames(context,node,input);
        return () -> input.targets().stream().map(target -> execute(context,node,input.withTargets(List.of(target)))).filter(Objects::nonNull).iterator();
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        if(node.preset()==1)return List.of(new Requirement("srps.parameter.flow",connected,false),flow.optionalInput(trigger,connected,PathNodeType.ValueType.ENTITY));
        if(node.preset()==6)return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.position",connected && (flow.position || trigger.hasPosition()),false));
        if(transforms(node,flow))return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.direction",flow.direction,false));
        boolean movement=needsMovement(node,flow);
        return List.of(new Requirement(movement?"srps.srps_triggers.text_9":"srps.parameter.flow",connected && (!movement || trigger==SrpsTriggers.MOVE),false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.direction");}
    @Override public boolean stacks(PathAbilityDesign.Node node,String parameter) {return node.preset()==5 && parameter.equals("srps.parameter.direction");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.position") && node.preset()==6 || parameter.equals("srps.parameter.entities") && node.preset()==1;}
    @Override public boolean consumes(PathAbilityDesign.Node node,PathNodeFlow flow,String parameter) {return super.consumes(node,flow,parameter) || parameter.equals("srps.parameter.direction") && transforms(node,flow);}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.direction") && !stacks(node,parameter);}
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return parameter.id().equals("position") && node.preset()==6 && !flow.position
            || parameter.id().equals("motion_direction") && needsMovement(node,flow);
    }
    @Override public String summary(PathAbilityDesign.Node node) {return switch(node.preset()) {
        case 6 -> "srps.direction_node.text_5";
        case 2 -> "srps.direction_node.text_4";
        case 5 -> "srps.direction_node.text_3";
        default -> description();
    };}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.node.direction.usage","srps.node.direction.example");
    }
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of(SrpsPaths.TRAILBLAZE);}
    @Override public boolean discrete() {return true;}
    @Override public List<String> presets() {return MODES;}
    @Override public int preset(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public double setting(PathAbilityDesign.Node node) {return node.preset()+1;}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return MODES.get(node.preset());}
    @Override public String label(PathAbilityDesign.Node node) {return Texts.format("srps.direction_node.format_1", label(), presetLabel(node));}
    @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.format("srps.direction_node.text_1", presetLabel(node));}
    @Override public PathNodeType.Instance<Integer> numericConfiguration(int preset,PathAbilityDesign.RangeSettings range) {return type().instantiate(preset);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(IntStream.range(0,MODES.size()).mapToObj(mode -> new Option("graph-choice-"+node.id()+"-"+mode,MODES.get(mode),
            n -> n.preset()==mode,n -> n.withPreset(mode))).toList()));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {return IntStream.range(0,MODES.size()).mapToObj(node::withPreset).toList();}
}
