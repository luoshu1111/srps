package net.luoshu.srps.neoforge.path.general.talent;

import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeNode;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.network.codec.*;
import net.minecraft.util.StringRepresentable;

// 保存真实节点与有向连线，并将合法拓扑编译为可执行路径。
public record PathAbilityDesign(Map<PathType,Graph> paths) {
    public enum Kind implements StringRepresentable {
        CONDITION("condition","条件"), COUNT("count","每三次触发"), CHANCE("chance","概率触发"), EVENT_VALUE("event_value","伤害数值"), RATIO("ratio","取两成"), STORE("store","积攒"),
        SELF("self","自身"), OTHER("other","事件对方"), ALLY("ally","附近队友"), ENEMIES("enemies","附近敌人"),
        HEAL("heal","治疗"), HARM("harm","伤害"), REPAIR("repair","修复"), AFFIX("affix","词条效果"),
        HEALTH("health","自身生命"), MISSING_HEALTH("missing_health","自身缺血"), ENERGY("energy","虚数能余量"),
        TARGET_HEALTH("target_health","生物生命"), TARGET_MISSING("target_missing","生物缺血"), EQUIPMENT("equipment","装备损耗"),
        BASE_VALUE("base_value","基础数字"), STRENGTH("strength","转为强度"), BELOW("below","至多一半"), ABOVE("above","至少一半"),
        INTERVAL("interval","每秒一次"), DISTANCE("distance","每跑十格"),
        TB_MOVING("tb_moving","开拓"),
        TB_ASCENDING("tb_ascending","开拓"),
        TB_DESCENDING("tb_descending","开拓"),
        TB_SKY("tb_sky","开拓"),
        TB_SHELTER("tb_shelter","开拓"),
        TB_DARK("tb_dark","开拓"),
        TB_RAIN("tb_rain","开拓"),
        TB_CLIMBING("tb_climbing","开拓"),
        TB_SPEED("tb_speed","开拓"),
        TB_AIR("tb_air","开拓"),
        TB_FALL("tb_fall","开拓"),
        TB_ALTITUDE("tb_altitude","开拓"),
        TB_FOOD("tb_food","饱食余量"),
        TB_LIGHT("tb_light","开拓"),
        TB_WALK_DISTANCE("tb_walk_distance","开拓"),
        TB_SWIM_DISTANCE("tb_swim_distance","开拓"),
        TB_STEP("tb_step","开拓"),
        TB_CUSHION("tb_cushion","开拓"),
        TB_BREATHE("tb_breathe","开拓"),
        TB_EXTINGUISH("tb_extinguish","开拓");
        private final String id,label;
        Kind(String id,String label) {this.id=id;this.label=label;}
        public String getSerializedName() {return id;}
        public boolean trailblaze() {return this!=TB_FOOD && name().startsWith("TB_");}
        public String label() {return trailblaze()?TrailblazeNode.of(this).label():label;}
        public boolean terminal() {return trailblaze() && TrailblazeNode.of(this).action() || this==HEAL || this==HARM || this==REPAIR || this==AFFIX;}
        public boolean stateNumber() {return this==TB_FOOD || trailblaze() && TrailblazeNode.of(this).number() || this==HEALTH || this==MISSING_HEALTH || this==ENERGY || this==TARGET_HEALTH || this==TARGET_MISSING || this==EQUIPMENT;}
        public List<String> presets() {
            if(trailblaze())return TrailblazeNode.of(this).action()?List.of("1倍","2倍","3倍"):TrailblazeNode.of(this).category()==2?List.of("10格","5格","20格"):List.of();
            return switch(this) {
                case COUNT -> List.of("3次","2次","5次");case CHANCE -> List.of("20%","10%","50%");
                case BELOW,ABOVE -> List.of("50%","25%","75%");case INTERVAL -> List.of("1秒","3秒","5秒");
                case DISTANCE -> List.of("10格","5格","20格");case RATIO -> List.of("20%","10%","5%");
                case STORE -> List.of("2点","1点");case ALLY,ENEMIES -> List.of("6格","3格","9格");
                case STRENGTH -> List.of("100%","50%","75%");case BASE_VALUE -> List.of("0.5点","0.25点","0.1点");
                default -> List.of();
            };
        }
        public static final Codec<Kind> CODEC=StringRepresentable.fromEnum(Kind::values);
    }
    public record Node(String id,Kind kind,AffixType affix,int tier,PathAbilityRule.Modifier condition,int x,int y,int preset) {
        public static final Codec<Node> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(Node::id),Kind.CODEC.fieldOf("kind").forGetter(Node::kind),
            AffixType.CODEC.optionalFieldOf("affix",AffixType.SPEED).forGetter(Node::affix),Codec.intRange(0,9).optionalFieldOf("tier",0).forGetter(Node::tier),
            PathAbilityRule.Modifier.CODEC.optionalFieldOf("condition",PathAbilityRule.Modifier.LOW_HEALTH).forGetter(Node::condition),
            Codec.intRange(-500,1500).optionalFieldOf("x",240).forGetter(Node::x),Codec.intRange(-500,1200).optionalFieldOf("y",260).forGetter(Node::y),
            Codec.intRange(0,1500).optionalFieldOf("preset",0).forGetter(Node::preset)
        ).apply(i,Node::new));
        public Node {
            Objects.requireNonNull(kind);Objects.requireNonNull(affix);Objects.requireNonNull(condition);
            if(id==null || !id.matches("[a-z0-9_.-]{1,48}") || id.startsWith("root.") || tier<0 || tier>9 || x< -500 || x>1500 || y< -500 || y>1200
                || !(preset>=0 && preset<Math.max(1,kind.presets().size()) || !kind.presets().isEmpty() && preset>=1000 && preset<=1500))
                throw new IllegalArgumentException("节点数据无效");
        }
        public Node(String id,Kind kind,AffixType affix,int tier,PathAbilityRule.Modifier condition,int x,int y) {this(id,kind,affix,tier,condition,x,y,0);}
        public static Node module(String id,Kind kind,int x,int y) {return new Node(id,kind,AffixType.SPEED,0,PathAbilityRule.Modifier.LOW_HEALTH,x,y);}
        public static Node effect(AffixType affix,int tier) {return new Node(effectId(affix),Kind.AFFIX,affix,tier,PathAbilityRule.Modifier.LOW_HEALTH,0,0);}
        public Node withTier(int value) {return new Node(id,kind,affix,value,condition,x,y,preset);}
        public Node withPreset(int value) {return new Node(id,kind,affix,tier,condition,x,y,value);}
        public double setting() {
            if(kind.trailblaze()) {
                var type=TrailblazeNode.of(kind);
                if(type.action())return preset>=1000?Math.clamp((preset-1000)/100.0,.5,3):preset+1;
                if(type.category()==2)return preset>=1000?Math.max(.1,10*(preset-1000)/100.0):new double[]{10,5,20}[preset];
                return 0;
            }
            if(preset>=1000) {
                double value=withPreset(0).setting()*(preset-1000)/100.0;
                return switch(kind) {
                    case COUNT -> Math.max(1,Math.round(value));
                    case INTERVAL -> Math.max(1,Math.round(value));
                    case DISTANCE,STORE,ALLY,ENEMIES,BASE_VALUE -> Math.max(.01,value);
                    case CHANCE,BELOW,ABOVE,STRENGTH -> Math.clamp(value,0,1);
                    default -> value;
                };
            }
            return switch(kind) {
                case COUNT -> new double[]{3,2,5}[preset];case CHANCE -> new double[]{.2,.1,.5}[preset];case RATIO -> new double[]{.2,.1,.05}[preset];
                case BELOW,ABOVE -> new double[]{.5,.25,.75}[preset];case INTERVAL -> new double[]{20,60,100}[preset];
                case DISTANCE -> new double[]{10,5,20}[preset];case STORE -> new double[]{2,1}[preset];
                case ALLY,ENEMIES -> new double[]{6,3,9}[preset];case STRENGTH -> new double[]{1,.5,.75}[preset];
                case BASE_VALUE -> new double[]{.5,.25,.1}[preset];default -> 0;
            };
        }
        public double cost() {
            double base=defaultCost();
            return kind.presets().isEmpty()?base+tierExtraCost():Math.round(base*Math.max(.5,setting()/withPreset(0).setting())*100)/100.0;
        }
        public double tierExtraCost() {return kind==Kind.AFFIX?Math.round(tier*PathAbilityConfig.skillTierExtraCost()*100)/100.0:0;}
        public double cost(PathType path) {return PathNodeAffinities.cost(this,path);}
        public PathType exclusivePath() {return kind.trailblaze()?PathType.TRAILBLAZE:kind==Kind.AFFIX?affix.owner():null;}
        public boolean belongsTo(PathType path) {return exclusivePath()==null || exclusivePath()==path;}
        public PathNodeAffinities.Status affinity(PathType path) {return PathNodeAffinities.status(this,path);}
        public Set<PathType> affinities() {return PathNodeAffinities.paths(this);}
        public int defaultCost() {
            if(kind.trailblaze())return TrailblazeNode.of(kind).cost();
            return switch(kind) {
                case CONDITION,COUNT,CHANCE,INTERVAL,DISTANCE,SELF,OTHER -> 1;
                case TB_FOOD,EVENT_VALUE,RATIO,HEALTH,MISSING_HEALTH,ENERGY,TARGET_HEALTH,TARGET_MISSING,EQUIPMENT,BELOW,ABOVE -> 2;
                case STORE,STRENGTH,ALLY -> 3;
                case BASE_VALUE,ENEMIES,HEAL,REPAIR -> 4;
                case HARM -> 6;
                default -> throw new IllegalArgumentException("未知节点费用");
                case AFFIX -> affix.exclusive()?8:switch(affix) {
                    case SPEED,UNDERWATER_SPEED -> 4;
                    case DEFENSE,HEALING -> 5;
                    default -> 6;
                };
            };
        }
        public static String number(double value) {return java.math.BigDecimal.valueOf(value).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();}
        public String presetLabel() {
            if(kind.presets().isEmpty())return "";
            if(preset<1000)return kind.presets().get(preset);
            if(kind.trailblaze())return number(setting())+(TrailblazeNode.of(kind).action()?"倍":"格");
            return switch(kind) {
                case COUNT -> number(setting())+"次";case INTERVAL -> number(setting()/20)+"秒";
                case DISTANCE,ALLY,ENEMIES -> number(setting())+"格";
                case STORE,BASE_VALUE -> number(setting())+"点";
                default -> number(setting()*100)+"%";
            };
        }
        public String label() {
            if(preset==0)return kind==Kind.CONDITION?condition.displayName():kind.label();
            return switch(kind) {
                case COUNT -> "每"+presetLabel()+"触发";case CHANCE -> presetLabel()+"概率";
                case BELOW -> "至多"+presetLabel();case ABOVE -> "至少"+presetLabel();case INTERVAL -> "每"+presetLabel()+"一次";
                case DISTANCE -> "每跑"+presetLabel();case RATIO -> "取"+presetLabel();case STORE -> "积攒"+presetLabel();default -> kind.label();
            };
        }
    }
    public record Edge(String from,String to) {
        public static final Codec<Edge> CODEC=RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("from").forGetter(Edge::from),Codec.STRING.fieldOf("to").forGetter(Edge::to)).apply(i,Edge::new));
        public Edge {if(from==null || to==null || from.length()>48 || to.length()>48)throw new IllegalArgumentException("连线端点无效");}
    }
    public record Route(int root,List<Node> steps) {
        public Route {steps=List.copyOf(steps);}
        public Node output() {return steps.getLast();}
    }
    public record Graph(List<Node> nodes,List<Edge> edges) {
        public static final Graph EMPTY=new Graph(List.of(),List.of());
        public static final Codec<Graph> CODEC=RecordCodecBuilder.create(i -> i.group(Node.CODEC.sizeLimitedListOf(24).fieldOf("nodes").forGetter(Graph::nodes),
            Edge.CODEC.sizeLimitedListOf(32).fieldOf("edges").forGetter(Graph::edges)).apply(i,Graph::new));
        public Graph {
            nodes=List.copyOf(nodes);edges=List.copyOf(edges);
            if(nodes.size()>24 || edges.size()>32 || nodes.stream().map(Node::id).distinct().count()!=nodes.size() || new HashSet<>(edges).size()!=edges.size())
                throw new IllegalArgumentException("节点或连线重复，或超过24节点/32连线限制");
        }
        public List<Route> compile(int slots) {
            var byId=new HashMap<String,Node>();for(var node:nodes)byId.put(node.id(),node);
            var next=new HashMap<String,List<String>>();var incoming=new HashSet<String>();
            for(var edge:edges) {
                boolean root=edge.from().matches("root\\.[0-4]");
                if(!byId.containsKey(edge.to()) || !root && !byId.containsKey(edge.from()))throw new IllegalArgumentException("连线引用不存在的节点");
                if(root && Integer.parseInt(edge.from().substring(5))>=slots)throw new IllegalArgumentException("来源接口尚未开放");
                if(!incoming.add(edge.to()))throw new IllegalArgumentException("同一输入端口只接受一条线");
                var outputs=next.computeIfAbsent(edge.from(),key -> new ArrayList<>());outputs.add(edge.to());
                if(outputs.size()>2)throw new IllegalArgumentException("每个输出端口最多分为两路");
            }
            for(String id:byId.keySet())visit(id,next,new HashSet<>(),new HashSet<>());
            var result=new ArrayList<Route>();
            for(int root=0;root<slots;root++)walk(root,rootId(root),next,byId,new ArrayList<>(),result);
            return List.copyOf(result);
        }
        private static void visit(String id,Map<String,List<String>> next,Set<String> visiting,Set<String> done) {
            if(done.contains(id))return;
            if(!visiting.add(id))throw new IllegalArgumentException("技能图不能包含循环");
            for(String child:next.getOrDefault(id,List.of()))visit(child,next,visiting,done);
            visiting.remove(id);done.add(id);
        }
        private static void walk(int root,String id,Map<String,List<String>> next,Map<String,Node> nodes,List<Node> chain,List<Route> result) {
            for(String child:next.getOrDefault(id,List.of())) {
                var copy=new ArrayList<>(chain);var node=nodes.get(child);copy.add(node);
                if(copy.size()>8)throw new IllegalArgumentException("单路最多八个节点");
                if(node.kind().terminal()) {validateRoute(copy);result.add(new Route(root,copy));}
                walk(root,child,next,nodes,copy,result);
            }
        }
        public static void validateRoute(List<Node> steps) {
            boolean value=false,ratio=false,strength=false,state=false,support=false,referenced=false;Kind target=null;int stores=0;var conditions=new HashSet<PathAbilityRule.Modifier>();
            for(var node:steps) {
                if(node.kind().trailblaze()) {
                    var type=TrailblazeNode.of(node.kind());
                    if(type.number()) {
                        if(value)throw new IllegalArgumentException("一路只读取一种数字");
                        value=true;state=true;
                    } else if(type.action()) {
                        if(value || target!=null && target!=Kind.SELF)throw new IllegalArgumentException("探索动作只接受触发和自身目标");
                        value=false;ratio=false;strength=false;state=false;support=false;target=Kind.SELF;stores=0;
                    }
                    continue;
                }
                switch(node.kind()) {
                    case EVENT_VALUE -> {if(value)throw new IllegalArgumentException("事件数值不能重复读取");value=true;}
                    case TB_FOOD,HEALTH,MISSING_HEALTH,ENERGY,TARGET_HEALTH,TARGET_MISSING,EQUIPMENT -> {
                        if(value)throw new IllegalArgumentException("一路只读取一种数字，请分叉比较不同状态");
                        if((node.kind()==Kind.TARGET_HEALTH || node.kind()==Kind.TARGET_MISSING) && target==null)throw new IllegalArgumentException("先选择一个生物");
                        value=true;state=true;if(node.kind()==Kind.TARGET_HEALTH || node.kind()==Kind.TARGET_MISSING)referenced=true;
                    }
                    case BASE_VALUE -> {if(value)throw new IllegalArgumentException("已有数字，不需要再提供基础数字");value=true;ratio=true;support=true;}
                    case STRENGTH -> {
                        if(!value || strength)throw new IllegalArgumentException("先读取数字，再转为强度；不能重复转换");
                        if(support)throw new IllegalArgumentException("基础数字只用于治疗或修复，不能转为属性强度");strength=true;
                    }
                    case BELOW,ABOVE -> {
                        if(!value || !state || strength)throw new IllegalArgumentException("先读取生命、能量或装备状态，再比较比例");
                        value=false;state=false;
                    }
                    case RATIO -> {if(!value || ratio || state || strength)throw new IllegalArgumentException("取两成需要伤害数字且不能重复");ratio=true;}
                    case STORE -> {if(!ratio || strength || ++stores>1)throw new IllegalArgumentException("积蓄前需要效果数字，且不能重复积蓄");}
                    case SELF,OTHER,ALLY,ENEMIES -> {
                        if(target!=null && !referenced)throw new IllegalArgumentException("已经选过生物；读取它的状态后才能改选自身");
                        if(target!=null && node.kind()!=Kind.SELF)throw new IllegalArgumentException("读取生物状态后，只能改选自身属性");
                        target=node.kind();referenced=false;
                    }
                    case CONDITION -> conditions.add(node.condition());
                    case COUNT,CHANCE,INTERVAL,DISTANCE -> {}
                    case HEAL,HARM,REPAIR -> {
                        if(!ratio || target==null || strength || state)throw new IllegalArgumentException("先准备效果数字并选择一个生物");
                        if(node.kind()==Kind.HARM && (support || target==Kind.SELF))throw new IllegalArgumentException("基础数字不能造成伤害，也不能伤害自己");
                        value=true;ratio=true;strength=false;state=false;support=false;target=null;stores=0;
                    }
                    case AFFIX -> {
                        if(stores>0)throw new IllegalArgumentException("积蓄请用于治疗、伤害或修复");
                        if(value && !strength)throw new IllegalArgumentException("先把数字转为强度，再接属性技能");
                        if(target!=null && target!=Kind.SELF)throw new IllegalArgumentException("此技能只对自己生效，请先选自身");
                        if(strength && node.affix().exclusive())throw new IllegalArgumentException("专有动作只接受触发和条件，不接受强度数字");
                        value=false;ratio=false;strength=false;state=false;support=false;target=Kind.SELF;stores=0;
                    }
                }
            }
            new PathAbilityRule(PathAbilityRule.Trigger.PATH,List.copyOf(conditions));
        }
    }
    public static final PathAbilityDesign EMPTY=new PathAbilityDesign(Map.of());
    public static final Codec<PathAbilityDesign> CODEC=Codec.unboundedMap(PathType.CODEC,Graph.CODEC).xmap(PathAbilityDesign::new,PathAbilityDesign::paths);
    public static final StreamCodec<ByteBuf,PathAbilityDesign> STREAM_CODEC=ByteBufCodecs.fromCodec(CODEC);
    public PathAbilityDesign {paths=Map.copyOf(paths);}
    public static String rootId(int index) {return "root."+index;}
    public static String effectId(AffixType affix) {return "effect."+affix.getSerializedName();}
    public PathAbilityDesign with(PathType path,Graph graph) {var copy=new EnumMap<PathType,Graph>(PathType.class);copy.putAll(paths);copy.put(path,graph);return new PathAbilityDesign(copy);}
}
