package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.*;

import net.luoshu.srps.neoforge.registry.*;
import java.util.*;

import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Kind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.stream.IntStream;

public final class BuiltinGraphNode extends PathGraphNode<BuiltinNodeSettings> {
    private static final List<Component> CONTACT_DETAILS = NodeExamples.details("srps.node.filter.contact.usage",
        NodeExamples.chain(
            Texts.component("srps.srps_triggers.text_11"),
            Texts.component("srps.builtin_node.text_24"),
            NodeExamples.setting("srps.builtin_node.text_23", "srps.builtin_node.text_7"),
            Texts.component("srps.srps_triggers.text_15")));
    private final BuiltinNode builtin;
    public BuiltinGraphNode(BuiltinNode builtin,PathType owner) {
        super(type(builtin,owner),fields(builtin),builtin.label(),description(builtin),category(builtin),defaultDetails(builtin));this.builtin=builtin;
    }
    @Override public boolean usesResultCooldown(PathAbilityRule.Trigger<?> trigger) {
        return switch(builtin) {
            case HEAL,MOTION -> trigger!=SrpsTriggers.IMAGINARY_ENERGY_HIT;
            default -> true;
        };
    }
    private static MapCodec<BuiltinNodeSettings> fields(BuiltinNode kind) {
        if(kind!=BuiltinNode.CONSTANT)return BuiltinNodeSettings.FIELDS;
        return BuiltinNodeSettings.FIELDS.xmap(settings -> {
            int preset=settings.preset();
            return preset>=PathAbilityDesign.Node.MAX_CONSTANT && preset<20
                ?new BuiltinNodeSettings(PathAbilityDesign.Node.MAX_CONSTANT-1,settings.range()):settings;
        },settings -> settings);
    }
    private static PathNodeType<BuiltinNodeSettings> type(BuiltinNode kind,PathType owner) {
        var codec=fields(kind).codec().validate(settings -> {
            int preset=settings.preset();
            boolean valid=preset>=0 && preset<(kind==BuiltinNode.CONSTANT?PathAbilityDesign.Node.MAX_CONSTANT:kind.terminal()?(kind==BuiltinNode.MOTION?2:1)*10:Math.max(1,kind.presets().size()))
                || !kind.terminal() && !kind.presets().isEmpty() && !kind.discrete() && preset>=1000 && preset<=kind.maximumPreset();
            return valid?DataResult.success(settings):DataResult.error(() -> "srps.builtin_graph_node.text_67");
        });
        return new PathNodeType<>(ResourceLocation.fromNamespaceAndPath("srps",kind.getSerializedName()),role(kind),codec,BuiltinNodeSettings.DEFAULT,
            List.of(new PathNodeType.Port("in",PathNodeType.ValueType.FLOW,false)),List.of(new PathNodeType.Port("next",PathNodeType.ValueType.FLOW,false)),
            owner);
    }
    private static PathNodeType.Role role(BuiltinNode kind) {
        return switch(kind) {
            case HEAL,HARM,MOTION,SUPPORT -> PathNodeType.Role.RESULT;
            case EVENT_VALUE,SELF,OTHER,READ,CONSTANT,RANGE -> PathNodeType.Role.REGISTRAR;
            default -> PathNodeType.Role.MODIFIER;
        };
    }
    private static Category category(BuiltinNode kind) {
        return switch(kind) {
            case EVENT_VALUE,READ,CONSTANT -> Category.NUMBER;
            case SELF,OTHER,RANGE -> Category.TARGET;
            case SNEAKING,SPRINTING,JUMPING -> Category.JUDGMENT;
            case HEAL,HARM,MOTION,SUPPORT -> Category.ACTION;
            default -> Category.OPERATOR;
        };
    }
    @Override public boolean configurable() {return builtin.configurable();}
    @Override public boolean discrete() {return builtin.discrete();}
    @Override public boolean judgment() {return builtin.judgment();}
    @Override public int maximumPreset() {return builtin.maximumPreset();}
    @Override public List<String> presets() {return builtin.presets();}
    @Override public PathNodeType.Instance<BuiltinNodeSettings> numericConfiguration(int preset,PathAbilityDesign.RangeSettings range) {
        if(builtin==BuiltinNode.RANGE && range==null)range=new PathAbilityDesign.RangeSettings(preset>=1000?Math.max(.01,3*(preset-1000)/100.0):new double[]{3,1,6}[Math.clamp(preset,0,2)],false,true);
        return type().instantiate(new BuiltinNodeSettings(preset,builtin==BuiltinNode.RANGE?Optional.ofNullable(range):Optional.empty()));
    }
    @Override public PathNodeType.Instance<BuiltinNodeSettings> defaults() {return numericConfiguration(0,null);}
    @Override public int preset(PathAbilityDesign.Node node) {return parameters(node).preset();}
    @Override public PathAbilityDesign.RangeSettings range(PathAbilityDesign.Node node) {
        int preset=preset(node);
        return parameters(node).range().orElseGet(() -> new PathAbilityDesign.RangeSettings(builtin==BuiltinNode.RANGE?(preset>=1000?Math.max(.01,3*(preset-1000)/100.0):new double[]{3,1,6}[Math.clamp(preset,0,2)]):3,false,true));
    }
    private BuiltinNodeParameters view(PathAbilityDesign.Node node) {return new BuiltinNodeParameters(node,builtin);}
    @Override public String label(PathAbilityDesign.Node node) {return view(node).label();}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return view(node).presetLabel();}
    @Override public boolean presetShowsTier() {return terminal();}
    @Override public double setting(PathAbilityDesign.Node node) {return view(node).setting();}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return view(node).parameterExtraCost();}
    @Override public double cost(PathAbilityDesign.Node node) {return view(node).cost();}
    @Override public int actionTier(PathAbilityDesign.Node node) {return view(node).actionTier();}
    @Override public Tier tier(PathAbilityDesign.Node node) {return terminal()?new Tier(actionTier(node),1,5):null;}
    @Override public int defaultCost() {return switch(builtin) {
        case COUNT,SELF,OTHER,FILTER,SNEAKING,SPRINTING,JUMPING -> 1;case EVENT_VALUE,RATIO,READ,CONSTANT -> 2;
        case STORE,RANGE -> 3;case HEAL,MOTION,SUPPORT -> 4;case HARM -> 6;
    };}
    @Override public double initialValue() {return builtin==BuiltinNode.SUPPORT?2:1;}
    @Override public Kind initialTarget() {return builtin==BuiltinNode.HARM?SrpsAbilityNodes.OTHER:SrpsAbilityNodes.SELF;}
    @Override public boolean matches(Player player,PathAbilityDesign.Node node) {
        boolean active=switch(builtin) {case SNEAKING -> player.isShiftKeyDown();case SPRINTING -> player.isSprinting();case JUMPING -> PathAbilityMovement.jumping(player);default -> throw Texts.error("srps.builtin_graph_node.text_66");};
        return node.preset()==0?active:!active;
    }
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(builtin==BuiltinNode.HARM && trigger==SrpsTriggers.NONE)throw Texts.error("srps.builtin_graph_node.text_65");
        if(builtin==BuiltinNode.EVENT_VALUE && !trigger.hasEventValue())throw Texts.error("srps.builtin_graph_node.text_64");
        if((builtin==BuiltinNode.OTHER || builtin==BuiltinNode.RANGE && node.range().eventCenter() && !flow.position && !trigger.hasPosition()) && !trigger.hasEventEntity())throw Texts.error("srps.builtin_graph_node.text_63");
        if(node.preset()==0 && trigger!=SrpsTriggers.MOVE) {
            if(builtin==BuiltinNode.FILTER)throw Texts.error("srps.node.filter.contact.requires_move");
            if(builtin==BuiltinNode.READ)throw Texts.error("srps.builtin_graph_node.text_62");
        }
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        switch(builtin) {
            case EVENT_VALUE,READ,CONSTANT -> {flow.value=true;flow.stores=0;}
            case RATIO -> {if(!flow.value)throw Texts.error("srps.builtin_graph_node.text_61");}
            case STORE -> {
                if(!flow.value)throw Texts.error("srps.builtin_graph_node.text_60");
                if(++flow.stores>1)throw Texts.error("srps.builtin_graph_node.text_59");
            }
            case SELF,OTHER,RANGE -> flow.target=node.kind();
            case FILTER -> {if(flow.target==null)throw Texts.error("srps.builtin_graph_node.text_58");}
            case COUNT,SNEAKING,SPRINTING,JUMPING -> {}
            case HEAL,HARM,MOTION,SUPPORT -> {
                if(node.kind()==SrpsAbilityNodes.MOTION && !flow.direction)throw Texts.error("srps.builtin_graph_node.text_57");
                if(node.kind()==SrpsAbilityNodes.HARM && flow.target==SrpsAbilityNodes.SELF)throw Texts.error("srps.builtin_graph_node.text_56");
                flow.value=true;flow.stores=0;
            }
        }
    }
    public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        Double value=input.value();var targets=input.targets();var direction=input.motionDirection();String charge=input.charge();int filters=input.filters();
        switch(builtin) {
            case EVENT_VALUE -> value=context.eventValue();
            case CONSTANT -> value=node.setting();
            case READ -> value=(double)(switch(node.preset()) {
                case 0 -> context.movement().distance();case 1 -> context.player().getHealth();
                case 2 -> context.player().getMaxHealth()-context.player().getHealth();default -> throw Texts.error("srps.builtin_graph_node.text_55");
            });
            case RATIO -> value=value*node.setting();
            case COUNT -> {if(!context.state().count(node.id(),(int)node.setting()))return null;}
            case SNEAKING,SPRINTING,JUMPING -> {if(!matches(context.player(),node))return null;}
            case STORE -> {
                value=context.state().accumulate(node.id(),value,context.time(),node.setting());
                if(value+1e-8<node.setting())return null;
                charge=node.id();
            }
            case SELF -> targets=List.of(context.player());
            case OTHER -> {if(context.eventEntity()==null || !context.eventEntity().isAlive() || context.eventEntity().level()!=context.player().level())return null;targets=List.of(context.eventEntity());}
            case RANGE -> {
                if(input.position()!=null) {
                    if (!input.position().isIn(context.player().level())) return null;
                    input=input.withArea(new PathAbilityExecution.Area(input.position().pos(),node.range().radius()));
                    targets=PathAbilityExecution.rangeTargets(context.player(),input.position().pos(),node.range().radius(),node.range().excludeSelf());
                    if(targets.isEmpty())return null;
                    break;
                }
                Entity center=node.range().eventCenter()?context.eventEntity():context.player();
                if(center==null || center.level()!=context.player().level())return null;
                input=input.withArea(new PathAbilityExecution.Area(center.position(),node.range().radius()));
                targets=PathAbilityExecution.rangeTargets(context.player(),center,node.range().radius(),node.range().excludeSelf());
                if(targets.isEmpty())return null;
            }
            case FILTER -> {
                targets=targets.stream().filter(target -> PathAbilityMovement.matchesEntity(target,node.preset(),context.movement())).toList();
                if(targets.isEmpty())return null;
                filters|=1<<node.preset();
            }
            case HEAL,HARM,MOTION,SUPPORT -> {
                boolean cooldown=builtin!=BuiltinNode.SUPPORT && context.usesResultCooldown(node);
                if(cooldown && !context.ready(node.id()))return null;
                targets=context.optionalTargets(input,node.initialTarget()==SrpsAbilityNodes.OTHER?context.eventEntity():context.player());
                if(targets.isEmpty())return null;
                double amount=node.actionValue(context.optionalNumber(input,node.initialValue()));
                if(!Double.isFinite(amount) || amount<=0)return null;
                double actual=0;
                if(node.kind()==SrpsAbilityNodes.MOTION)actual=context.applyMotion(amount,targets,direction);
                else if(node.kind()==SrpsAbilityNodes.SUPPORT) {
                    actual=PathAbilityMovement.support(context.player(),targets.stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast).toList(),amount,filters,context.editorEffectOwner());context.recordMotion(actual*2);
                } else for(var target:targets)actual+=context.applyHealth(amount,target,builtin==BuiltinNode.HEAL);
                if(actual>0 && cooldown)context.state().cooldown(node.id(),context.time());
                value=actual;
                if(value<=0)return null;
                if(charge!=null)context.state().consume(charge,value);
                charge=null;
            }
            default -> throw Texts.error("srps.builtin_graph_node.text_54");
        }
        if(builtin==BuiltinNode.EVENT_VALUE || builtin==BuiltinNode.READ || builtin==BuiltinNode.CONSTANT)charge=null;
        if(builtin==BuiltinNode.SELF || builtin==BuiltinNode.OTHER)input=input.withArea(null);
        if(builtin==BuiltinNode.SELF || builtin==BuiltinNode.OTHER || builtin==BuiltinNode.RANGE)filters=0;
        if(builtin==BuiltinNode.SELF || builtin==BuiltinNode.OTHER || builtin==BuiltinNode.RANGE || builtin==BuiltinNode.FILTER)
            input=input.withTargets(targets);
        return input.withValue(value).withCharge(charge).withFilters(filters);
    }
    private static String description(BuiltinNode kind) {
        return switch(kind) {
            case SNEAKING -> "srps.builtin_graph_node.text_53";
            case SPRINTING -> "srps.builtin_graph_node.text_52";
            case JUMPING -> "srps.builtin_graph_node.text_51";
            case COUNT -> "srps.builtin_graph_node.text_50";
            case EVENT_VALUE -> "srps.builtin_graph_node.text_31";
            case RATIO -> "srps.builtin_graph_node.text_49";
            case STORE -> "srps.builtin_graph_node.text_48";
            case SELF -> "srps.builtin_graph_node.text_47";
            case OTHER -> "srps.builtin_graph_node.text_46";
            case HEAL -> "srps.builtin_graph_node.text_45";
            case HARM -> "srps.builtin_graph_node.text_44";
            case READ -> "srps.builtin_graph_node.text_43";
            case CONSTANT -> "srps.builtin_graph_node.text_42";
            case RANGE -> "srps.builtin_graph_node.text_41";
            case FILTER -> "srps.builtin_graph_node.text_40";
            case MOTION -> "srps.builtin_graph_node.text_39";
            case SUPPORT -> "srps.builtin_graph_node.text_38";
            default -> throw Texts.error("srps.builtin_graph_node.text_10");
        };
    }
    @Override public String summary(PathAbilityDesign.Node node) {return switch(builtin) {
            case FILTER -> node.preset()==0?"srps.node.filter.contact.summary":description(builtin);
            case COUNT -> Texts.format("srps.builtin_graph_node.text_37", node.presetLabel());
            case RATIO -> Texts.format("srps.builtin_graph_node.text_36", node.presetLabel());
            case STORE -> Texts.format("srps.builtin_graph_node.text_35", node.presetLabel());
            default -> description(builtin);
        };}
    @Override public List<Component> details(PathAbilityDesign.Node node) {
        return builtin == BuiltinNode.FILTER && node.preset() == 0 ? CONTACT_DETAILS : super.details(node);
    }

    private static List<Component> defaultDetails(BuiltinNode builtin) {
        return switch(builtin) {
            case SNEAKING -> NodeExamples.details("srps.node.condition.usage", NodeExamples.movement(BuiltinNode.SNEAKING));
            case SPRINTING -> NodeExamples.details("srps.node.condition.usage", NodeExamples.movement(BuiltinNode.SPRINTING));
            case JUMPING -> NodeExamples.details("srps.node.jumping.usage", NodeExamples.movement(BuiltinNode.JUMPING));
            case COUNT -> Texts.lines("srps.node.count.usage","srps.node.count.example");
            case EVENT_VALUE -> NodeExamples.details("srps.node.event_value.usage", NodeExamples.LIFE_STEAL);
            case RATIO -> Texts.lines("srps.node.ratio.usage","srps.node.ratio.example");
            case STORE -> Texts.lines("srps.node.store.usage","srps.node.store.example");
            case SELF -> NodeExamples.details("srps.node.self.usage", NodeExamples.HEAL_SELF);
            case OTHER -> NodeExamples.details("srps.node.other.usage", NodeExamples.RETALIATE);
            case HEAL -> NodeExamples.details("srps.node.heal.usage", NodeExamples.HEAL_SELF);
            case HARM -> NodeExamples.details("srps.node.harm.usage", NodeExamples.RETALIATE);
            case READ -> NodeExamples.details("srps.node.read.usage",
                NodeExamples.chain(NodeExamples.setting("srps.builtin_node.text_26", "srps.builtin_node.text_9"), Texts.component("srps.builtin_node.text_27")));
            case CONSTANT -> NodeExamples.details("srps.node.constant.usage", NodeExamples.HEAL_SELF);
            case RANGE -> NodeExamples.details("srps.node.range.usage", NodeExamples.chain("srps.builtin_node.text_24", "srps.builtin_node.text_27"));
            case FILTER -> NodeExamples.details("srps.node.filter.usage", NodeExamples.WALK_ON_WATER);
            case MOTION -> NodeExamples.details("srps.node.motion.usage", NodeExamples.LIFT);
            case SUPPORT -> NodeExamples.details("srps.node.support.usage", NodeExamples.WALK_ON_WATER);
            default -> throw Texts.error("srps.builtin_graph_node.text_10");
        };
    }

    @Override public ResourceLocation icon() {
        return builtin==BuiltinNode.HARM?ResourceLocation.fromNamespaceAndPath("srps","textures/ui/ability_rules/hit.png"):super.icon();
    }
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {
        boolean movement=switch(builtin) {case MOTION,SUPPORT,SNEAKING,SPRINTING,JUMPING,FILTER -> true;case READ -> node.preset()==0;default -> false;};
        return movement?Set.of(SrpsPaths.TRAILBLAZE):Set.of();
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow state,PathAbilityRule.Trigger<?> trigger,boolean flow,boolean energy) {
        boolean value=state.value,direction=state.direction;var target=state.target;
        var required=new ArrayList<Requirement>();
        switch(builtin) {
            case COUNT,SELF,CONSTANT,SNEAKING,SPRINTING,JUMPING -> required.add(new Requirement("srps.parameter.flow",flow,false));
            case RANGE -> {
                required.add(new Requirement("srps.parameter.flow",flow,false));
                boolean position=state.position || flow && trigger.hasPosition();
                required.add(state.optionalInput(trigger,flow,PathNodeType.ValueType.POSITION));
                if(node.range().eventCenter() && !position)required.add(new Requirement(trigger.entityLabel(),flow && trigger.hasEventEntity(),false,PathNodeType.ValueType.ENTITY));
            }
            case READ -> required.add(new Requirement(node.preset()==0?"srps.srps_triggers.text_10":"srps.parameter.flow",flow && (node.preset()!=0 || trigger==SrpsTriggers.MOVE),false));
            case OTHER -> {required.add(new Requirement("srps.parameter.flow",flow,false));required.add(new Requirement(trigger.entityLabel(),flow && trigger.hasEventEntity(),false));}
            case EVENT_VALUE -> required.add(new Requirement(trigger.valueLabel(),flow && trigger.hasEventValue(),false));
            case RATIO,STORE -> required.add(new Requirement("srps.parameter.number",value,false));
            case FILTER -> required.add(new Requirement("srps.parameter.entities",target!=null,false));
            case HEAL,HARM,MOTION,SUPPORT -> {
                required.add(state.optionalInput(trigger,flow,PathNodeType.ValueType.NUMBER));
                if(node.kind()==SrpsAbilityNodes.MOTION)required.add(new Requirement("srps.parameter.direction",direction,false));
                required.add(state.optionalInput(trigger,flow && (builtin!=BuiltinNode.HARM || target!=SrpsAbilityNodes.SELF),PathNodeType.ValueType.ENTITY));
                if(target==null && node.initialTarget()==SrpsAbilityNodes.OTHER && !trigger.provides(PathNodeType.ValueType.ENTITY))
                    required.add(new Requirement(trigger.entityLabel(),false,false));
                required.add(new Requirement("srps.parameter.energy",energy,false));
            }
        }
        return List.copyOf(required);
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return switch(builtin) {
            case COUNT,SNEAKING,SPRINTING,JUMPING -> List.of("srps.parameter.flow");
            case SELF,OTHER,RANGE,FILTER -> List.of("srps.parameter.entities");
            case HEAL,HARM,MOTION,SUPPORT -> List.of("srps.parameter.flow","srps.parameter.result_number");
            default -> List.of("srps.parameter.number");
        };}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return switch(parameter) {
            case "srps.parameter.flow" -> true;
            case "srps.parameter.number","srps.parameter.result_number" -> builtin==BuiltinNode.RATIO || builtin==BuiltinNode.STORE || terminal();
            case "srps.parameter.entities" -> builtin==BuiltinNode.FILTER || terminal();
            case "srps.parameter.direction" -> builtin==BuiltinNode.MOTION;
            case "srps.parameter.position" -> builtin==BuiltinNode.RANGE;
            default -> false;
        };
    }
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return switch(parameter.id()) {
            case "event_value" -> builtin==BuiltinNode.EVENT_VALUE;
            case "event_entity" -> builtin==BuiltinNode.OTHER;
            case "motion_speed" -> builtin==BuiltinNode.READ && node.preset()==0;
            case "position" -> builtin==BuiltinNode.RANGE && !flow.position;
            default -> false;
        };
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {
        return switch(parameter) {
            case "srps.parameter.number","srps.parameter.result_number" -> builtin==BuiltinNode.EVENT_VALUE || builtin==BuiltinNode.READ || builtin==BuiltinNode.CONSTANT || terminal();
            case "srps.parameter.entities" -> builtin==BuiltinNode.SELF || builtin==BuiltinNode.OTHER || builtin==BuiltinNode.RANGE;
            default -> false;
        };
    }

    @Override public String parameterText(PathAbilityDesign.Node node) {
        if(builtin==BuiltinNode.FILTER && node.preset()==0)return "srps.node.filter.contact.usage";
        if(builtin==BuiltinNode.RANGE)return Texts.format("srps.block_range_node.text_9", PathAbilityDesign.Node.number(node.range().radius()));
        if(builtin==BuiltinNode.CONSTANT)return Texts.format("srps.builtin_graph_node.text_8", node.presetLabel());
        if(terminal())return Texts.format("srps.builtin_graph_node.text_7", PathAbilityDesign.Node.number(node.setting()*100), node.actionTier());
        return Texts.format("srps.builtin_graph_node.text_6", node.presetLabel(), (discrete()?"":Texts.format("srps.builtin_graph_node.text_5", PathAbilityDesign.Node.number(node.setting()/reset(node).setting()))));
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        var result=new ArrayList<Control>();var choices=new ArrayList<Option>();
        if(discrete())for(int i=0;i<presets().size();i++) {
            int preset=i;
            choices.add(new Option("graph-choice-"+node.id()+"-"+i,presets().get(i),
                n -> n.preset()==preset,n -> n.withPreset(preset)));
        }
        if(builtin==BuiltinNode.RANGE) {
            choices.add(new Option("graph-range-center","srps.builtin_graph_node.text_4",n -> n.range().eventCenter(),n ->
                n.withRange(new PathAbilityDesign.RangeSettings(n.range().radius(),!n.range().eventCenter(),n.range().excludeSelf()))));
            choices.add(new Option("graph-range-exclude","srps.builtin_graph_node.text_3",n -> n.range().excludeSelf(),n ->
                n.withRange(new PathAbilityDesign.RangeSettings(n.range().radius(),n.range().eventCenter(),!n.range().excludeSelf()))));
        }
        if(!choices.isEmpty())result.add(new Choice(choices));
        if(builtin==BuiltinNode.RANGE)result.add(new NumberControl("graph-range-radius",.01f,(float)PathAbilityDesign.RangeSettings.MAX_RADIUS,.01f,n -> n.range().radius(),
            (n,v) -> n.withRange(new PathAbilityDesign.RangeSettings(Math.max(.01,Math.round(v*100)/100.0),n.range().eventCenter(),n.range().excludeSelf())),
            new float[]{.01f,2,4,6,8},new String[]{"0.01","2","4","6","8"}));
        else if(builtin==BuiltinNode.CONSTANT)result.add(new NumberControl("graph-slider-"+node.id(),1,PathAbilityDesign.Node.MAX_CONSTANT,1,PathAbilityDesign.Node::setting,
            (n,v) -> n.withPreset(Math.round(v)-1),new float[]{1,2,3,4,5},new String[]{"1","2","3","4","5"}));
        else if(terminal())result.add(new NumberControl("graph-tier-slider-"+node.id(),1,PathAbilityDesign.Node.MAX_ACTION_TIER,1,PathAbilityDesign.Node::actionTier,
            (n,v) -> n.withActionTier(Math.round(v)),new float[]{1,3,5,7,10},new String[]{"1","3","5","7","10"}));
        else if(builtin==BuiltinNode.COUNT)result.add(new NumberControl("graph-slider-"+node.id(),1,15,1,PathAbilityDesign.Node::setting,
            (n,v) -> n.withPreset(1000+Math.round(v/3*100)),new float[]{1,3,6,9,12,15},new String[]{"1","3","6","9","12","15"}));
        else if(!discrete() && configurable()) {
            int maximum=maximumPreset()-1100;
            result.add(new NumberControl("graph-slider-"+node.id(),-100,maximum,1,n -> (n.setting()/reset(n).setting()-1)*100,
                (n,v) -> n.withPreset(1100+Math.round(v)),new float[]{-100,0,maximum/2f,maximum},
                new String[]{"0×","1×",PathAbilityDesign.Node.number(1+maximum/200.0)+"×",PathAbilityDesign.Node.number(1+maximum/100.0)+"×"}));
        }
        return List.copyOf(result);
    }

    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {
        if(!terminal() || tier<1 || tier>PathAbilityDesign.Node.MAX_ACTION_TIER)throw Texts.error("srps.builtin_graph_node.text_2");
        int index=tier==5?0:tier<5?tier:tier-1;
        return node.withPreset(builtin==BuiltinNode.MOTION?index*2:index);
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {
        return discrete()?IntStream.range(0,presets().size()).mapToObj(node::withPreset).toList():List.of(node);
    }
    @Override public List<List<Kind>> completionPrefixes() {
        var self=SrpsAbilityNodes.SELF;var ratio=SrpsAbilityNodes.RATIO;
        var value=SrpsAbilityNodes.EVENT_VALUE;var other=SrpsAbilityNodes.OTHER;
        return List.of(List.of(),List.of(self),List.of(other),List.of(ratio),List.of(ratio,self),List.of(ratio,other),List.of(self,ratio),
            List.of(value,ratio,self),List.of(value,ratio,other),List.of(SrpsAbilityNodes.READ,ratio,self),
            List.of(SrpsAbilityNodes.READ,ratio,SrpsAbilityNodes.DIRECTION,self),List.of(SrpsAbilityNodes.DIRECTION,self));
    }
}
