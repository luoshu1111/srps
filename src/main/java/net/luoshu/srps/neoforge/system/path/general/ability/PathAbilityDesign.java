package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.*;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.minecraft.network.codec.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import com.mojang.datafixers.util.Pair;
import java.math.*;
import net.luoshu.srps.neoforge.system.path.content.CrystalShapeMigration;

public record PathAbilityDesign(Map<PathType,Graph> paths) {
    public static final class Kind implements StringRepresentable {
        private static final ContentRegistry<Kind> REGISTRY=new ContentRegistry<>(Kind::getSerializedName);
        private static final PathNodeRegistry TYPES=new PathNodeRegistry();
        public static final Codec<Kind> CODEC=REGISTRY.codec();
        public static final Codec<PathNodeType.Instance<?>> INSTANCE_CODEC=TYPES.codec();
        private final PathGraphNode<?> definition;
        private final String id;
        private Kind(String id,PathGraphNode<?> definition) {this.id=id;this.definition=definition;}
        public static Kind register(PathGraphNode<?> definition) {
            var id=definition.type().id();
            return register(id.getNamespace().equals("srps")?id.getPath():id.toString(),definition);
        }
        public static synchronized Kind register(String id,PathGraphNode<?> definition) {
            var kind=new Kind(id,Objects.requireNonNull(definition));
            var type=definition.type();
            REGISTRY.checkRegistration(kind);
            TYPES.checkRegistration(type);
            REGISTRY.register(kind);
            TYPES.register(type);
            return kind;
        }
        public static synchronized void freeze() {
            REGISTRY.freeze();
            TYPES.freeze();
        }
        public static PathNodeType<?> typeById(ResourceLocation id) {return TYPES.require(id);}
        public static List<PathNodeType<?>> nodeTypes() {return TYPES.types();}
        public PathGraphNode<?> definition() {return definition;}
        @Override public String getSerializedName() {return id;}
        public String elementId() {return ContentRegistry.elementId(id);}
        public String label() {return definition.label();}
        public boolean terminal() {return definition.terminal();}
        public boolean configurable() {return definition.configurable();}
        public boolean judgment() {return definition.judgment();}
        public boolean discrete() {return definition.discrete();}
        public int maximumPreset() {return definition.maximumPreset();}
        public List<String> presets() {return definition.presets();}
        public static List<Kind> availableTypes() {return REGISTRY.values();}
        public static Kind[] values() {return availableTypes().toArray(Kind[]::new);}
        public static Kind valueOf(String name) {return REGISTRY.require(name.toLowerCase(Locale.ROOT));}
        private MapCodec<Node> nodeCodec() {
            return RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Node::id),
                Codec.intRange(-500,1500).fieldOf("x").forGetter(Node::x),Codec.intRange(-500,1200).fieldOf("y").forGetter(Node::y),
                definition.parametersCodec().forGetter(n -> configuration(n))
            ).apply(i,(id,x,y,configuration) -> new Node(id,this,x,y,configuration)));
        }
        @SuppressWarnings("unchecked")
        private <P> PathNodeType.Instance<P> configuration(Node node) {return (PathNodeType.Instance<P>)node.configuration();}
    }

    public record RangeSettings(double radius,boolean eventCenter,boolean excludeSelf) {
        public static final double MAX_RADIUS=8;
        public static final Codec<RangeSettings> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("radius").forGetter(RangeSettings::radius),
            Codec.BOOL.fieldOf("event_center").forGetter(RangeSettings::eventCenter),
            Codec.BOOL.fieldOf("exclude_self").forGetter(RangeSettings::excludeSelf)
        ).apply(i,RangeSettings::new));
        public RangeSettings {
            if(!Double.isFinite(radius) || radius<=0)throw Texts.error("srps.path_ability_design.text_12");
            radius=Math.min(radius,MAX_RADIUS);
        }
    }
    public record Node(String id,Kind kind,int x,int y,PathNodeType.Instance<?> configuration) {
        public static final int MAX_ACTION_TIER=10,DEFAULT_ACTION_TIER=5,MAX_CONSTANT=5;
        private static final Codec<Node> FIELDS=Kind.CODEC.dispatch("kind",Node::kind,Kind::nodeCodec);
        public static final Codec<Node> CODEC=new Codec<>() {
            @Override public <T> DataResult<Pair<Node,T>> decode(DynamicOps<T> ops,T input) {
                var saved=new Dynamic<>(ops,input);
                if(saved.get("kind").asString("").equals("filter") && saved.get("preset").asInt(-1)==0)
                    saved=saved.set("kind",saved.createString("collision")).set("limit",saved.createInt(1));
                return FIELDS.decode(ops,saved.getValue());
            }
            @Override public <T> DataResult<T> encode(Node node,DynamicOps<T> ops,T prefix) {
                return FIELDS.encode(node,ops,prefix);
            }
        };
        public Node {
            Objects.requireNonNull(kind);Objects.requireNonNull(configuration);
            if(configuration.type()!=kind.definition().type() || id==null || !id.matches("[a-z0-9_.-]{1,48}") || id.startsWith("root.") || x< -500 || x>1500 || y< -500 || y>1200)
                throw Texts.error("srps.path_ability_design.text_11");
        }
        public Node(String id,Kind kind,int x,int y) {this(id,kind,x,y,kind.definition().defaults());}
        public Node(String id,Kind kind,int x,int y,int preset) {this(id,kind,x,y,preset,null);}
        public Node(String id,Kind kind,int x,int y,int preset,RangeSettings range) {this(id,kind,x,y,kind.definition().numericConfiguration(preset,range));}
        public static Node module(String id,Kind kind,int x,int y) {return new Node(id,kind,x,y);}
        public Node relocated(String nextId,int nextX,int nextY) {return new Node(nextId,kind,nextX,nextY,configuration);}
        public Node withPreset(int value) {return kind.definition().withPreset(this,value);}
        public Node withRange(RangeSettings range) {return new Node(id,kind,x,y,preset(),range);}
        public int preset() {return kind.definition().preset(this);}
        public RangeSettings range() {return kind.definition().range(this);}
        public int actionTier() {return kind.definition().actionTier(this);}
        public Node withActionTier(int tier) {return kind.definition().withActionTier(this,tier);}
        public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityExecution.Frame input) {return kind.definition().execute(context,this,input);}
        public double parameterExtraCost() {return kind.definition().parameterExtraCost(this);}
        public double initialValue() {return kind.definition().initialValue();}
        public Kind initialTarget() {return kind.definition().initialTarget();}
        public double actionValue(Double input) {return (input==null?initialValue():input)*setting();}
        public double setting() {return kind.definition().setting(this);}
        public double cost() {return kind.definition().cost(this);}
        public double cost(PathType path) {return PathNodeAffinities.cost(this,path);}
        public PathNodeAffinities.Status affinity(PathType path) {return PathNodeAffinities.status(this,path);}
        public Set<PathType> affinities() {return PathNodeAffinities.paths(this);}
        public int defaultCost() {return kind.definition().defaultCost();}
        public static String number(double value) {return BigDecimal.valueOf(value).setScale(2,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();}
        public String presetLabel() {return kind.definition().presetLabel(this);}
        public String label() {return kind.definition().label(this);}
    }

    public record Edge(String from,String to) {
        public static final Codec<Edge> CODEC=RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("from").forGetter(Edge::from),Codec.STRING.fieldOf("to").forGetter(Edge::to)).apply(i,Edge::new));
        public Edge {if(from==null || to==null || from.length()>48 || to.length()>48)throw Texts.error("srps.path_ability_design.text_10");}
    }
    public record Route(int root,List<Node> steps) {
        public Route {steps=List.copyOf(steps);}
        public Node output() {return steps.getLast();}
    }
    public record Graph(List<Node> nodes,List<Edge> edges) {
        public static final Graph EMPTY=new Graph(List.of(),List.of());
        private static final Codec<Graph> FIELDS=RecordCodecBuilder.create(i -> i.group(Node.CODEC.sizeLimitedListOf(PathAbilityConfig.MAX_NODE_LIMIT).fieldOf("nodes").forGetter(Graph::nodes),
            Edge.CODEC.sizeLimitedListOf(PathAbilityConfig.MAX_EDGE_LIMIT).fieldOf("edges").forGetter(Graph::edges)).apply(i,Graph::new));
        public static final Codec<Graph> CODEC=new Codec<>() {
            @Override public <T> DataResult<Pair<Graph,T>> decode(DynamicOps<T> ops,T input) {
                return FIELDS.decode(ops,CrystalShapeMigration.inline(new Dynamic<>(ops,input)).getValue());
            }
            @Override public <T> DataResult<T> encode(Graph graph,DynamicOps<T> ops,T prefix) {
                return FIELDS.encode(graph,ops,prefix);
            }
        };
        public Graph {
            nodes=List.copyOf(nodes);edges=List.copyOf(edges);
            if(nodes.size()>PathAbilityConfig.MAX_NODE_LIMIT || edges.size()>PathAbilityConfig.MAX_EDGE_LIMIT)
                throw Texts.error("srps.path_ability_design.text_9");
            if(nodes.stream().map(Node::id).distinct().count()!=nodes.size() || new HashSet<>(edges).size()!=edges.size())
                throw Texts.error("srps.path_ability_design.text_8");
        }
        public void validateSize(Graph previous,int nodeLimit,int edgeLimit) {
            if(nodes.size()>Math.max(nodeLimit,previous.nodes().size()))throw Texts.error("srps.path_ability_design.text_7", nodeLimit);
            if(edges.size()>Math.max(edgeLimit,previous.edges().size()))throw Texts.error("srps.path_ability_design.text_6", edgeLimit);
        }
        public Graph withoutConnections(String port,boolean output) {
            return new Graph(nodes,edges.stream().filter(edge -> !(output?edge.from():edge.to()).equals(port)).toList());
        }
        public Graph withoutConnection(Edge edge) {
            if(!edges.contains(edge))throw Texts.error("srps.path_ability_design.text_5");
            return new Graph(nodes,edges.stream().filter(current -> !current.equals(edge)).toList());
        }
        public List<Route> compile(int slots) {
            var byId=new HashMap<String,Node>();for(var node:nodes)byId.put(node.id(),node);
            var next=new HashMap<String,List<String>>();var incoming=new HashSet<String>();
            for(var edge:edges) {
                boolean root=edge.from().matches("root\\.[0-4]");
                if(!byId.containsKey(edge.to()) || !root && !byId.containsKey(edge.from()))throw Texts.error("srps.path_ability_design.text_4");
                if(root && Integer.parseInt(edge.from().substring(5))>=slots)throw Texts.error("srps.path_ability_design.text_3");
                if(!incoming.add(edge.to()))throw Texts.error("srps.path_ability_design.text_2");
                var outputs=next.computeIfAbsent(edge.from(),key -> new ArrayList<>());outputs.add(edge.to());
                if(outputs.size()>2)throw Texts.error("srps.path_ability_design.text_1");
            }
            for(String id:byId.keySet())visit(id,next,new HashSet<>(),new HashSet<>());
            var result=new ArrayList<Route>();
            for(int root=0;root<slots;root++)walk(root,rootId(root),next,byId,new ArrayList<>(),result);
            return List.copyOf(result);
        }
        private static void visit(String id,Map<String,List<String>> next,Set<String> visiting,Set<String> done) {
            if(done.contains(id))return;
            if(!visiting.add(id))throw Texts.error("srps.path_ability_circuits.text_24");
            for(String child:next.getOrDefault(id,List.of()))visit(child,next,visiting,done);
            visiting.remove(id);done.add(id);
        }
        private static void walk(int root,String id,Map<String,List<String>> next,Map<String,Node> nodes,List<Node> chain,List<Route> result) {
            for(String child:next.getOrDefault(id,List.of())) {
                var copy=new ArrayList<>(chain);var node=nodes.get(child);copy.add(node);
                if(node.kind().terminal()) {validateRoute(copy);result.add(new Route(root,copy));}
                walk(root,child,next,nodes,copy,result);
            }
        }
        public static void validateRoute(List<Node> steps) {
            var flow=PathNodeFlow.unknownSource();
            for(var node:steps)flow.advance(node);
        }
    }

    public static final PathAbilityDesign EMPTY=new PathAbilityDesign(Map.of());
    public static final Codec<PathAbilityDesign> CODEC=Codec.unboundedMap(PathType.CODEC,Graph.CODEC).xmap(PathAbilityDesign::new,PathAbilityDesign::paths);
    public static final StreamCodec<ByteBuf,PathAbilityDesign> STREAM_CODEC=ByteBufCodecs.fromCodec(CODEC);
    public PathAbilityDesign {paths=Map.copyOf(paths);}
    public static String rootId(int index) {return "root."+index;}
    public PathAbilityDesign with(PathType path,Graph graph) {var copy=new LinkedHashMap<PathType,Graph>();copy.putAll(paths);copy.put(path,graph);return new PathAbilityDesign(copy);}
}
