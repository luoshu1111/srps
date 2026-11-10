package net.luoshu.srps.neoforge.path.general.ability;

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
        EVENT_VALUE("event_value","伤害数值"), RATIO("ratio","取两成"), COUNT("count","每三次触发"), STORE("store","积攒"),
        SELF("self","自身"), OTHER("other","事件对方"), HEAL("heal","治疗"), HARM("harm","伤害"),
        READ("read","读取"), CONSTANT("constant","常数"), DIRECTION("direction","方向"), RANGE("range","范围实体选择"), FILTER("filter","筛选"),
        MOTION("motion","施加运动"), SUPPORT("support","承托"),
        SNEAKING("sneaking","下蹲"), SPRINTING("sprinting","疾跑"), JUMPING("jumping","跳跃");
        public static final List<Kind> AVAILABLE=List.of(values());
        private final String id,label;
        Kind(String id,String label) {this.id=id;this.label=label;}
        public String getSerializedName() {return id;}
        public String label() {return label;}
        public boolean terminal() {return this==HEAL || this==HARM || this==MOTION || this==SUPPORT;}
        public boolean configurable() {return this==CONSTANT || terminal() || !presets().isEmpty();}
        public boolean judgment() {return this==SNEAKING || this==SPRINTING || this==JUMPING;}
        public boolean discrete() {return judgment() || this==READ || this==DIRECTION || this==FILTER || this==MOTION;}
        public int maximumPreset() {return this==RATIO?2000:this==RANGE?1200:1500;}
        public List<String> presets() {
            return switch(this) {
                case SNEAKING,SPRINTING,JUMPING -> List.of("满足","不满足");
                case COUNT -> List.of("3次","2次","5次");case RATIO -> List.of("20%","10%","5%","100%","150%","200%");
                case STORE -> List.of("2点","1点");
                case READ -> List.of("运动速度","生命","损失生命");
                case DIRECTION -> List.of("运动方向","视线方向","水平运动","向上","向下","反向");
                case RANGE -> List.of("3格","1格","6格");
                case FILTER -> List.of("接触生物","浸在水中","脚下水面","下方有碰撞","下方无碰撞");
                case MOTION -> List.of("叠加","设定");default -> List.of();
            };
        }
        public static final Codec<Kind> CODEC=StringRepresentable.fromEnum(Kind::values);
    }
    public record RangeSettings(double radius,boolean eventCenter,boolean excludeSelf) {
        public static final double MAX_RADIUS=8;
        public static final Codec<RangeSettings> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("radius").forGetter(RangeSettings::radius),
            Codec.BOOL.fieldOf("event_center").forGetter(RangeSettings::eventCenter),
            Codec.BOOL.fieldOf("exclude_self").forGetter(RangeSettings::excludeSelf)
        ).apply(i,RangeSettings::new));
        public RangeSettings {
            if(!Double.isFinite(radius) || radius<=0)throw new IllegalArgumentException("范围半径须为有效正数");
            radius=Math.min(radius,MAX_RADIUS);
        }
    }
    public record Node(String id,Kind kind,int x,int y,int preset,RangeSettings range) {
        public static final int MAX_ACTION_TIER=10;
        public static final int DEFAULT_ACTION_TIER=5;
        public static final int MAX_CONSTANT=20;
        public static final Codec<Node> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(Node::id),Kind.CODEC.fieldOf("kind").forGetter(Node::kind),
            Codec.intRange(-500,1500).fieldOf("x").forGetter(Node::x),Codec.intRange(-500,1200).fieldOf("y").forGetter(Node::y),
            Codec.intRange(0,2000).fieldOf("preset").forGetter(Node::preset),
            RangeSettings.CODEC.optionalFieldOf("range").forGetter(n -> n.kind()==Kind.RANGE?Optional.of(n.range()):Optional.empty())
        ).apply(i,(id,kind,x,y,preset,range) -> new Node(id,kind,x,y,preset,range.orElse(null))));
        public Node {
            Objects.requireNonNull(kind);
            if(range==null)range=new RangeSettings(kind==Kind.RANGE?(preset>=1000?Math.max(.01,3*(preset-1000)/100.0):new double[]{3,1,6}[Math.clamp(preset,0,2)]):3,false,true);
            if(id==null || !id.matches("[a-z0-9_.-]{1,48}") || id.startsWith("root.") || x< -500 || x>1500 || y< -500 || y>1200
                || !(preset>=0 && preset<(kind==Kind.CONSTANT?MAX_CONSTANT:kind.terminal()?(kind==Kind.MOTION?2:1)*MAX_ACTION_TIER:Math.max(1,kind.presets().size())) || !kind.terminal() && !kind.presets().isEmpty() && !kind.discrete() && preset>=1000 && preset<=kind.maximumPreset()))
                throw new IllegalArgumentException("节点数据无效");
        }
        public Node(String id,Kind kind,int x,int y,int preset) {this(id,kind,x,y,preset,null);}
        public Node withRange(RangeSettings value) {return new Node(id,kind,x,y,preset,value);}
        public Node relocated(String nextId,int nextX,int nextY) {return new Node(nextId,kind,nextX,nextY,preset,range);}
        public Node(String id,Kind kind,int x,int y) {this(id,kind,x,y,0);}
        public static Node module(String id,Kind kind,int x,int y) {return new Node(id,kind,x,y);}
        public Node withPreset(int value) {return new Node(id,kind,x,y,value,kind==Kind.RANGE?null:range);}
        public int motionMode() {return kind==Kind.MOTION?preset%2:0;}
        public int actionTier() {
            if(!kind.terminal())return 0;
            int index=kind==Kind.MOTION?preset/2:preset;
            return index==0?DEFAULT_ACTION_TIER:index<DEFAULT_ACTION_TIER?index:index+1;
        }
        public Node withActionTier(int tier) {
            if(!kind.terminal() || tier<1 || tier>MAX_ACTION_TIER)throw new IllegalArgumentException("动作档位无效");
            int index=tier==DEFAULT_ACTION_TIER?0:tier<DEFAULT_ACTION_TIER?tier:tier-1;
            return withPreset(kind==Kind.MOTION?index*2+motionMode():index);
        }
        public Node withMotion(int mode,int tier) {
            if(kind!=Kind.MOTION || mode<0 || mode>1)throw new IllegalArgumentException("运动模式无效");
            return withPreset(mode).withActionTier(tier);
        }
        public double parameterExtraCost() {
            if(kind==Kind.CONSTANT)return preset*.5;
            double steps=kind==Kind.RATIO?Math.max(0,(setting()-1)*5):Math.max(0,actionTier()-DEFAULT_ACTION_TIER);
            double first=kind==Kind.RATIO?.15:PathAbilityConfig.skillTierExtraCost();
            return Math.round(first*(Math.pow(1.6,steps)-1)/.6*100)/100.0;
        }
        public double initialValue() {return kind==Kind.SUPPORT?2:1;}
        public Kind initialTarget() {return kind==Kind.HARM?Kind.OTHER:Kind.SELF;}
        public double actionValue(Double input) {return (input==null?initialValue():input)*setting();}
        public double setting() {
            if(kind==Kind.CONSTANT)return preset+1;
            if(kind==Kind.RANGE)return range.radius();
            if(kind.terminal())return actionTier()/5.0;
            if(kind.discrete())return preset+1;
            if(preset>=1000) {
                double value=withPreset(0).setting()*(preset-1000)/100.0;
                return switch(kind) {
                    case COUNT -> Math.max(1,Math.round(value));case STORE,RANGE,SUPPORT -> Math.max(.01,value);default -> value;
                };
            }
            return switch(kind) {
                case COUNT -> new double[]{3,2,5}[preset];case RATIO -> new double[]{.2,.1,.05,1,1.5,2}[preset];
                case STORE -> new double[]{2,1}[preset];case RANGE -> new double[]{3,1,6}[preset];case SUPPORT -> new double[]{2,5,10}[preset];default -> 0;
            };
        }
        public double cost() {
            double base=defaultCost();
            if(kind==Kind.CONSTANT)return base+parameterExtraCost();
            if(kind.terminal())return Math.round((base*Math.clamp(setting(),.5,1)+parameterExtraCost())*100)/100.0;
            return (kind.presets().isEmpty() || kind.discrete())?base:Math.round((base*Math.max(.5,setting()/(kind==Kind.RANGE?3:withPreset(0).setting()))+parameterExtraCost())*100)/100.0;
        }
        public double cost(PathType path) {return PathNodeAffinities.cost(this,path);}
        public PathNodeAffinities.Status affinity(PathType path) {return PathNodeAffinities.status(this,path);}
        public Set<PathType> affinities() {return PathNodeAffinities.paths(this);}
        public int defaultCost() {
            return switch(kind) {
                case COUNT,SELF,OTHER,DIRECTION,FILTER,SNEAKING,SPRINTING,JUMPING -> 1;case EVENT_VALUE,RATIO,READ,CONSTANT -> 2;case STORE,RANGE -> 3;case HEAL,MOTION,SUPPORT -> 4;case HARM -> 6;
            };
        }
        public static String number(double value) {return java.math.BigDecimal.valueOf(value).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();}
        public String presetLabel() {
            if(kind==Kind.CONSTANT)return number(setting());
            if(kind==Kind.RANGE)return number(range.radius())+"格 · "+(range.eventCenter()?"事件对方中心":"自身中心")+" · "+(range.excludeSelf()?"排除自己":"包含自己");
            if(kind.terminal())return (kind==Kind.MOTION?kind.presets().get(motionMode())+" · ":"")+number(setting()*100)+"% · "+actionTier()+"档";
            if(kind.presets().isEmpty())return "";
            if(preset<1000)return kind.presets().get(preset);
            return switch(kind) {
                case COUNT -> number(setting())+"次";case STORE -> number(setting())+"点";case RANGE -> number(setting())+"格";case SUPPORT -> number(setting())+"秒";default -> number(setting()*100)+"%";
            };
        }
        public String label() {
            if(kind==Kind.READ)return kind.label();
            if(kind==Kind.CONSTANT)return kind.label()+"·"+presetLabel();
            if(kind.discrete())return kind.label()+"·"+presetLabel();
            if(preset==0)return kind.label();
            return switch(kind) {
                case COUNT -> "每"+presetLabel()+"触发";case RATIO -> "取"+presetLabel();case STORE -> "积攒"+presetLabel();default -> kind.label();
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
            boolean value=false,ratio=false,direction=false;Kind target=null;int stores=0;
            for(var node:steps) {
                switch(node.kind()) {
                    case EVENT_VALUE,READ,CONSTANT -> {if(value)throw new IllegalArgumentException("数字不能重复读取");value=true;}
                    case DIRECTION -> direction=true;
                    case RATIO -> {if(!value || ratio)throw new IllegalArgumentException("取比例需要数字且不能重复");ratio=true;}
                    case STORE -> {if(!ratio || ++stores>1)throw new IllegalArgumentException("积蓄前需要效果数字，且不能重复积蓄");}
                    case SELF,OTHER,RANGE -> {if(target!=null)throw new IllegalArgumentException("已经选择生物");target=node.kind();}
                    case FILTER -> {if(target==null)throw new IllegalArgumentException("筛选前先选择生物");}
                    case COUNT,SNEAKING,SPRINTING,JUMPING -> {}
                    case HEAL,HARM,MOTION,SUPPORT -> {
                        if(node.kind()==Kind.MOTION && !direction)throw new IllegalArgumentException("施加运动需要方向");
                        if(node.kind()==Kind.HARM && target==Kind.SELF)throw new IllegalArgumentException("不能伤害自己");
                        value=true;ratio=true;target=null;stores=0;
                    }
                }
            }
        }
    }

    public static final PathAbilityDesign EMPTY=new PathAbilityDesign(Map.of());
    public static final Codec<PathAbilityDesign> CODEC=Codec.unboundedMap(PathType.CODEC,Graph.CODEC).xmap(PathAbilityDesign::new,PathAbilityDesign::paths);
    public static final StreamCodec<ByteBuf,PathAbilityDesign> STREAM_CODEC=ByteBufCodecs.fromCodec(CODEC);
    public PathAbilityDesign {paths=Map.copyOf(paths);}
    public static String rootId(int index) {return "root."+index;}
    public PathAbilityDesign with(PathType path,Graph graph) {var copy=new EnumMap<PathType,Graph>(PathType.class);copy.putAll(paths);copy.put(path,graph);return new PathAbilityDesign(copy);}
}
