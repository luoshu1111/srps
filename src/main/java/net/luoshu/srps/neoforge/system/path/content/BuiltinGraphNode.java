package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.system.path.general.ability.*;

import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import java.util.*;

import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Kind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// 现有节点内容实现，通过图节点契约向公共编辑器和执行器提供行为。
public final class BuiltinGraphNode extends PathGraphNode<BuiltinNodeSettings> {
    private final BuiltinNode builtin;
    public BuiltinGraphNode(BuiltinNode builtin,java.util.function.Function<BuiltinNodeSettings,PathType> owner) {
        super(type(builtin,owner),BuiltinNodeSettings.FIELDS,builtin.label(),description(builtin),category(builtin));this.builtin=builtin;
    }
    private static PathNodeType<BuiltinNodeSettings> type(BuiltinNode kind,java.util.function.Function<BuiltinNodeSettings,PathType> owner) {
        var codec=BuiltinNodeSettings.CODEC.validate(settings -> {
            int preset=settings.preset();
            boolean valid=preset>=0 && preset<(kind==BuiltinNode.CONSTANT?20:kind.terminal()?(kind==BuiltinNode.MOTION?2:1)*10:Math.max(1,kind.presets().size()))
                || !kind.terminal() && !kind.presets().isEmpty() && !kind.discrete() && preset>=1000 && preset<=kind.maximumPreset();
            return valid?com.mojang.serialization.DataResult.success(settings):com.mojang.serialization.DataResult.error(() -> "节点参数无效");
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
    @Override public double setting(PathAbilityDesign.Node node) {return view(node).setting();}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return view(node).parameterExtraCost();}
    @Override public double cost(PathAbilityDesign.Node node) {return view(node).cost();}
    @Override public int actionTier(PathAbilityDesign.Node node) {return view(node).actionTier();}
    @Override public int defaultCost() {return switch(builtin) {
        case COUNT,SELF,OTHER,DIRECTION,FILTER,SNEAKING,SPRINTING,JUMPING -> 1;case EVENT_VALUE,RATIO,READ,CONSTANT -> 2;
        case STORE,RANGE -> 3;case HEAL,MOTION,SUPPORT -> 4;case HARM -> 6;
    };}
    @Override public double initialValue() {return builtin==BuiltinNode.SUPPORT?2:1;}
    @Override public Kind initialTarget() {return builtin==BuiltinNode.HARM?SrpsAbilityNodes.OTHER:SrpsAbilityNodes.SELF;}
    @Override public boolean matches(Player player,PathAbilityDesign.Node node) {
        boolean active=switch(builtin) {case SNEAKING -> player.isShiftKeyDown();case SPRINTING -> player.isSprinting();case JUMPING -> PathAbilityMovement.jumping(player);default -> throw new IllegalArgumentException("不是判定节点");};
        return node.preset()==0?active:!active;
    }
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(builtin==BuiltinNode.HARM && trigger==SrpsTriggers.NONE)throw new IllegalArgumentException("伤害需要有效触发器");
        if(builtin==BuiltinNode.EVENT_VALUE && !trigger.hasEventValue())throw new IllegalArgumentException("此节点需要事件数值");
        if((builtin==BuiltinNode.OTHER || builtin==BuiltinNode.RANGE && node.range().eventCenter() && !flow.position && !trigger.hasPosition()) && !trigger.hasEventEntity())throw new IllegalArgumentException("此节点需要事件中的任何生物");
        if((builtin==BuiltinNode.READ && node.preset()==0 || builtin==BuiltinNode.DIRECTION && node.preset()!=1 && node.preset()!=3 && node.preset()!=4 || builtin==BuiltinNode.FILTER && node.preset()==0)
            && trigger!=SrpsTriggers.MOVE)throw new IllegalArgumentException("此参数需要移动触发");
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        switch(builtin) {
            case EVENT_VALUE,READ,CONSTANT -> {if(flow.value)throw new IllegalArgumentException("数字不能重复读取");flow.value=true;}
            case DIRECTION -> flow.direction=true;
            case RATIO -> {if(!flow.value || flow.ratio)throw new IllegalArgumentException("取比例需要数字且不能重复");flow.ratio=true;}
            case STORE -> {if(!flow.ratio || ++flow.stores>1)throw new IllegalArgumentException("积蓄前需要效果数字，且不能重复积蓄");}
            case SELF,OTHER,RANGE -> {if(flow.target!=null && !(builtin==BuiltinNode.RANGE && flow.position))throw new IllegalArgumentException("已经选择任何生物");flow.target=node.kind();}
            case FILTER -> {if(flow.target==null)throw new IllegalArgumentException("筛选前先选择生物");}
            case COUNT,SNEAKING,SPRINTING,JUMPING -> {}
            case HEAL,HARM,MOTION,SUPPORT -> {
                if(node.kind()==SrpsAbilityNodes.MOTION && !flow.direction)throw new IllegalArgumentException("施加运动需要方向");
                if(node.kind()==SrpsAbilityNodes.HARM && flow.target==SrpsAbilityNodes.SELF)throw new IllegalArgumentException("不能伤害自己");
                flow.value=true;flow.ratio=true;flow.target=null;flow.stores=0;
            }
        }
    }
    public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        Double value=input.value();var targets=input.targets();var direction=input.direction();String charge=input.charge();int filters=input.filters();
        switch(builtin) {
            case EVENT_VALUE -> value=context.eventValue();
            case CONSTANT -> value=node.setting();
            case READ -> value=(double)(switch(node.preset()) {
                case 0 -> context.movement().distance();case 1 -> context.player().getHealth();
                case 2 -> context.player().getMaxHealth()-context.player().getHealth();default -> throw new IllegalArgumentException("读取模式无效");
            });
            case DIRECTION -> direction=switch(node.preset()) {
                case 0 -> context.movement().movement().normalize();case 1 -> context.player().getLookAngle();
                case 2 -> context.movement().movement().multiply(1,0,1).normalize();
                case 3 -> new Vec3(0,1,0);case 4 -> new Vec3(0,-1,0);default -> context.movement().movement().normalize().scale(-1);
            };
            case RATIO -> value=value*node.setting();
            case COUNT -> {if(!context.state().count(node.id(),(int)node.setting()))return null;}
            case SNEAKING,SPRINTING,JUMPING -> {if(!new PathAbilityRule.Condition(node).matches(context.player()))return null;}
            case STORE -> {
                value=context.state().accumulate(node.id(),value,context.time(),node.setting());
                if(value+1e-8<node.setting())return null;
                charge=node.id();
            }
            case SELF -> targets=List.of(context.player());
            case OTHER -> {if(context.eventEntity()==null || !context.eventEntity().isAlive() || context.eventEntity().level()!=context.player().level())return null;targets=List.of(context.eventEntity());}
            case RANGE -> {
                if(input.position()!=null) {
                    targets=PathAbilityExecution.rangeTargets(context.player(),input.position().pos(),node.range().radius(),node.range().excludeSelf());
                    if(targets.isEmpty())return null;
                    break;
                }
                Entity center=node.range().eventCenter()?context.eventEntity():context.player();
                if(center==null || center.level()!=context.player().level())return null;
                targets=PathAbilityExecution.rangeTargets(context.player(),center,node.range().radius(),node.range().excludeSelf());
                if(targets.isEmpty())return null;
            }
            case FILTER -> {
                targets=targets.stream().filter(target -> PathAbilityMovement.matchesEntity(target,node.preset(),context.movement())).toList();
                if(targets.isEmpty())return null;
                filters|=1<<node.preset();
            }
            case HEAL,HARM,MOTION,SUPPORT -> {
                if(node.kind()!=SrpsAbilityNodes.SUPPORT && !context.state().ready(node.id(),context.time()))return null;
                if(targets.isEmpty()) {
                    Entity target=node.initialTarget()==SrpsAbilityNodes.OTHER?context.eventEntity():context.player();
                    if(target==null || !target.isAlive() || target.level()!=context.player().level())return null;
                    targets=List.of(target);
                }
                double amount=node.actionValue(value);
                if(!Double.isFinite(amount) || amount<=0)return null;
                double actual=0;
                if(node.kind()==SrpsAbilityNodes.MOTION)actual=context.applyMotion(amount,targets,direction,node.motionMode()==1);
                else if(node.kind()==SrpsAbilityNodes.SUPPORT) {
                    actual=PathAbilityMovement.support(context.player(),targets.stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast).toList(),amount,filters);context.recordMotion(actual*2);
                } else for(var target:targets)actual+=context.applyHealth(amount,target,builtin==BuiltinNode.HEAL);
                if(actual>0 && node.kind()!=SrpsAbilityNodes.SUPPORT)context.state().cooldown(node.id(),context.time());
                value=actual;
                if(value<=0)return null;
                if(charge!=null)context.state().consume(charge,value);
                charge=null;targets=List.of();filters=0;
            }
            default -> throw new IllegalArgumentException("节点尚未接入执行");
        }
        return input.withValue(value).withTargets(targets).withDirection(direction).withCharge(charge).withFilters(filters);
    }
    private static String description(BuiltinNode kind) {
        return switch(kind) {
            case SNEAKING -> "按自身下蹲状态决定是否继续";
            case SPRINTING -> "按自身疾跑状态决定是否继续";
            case JUMPING -> "按自身跳跃状态决定是否继续";
            case COUNT -> "每触发3次，继续1次";
            case EVENT_VALUE -> "读取触发事件的数值";
            case RATIO -> "按比例缩放数字，可调至200%";
            case STORE -> "攒满2点再释放，10秒不用会清空";
            case SELF -> "选择自己";
            case OTHER -> "选择触发事件提供的任何生物";
            case HEAL -> "给选中的生物回血";
            case HARM -> "伤害选中的生物，不伤队友";
            case READ -> "读取自身速度、生命或损失生命";
            case CONSTANT -> "提供固定数字";
            case DIRECTION -> "提供运动、视线或指定方向";
            case RANGE -> "选取周围的任何生物";
            case FILTER -> "按接触、介质或下方碰撞筛选生物";
            case MOTION -> "向目标叠加或设定运动";
            case SUPPORT -> "在目标脚下形成临时承托面";
            default -> throw new IllegalArgumentException("节点尚未开放");
        };
    }
    @Override public String summary(PathAbilityDesign.Node node) {return switch(builtin) {
            case COUNT -> "每触发"+node.presetLabel()+"，继续一次";
            case RATIO -> "数字乘以"+node.presetLabel();
            case STORE -> "攒满"+node.presetLabel()+"再释放";
            default -> description(builtin);
        };}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        var details=new ArrayList<String>();
        switch(builtin) {
            case SNEAKING,SPRINTING -> details.add("当前判定："+node.presetLabel());
            case JUMPING -> {details.add("当前判定："+node.presetLabel());details.add("起跳后至落地有效，直接下落不算跳跃");}
            case COUNT -> details.add("分叉不重复计数");
            case EVENT_VALUE -> details.add("读取触发事件的数值");
            case RATIO -> {details.add("数字乘以比例，分叉不分摊");details.add("超过100%追加递增费用");}
            case STORE -> {details.add("10秒未使用则清空");details.add("未生效时保留积攒；修改参数或连线会清空");}
            case SELF -> details.add("选择自己；接伤害不会伤到自己");
            case OTHER -> {details.add("事件中的任何生物无效时不生效");details.add("不伤队友，不绕过服务器PVP规则");}
            case HEAL,HARM -> {
                details.add("虚数能消耗暂时停用；节点独立冷却1秒");
                details.add("每个目标获得完整效果数字");
                details.add("成功后输出实际效果数字");
            }
            case READ -> {details.add("读取本刻移动距离、自身生命或损失生命");details.add("速度单位为格/刻");}
            case CONSTANT -> details.add("默认1，最大20；每增加1，费用增加0.5");
            case DIRECTION -> details.add("选择运动、视线、水平、上下或反向");
            case RANGE -> details.add("按所选中心与半径选择已加载的任何生物，可选排除自己");
            case FILTER -> details.add("保留符合接触、水中、水面或下方碰撞条件的目标");
            case MOTION -> {details.add("强度乘入效果数字");details.add("每个动作节点独立冷却1秒，目标不分摊效果");details.add("虚数能消耗暂时停用");}
            case SUPPORT -> {details.add("默认持续2秒，移动可续期，下蹲解除");details.add("虚数能消耗暂时停用；水面筛选随目标复查");}
            default -> throw new IllegalArgumentException("节点尚未开放");
        }
        return List.copyOf(details);
    }

    @Override public ResourceLocation icon() {
        return builtin==BuiltinNode.HARM?ResourceLocation.fromNamespaceAndPath("srps","textures/ui/ability_rules/hit.png"):super.icon();
    }
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {
        boolean movement=switch(builtin) {case MOTION,SUPPORT,DIRECTION,SNEAKING,SPRINTING,JUMPING,FILTER -> true;case READ -> node.preset()==0;default -> false;};
        return movement?Set.of(SrpsPaths.TRAILBLAZE):Set.of();
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow state,PathAbilityRule.Trigger<?> trigger,boolean flow,boolean energy) {
        boolean value=state.value,ratio=state.ratio,direction=state.direction;var target=state.target;
        var required=new ArrayList<Requirement>();
        switch(builtin) {
            case COUNT,SELF,CONSTANT,SNEAKING,SPRINTING,JUMPING -> required.add(new Requirement("触发",flow,false));
            case RANGE -> {
                required.add(new Requirement("触发",flow,false));
                boolean position=state.position || flow && trigger.hasPosition();
                required.add(new Requirement("位置",position,true));
                if(node.range().eventCenter() && !position)required.add(new Requirement(trigger.entityLabel(),flow && trigger.hasEventEntity(),false));
            }
            case READ -> required.add(new Requirement(node.preset()==0?"运动速度":"触发",flow && (node.preset()!=0 || trigger==SrpsTriggers.MOVE),false));
            case DIRECTION -> {
                boolean movement=node.preset()!=1 && node.preset()!=3 && node.preset()!=4;
                required.add(new Requirement(movement?"运动方向":"触发",flow && (!movement || trigger==SrpsTriggers.MOVE),false));
            }
            case OTHER -> {required.add(new Requirement("触发",flow,false));required.add(new Requirement(trigger.entityLabel(),flow && trigger.hasEventEntity(),false));}
            case EVENT_VALUE -> required.add(new Requirement(trigger.valueLabel(),flow && trigger.hasEventValue(),false));
            case RATIO -> required.add(new Requirement("数字",value && !ratio,false));
            case STORE -> required.add(new Requirement("数字",value && ratio,false));
            case FILTER -> {
                required.add(new Requirement("任何生物",target!=null,false));
                if(node.preset()==0)required.add(new Requirement("运动轨迹",flow && trigger==SrpsTriggers.MOVE,false));
            }
            case HEAL,HARM,MOTION,SUPPORT -> {
                required.add(new Requirement("数字",value,true));
                if(node.kind()==SrpsAbilityNodes.MOTION)required.add(new Requirement("方向",direction,false));
                required.add(new Requirement("任何生物",target!=null && (node.kind()!=SrpsAbilityNodes.HARM || target!=SrpsAbilityNodes.SELF),true));
                if(target==null && node.initialTarget()==SrpsAbilityNodes.OTHER)
                    required.add(new Requirement(trigger.entityLabel(),flow && trigger.hasEventEntity(),false));
                required.add(new Requirement("虚数能",energy,false));
            }
        }
        return List.copyOf(required);
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return switch(builtin) {
            case COUNT,SNEAKING,SPRINTING,JUMPING -> List.of("触发");
            case SELF,OTHER,RANGE,FILTER -> List.of("任何生物");
            case DIRECTION -> List.of("方向");
            case HEAL,HARM,MOTION,SUPPORT -> List.of("触发","实际效果数字");
            default -> List.of("数字");
        };}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return switch(parameter) {
            case "触发" -> true;
            case "数字","实际效果数字" -> builtin==BuiltinNode.RATIO || builtin==BuiltinNode.STORE || terminal();
            case "任何生物" -> builtin==BuiltinNode.FILTER || terminal();
            case "方向" -> builtin==BuiltinNode.MOTION;
            case "位置" -> builtin==BuiltinNode.RANGE;
            default -> false;
        };
    }
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return switch(parameter.id()) {
            case "event_value" -> builtin==BuiltinNode.EVENT_VALUE;
            case "event_entity" -> builtin==BuiltinNode.OTHER || builtin==BuiltinNode.RANGE && node.range().eventCenter() && !flow.position
                || terminal() && flow.target==null && node.initialTarget()==SrpsAbilityNodes.OTHER;
            case "motion_speed" -> builtin==BuiltinNode.READ && node.preset()==0;
            case "motion_direction" -> builtin==BuiltinNode.DIRECTION && node.preset()!=1 && node.preset()!=3 && node.preset()!=4;
            case "position" -> builtin==BuiltinNode.RANGE && !flow.position;
            default -> false;
        };
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {
        return parameter.equals("方向") && builtin==BuiltinNode.DIRECTION || parameter.equals("任何生物") && builtin==BuiltinNode.RANGE;
    }

    @Override public String parameterText(PathAbilityDesign.Node node) {
        if(builtin==BuiltinNode.RANGE)return "范围半径 "+PathAbilityDesign.Node.number(node.range().radius())+"格";
        if(builtin==BuiltinNode.CONSTANT)return "常数 "+node.presetLabel();
        if(terminal())return "强度 "+PathAbilityDesign.Node.number(node.setting()*100)+"% · "+node.actionTier()+"档";
        return "参数 "+node.presetLabel()+(discrete()?"":" · "+PathAbilityDesign.Node.number(node.setting()/reset(node).setting())+"倍");
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        var result=new ArrayList<Control>();var choices=new ArrayList<Option>();
        if(discrete())for(int i=0;i<presets().size();i++) {
            int preset=i;
            choices.add(new Option("graph-choice-"+node.id()+"-"+i,presets().get(i),
                n -> (builtin==BuiltinNode.MOTION?n.motionMode():n.preset())==preset,
                n -> builtin==BuiltinNode.MOTION?n.withMotion(preset,n.actionTier()):n.withPreset(preset)));
        }
        if(builtin==BuiltinNode.RANGE) {
            choices.add(new Option("graph-range-center","目标中心",n -> n.range().eventCenter(),n ->
                n.withRange(new PathAbilityDesign.RangeSettings(n.range().radius(),!n.range().eventCenter(),n.range().excludeSelf()))));
            choices.add(new Option("graph-range-exclude","排除自身",n -> n.range().excludeSelf(),n ->
                n.withRange(new PathAbilityDesign.RangeSettings(n.range().radius(),n.range().eventCenter(),!n.range().excludeSelf()))));
        }
        if(!choices.isEmpty())result.add(new Choice(choices));
        if(builtin==BuiltinNode.RANGE)result.add(new NumberControl("graph-range-radius",.01f,(float)PathAbilityDesign.RangeSettings.MAX_RADIUS,.01f,n -> n.range().radius(),
            (n,v) -> n.withRange(new PathAbilityDesign.RangeSettings(Math.max(.01,Math.round(v*100)/100.0),n.range().eventCenter(),n.range().excludeSelf())),
            new float[]{.01f,2,4,6,8},new String[]{"0.01","2","4","6","8"}));
        else if(builtin==BuiltinNode.CONSTANT)result.add(new NumberControl("graph-slider-"+node.id(),1,PathAbilityDesign.Node.MAX_CONSTANT,1,PathAbilityDesign.Node::setting,
            (n,v) -> n.withPreset(Math.round(v)-1),new float[]{1,5,10,15,20},new String[]{"1","5","10","15","20"}));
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

    @Override public int motionMode(PathAbilityDesign.Node node) {return builtin==BuiltinNode.MOTION?node.preset()%2:0;}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {
        if(!terminal() || tier<1 || tier>PathAbilityDesign.Node.MAX_ACTION_TIER)throw new IllegalArgumentException("动作档位无效");
        int index=tier==5?0:tier<5?tier:tier-1;
        return node.withPreset(builtin==BuiltinNode.MOTION?index*2+node.motionMode():index);
    }
    @Override public PathAbilityDesign.Node withMotion(PathAbilityDesign.Node node,int mode,int tier) {
        if(builtin!=BuiltinNode.MOTION || mode<0 || mode>1)throw new IllegalArgumentException("运动模式无效");
        return node.withPreset(mode).withActionTier(tier);
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {
        return discrete()?java.util.stream.IntStream.range(0,presets().size()).mapToObj(node::withPreset).toList():List.of(node);
    }
    @Override public List<List<Kind>> completionPrefixes() {
        var self=SrpsAbilityNodes.SELF;var ratio=SrpsAbilityNodes.RATIO;
        var value=SrpsAbilityNodes.EVENT_VALUE;var other=SrpsAbilityNodes.OTHER;
        return List.of(List.of(),List.of(self),List.of(other),List.of(ratio),List.of(ratio,self),List.of(ratio,other),List.of(self,ratio),
            List.of(value,ratio,self),List.of(value,ratio,other),List.of(SrpsAbilityNodes.READ,ratio,self),
            List.of(SrpsAbilityNodes.READ,ratio,SrpsAbilityNodes.DIRECTION,self),List.of(SrpsAbilityNodes.DIRECTION,self));
    }
}
