package net.luoshu.srps.neoforge.path.general.talent;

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
        HEAL("heal","治疗"), HARM("harm","伤害"), REPAIR("repair","修复"), AFFIX("affix","词条效果");
        private final String id,label;
        Kind(String id,String label) {this.id=id;this.label=label;}
        public String getSerializedName() {return id;}
        public String label() {return label;}
        public boolean terminal() {return this==HEAL || this==HARM || this==REPAIR || this==AFFIX;}
        public static final Codec<Kind> CODEC=StringRepresentable.fromEnum(Kind::values);
    }
    public record Node(String id,Kind kind,AffixType affix,int tier,PathAbilityRule.Modifier condition,int x,int y) {
        public static final Codec<Node> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(Node::id),Kind.CODEC.fieldOf("kind").forGetter(Node::kind),
            AffixType.CODEC.optionalFieldOf("affix",AffixType.SPEED).forGetter(Node::affix),Codec.intRange(0,9).optionalFieldOf("tier",0).forGetter(Node::tier),
            PathAbilityRule.Modifier.CODEC.optionalFieldOf("condition",PathAbilityRule.Modifier.LOW_HEALTH).forGetter(Node::condition),
            Codec.intRange(-500,1500).optionalFieldOf("x",240).forGetter(Node::x),Codec.intRange(-500,1200).optionalFieldOf("y",260).forGetter(Node::y)
        ).apply(i,Node::new));
        public Node {
            Objects.requireNonNull(kind);Objects.requireNonNull(affix);Objects.requireNonNull(condition);
            if(id==null || !id.matches("[a-z0-9_.-]{1,48}") || id.startsWith("root.") || tier<0 || tier>9 || x< -500 || x>1500 || y< -500 || y>1200)
                throw new IllegalArgumentException("节点数据无效");
        }
        public static Node module(String id,Kind kind,int x,int y) {return new Node(id,kind,AffixType.SPEED,0,PathAbilityRule.Modifier.LOW_HEALTH,x,y);}
        public static Node effect(AffixType affix,int tier) {return new Node(effectId(affix),Kind.AFFIX,affix,tier,PathAbilityRule.Modifier.LOW_HEALTH,0,0);}
        public Node withTier(int value) {return new Node(id,kind,affix,value,condition,x,y);}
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
                if(!root && byId.get(edge.from()).kind().terminal())throw new IllegalArgumentException("效果节点不能作为输出端口");
                if(!incoming.add(edge.to()))throw new IllegalArgumentException("同一输入端口只接受一条线");
                var outputs=next.computeIfAbsent(edge.from(),key -> new ArrayList<>());outputs.add(edge.to());
                if(outputs.size()>2)throw new IllegalArgumentException("每个输出端口最多分为两路");
            }
            for(String id:byId.keySet())visit(id,next,new HashSet<>(),new HashSet<>());
            var result=new ArrayList<Route>();
            for(int root=0;root<slots;root++)walk(root,rootId(root),next,byId,new ArrayList<>(),result);
            if(result.size()>slots)throw new IllegalArgumentException("已连接效果数超过开放接口预算："+slots);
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
                else walk(root,child,next,nodes,copy,result);
            }
        }
        public static void validateRoute(List<Node> steps) {
            boolean value=false,ratio=false,target=false;int stores=0;var conditions=new HashSet<PathAbilityRule.Modifier>();
            for(var node:steps) {
                switch(node.kind()) {
                    case EVENT_VALUE -> {if(value)throw new IllegalArgumentException("事件数值不能重复读取");value=true;}
                    case RATIO -> {if(!value || ratio)throw new IllegalArgumentException("比例节点需要事件数值且不能重复");ratio=true;}
                    case STORE -> {if(!ratio || ++stores>1)throw new IllegalArgumentException("积蓄前需要比例节点，且不能重复积蓄");}
                    case SELF,OTHER,ALLY,ENEMIES -> {if(target)throw new IllegalArgumentException("一路只能选择一次目标");target=true;}
                    case CONDITION -> conditions.add(node.condition());
                    case COUNT,CHANCE -> {}
                    case HEAL,HARM,REPAIR -> {if(!ratio || !target)throw new IllegalArgumentException("即时效果需要数值→比例和目标节点");}
                    case AFFIX -> {if(value || target)throw new IllegalArgumentException("属性词条接受条件/触发信号；数值链请连接治疗、伤害或修复节点");}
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
