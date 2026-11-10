package net.luoshu.srps.neoforge.path.general.ability;

import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 校验当前节点图的访问、拓扑和来源规则，统一提交编辑。
public final class PathAbilityCircuits {
    private PathAbilityCircuits() {}
    public static int capacity(long level,int root) {
        return PathInterfaceGrowth.project(level,0,0,PathAbilityConfig.interfaceCapacityLimit()).capacity(root);
    }
    public static double duplicateMultiplier(PathAbilityDesign.Graph graph,PathAbilityDesign.Node node) {
        if(!node.kind().terminal())return 1;
        int previous=0;
        for(var existing:graph.nodes()) {
            if(existing.id().equals(node.id()))break;
            if(existing.kind()==node.kind())previous++;
        }
        return 1+previous*.5;
    }
    public static double nodeCost(PathAbilityDesign.Graph graph,PathType path,PathAbilityDesign.Node node) {
        return Math.round(node.cost(path)*duplicateMultiplier(graph,node)*100)/100.0;
    }
    public static double descendantsCost(PathAbilityDesign.Graph graph,String from) {
        return descendantsCost(graph,null,from,new HashSet<>());
    }
    public static double descendantsCost(PathAbilityDesign.Graph graph,PathType path,String from) {
        return descendantsCost(graph,path,from,new HashSet<>());
    }
    private static double descendantsCost(PathAbilityDesign.Graph graph,PathType path,String from,Set<String> seen) {
        if(!seen.add(from))throw new IllegalArgumentException("技能图不能包含循环");
        double total=0;
        for(var edge:graph.edges())if(edge.from().equals(from)) {
            var node=graph.nodes().stream().filter(n -> n.id().equals(edge.to())).findFirst().orElseThrow(() -> new IllegalArgumentException("节点不存在"));
            total+=nodeCost(graph,path,node)+descendantsCost(graph,path,node.id(),seen);
        }
        return Math.round(total*100)/100.0;
    }
    public static int rootOf(PathAbilityDesign.Graph graph,String from) {
        var seen=new HashSet<String>();
        while(from!=null && !from.matches("root\\.[0-4]")) {
            if(!seen.add(from))return -1;
            String current=from;from=graph.edges().stream().filter(e -> e.to().equals(current)).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
        }
        return from==null?-1:Integer.parseInt(from.substring(5));
    }
    public static double remaining(Player player,PathType path,String from) {
        var graph=graph(player,path);int root=rootOf(graph,from);
        return root<0?0:Math.round((PathInterfaceGrowth.capacity(player,path,root)-descendantsCost(graph,path,PathAbilityDesign.rootId(root)))*100)/100.0;
    }
    public static boolean overBudget(Player player,PathType path,String id) {
        return rootOf(graph(player,path),id)>=0 && remaining(player,path,id)<0;
    }
    public static boolean wouldOverBudget(Player player,PathType path,String from,PathAbilityDesign.Node target) {
        if(interfaceJudgment(from,target))return descendantsCost(interfaceConditionGraph(graph(player,path),from,target),path,from)>PathInterfaceGrowth.capacity(player,path,Integer.parseInt(from.substring(5)));
        var candidate=append(graph(player,path),from,List.of(target));int root=rootOf(candidate,target.id());
        return root>=0 && descendantsCost(candidate,path,PathAbilityDesign.rootId(root))>PathInterfaceGrowth.capacity(player,path,root);
    }
    public static String budgetDescription(Player player,PathType path,String id) {
        var graph=graph(player,path);int root=rootOf(graph,id);
        return "当前子节点总费用："+PathAbilityDesign.Node.number(descendantsCost(graph,path,id))+(root<0?" · 尚未接入接口":" · 接口"+(root+1)+"已用 "+PathAbilityDesign.Node.number(descendantsCost(graph,path,PathAbilityDesign.rootId(root)))+" / "+PathInterfaceGrowth.capacity(player,path,root)+" · 剩余 "+PathAbilityDesign.Node.number(remaining(player,path,id)));
    }
    public static boolean skillBudgetExhausted(Player player,PathType path,String from) {
        return remaining(player,path,from)<4;
    }
    public static boolean canConnect(Player player,PathType path,String from,PathAbilityDesign.Node target) {
        if(interfaceJudgment(from,target)) {
            int root=Integer.parseInt(from.substring(5));
            if(root>=PathInterfaceGrowth.slotCount(player,path))return false;
            try {
                var rule=PathAbilitySources.rule(player,path,root).withCondition(new PathAbilityRule.Condition(target.kind(),target.preset()));
                validateRules(player,path,interfaceConditionGraph(graph(player,path),from,target),root,rule);return true;
            }
            catch(IllegalArgumentException invalid) {return false;}
        }
        if(!compatible(player,path,from,target))return false;
        if(target.kind().terminal())return true;
        try {return completion(player,path,append(graph(player,path),from,List.of(target)),target.id()).isPresent();}
        catch(IllegalArgumentException exception) {return false;}
    }
    private static boolean compatible(Player player,PathType path,String from,PathAbilityDesign.Node target) {
        if(!PathAbilityDesign.Kind.AVAILABLE.contains(target.kind()))return false;
        if(from==null || from.equals(target.id()))return false;
        try {
            var graph=graph(player,path);var byId=new HashMap<String,PathAbilityDesign.Node>();
            for(var node:graph.nodes())byId.put(node.id(),node);
            var steps=new ArrayList<PathAbilityDesign.Node>();steps.add(target);
            var visited=new HashSet<String>();String current=from;
            while(!current.matches("root\\.[0-4]")) {
                if(!visited.add(current) || current.equals(target.id()))return false;
                var node=byId.get(current);if(node==null)return false;
                steps.addFirst(node);String id=current;
                current=graph.edges().stream().filter(edge -> edge.to().equals(id)).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
                if(current==null)return false;
            }
            int root=Integer.parseInt(current.substring(5));
            if(root>=PathInterfaceGrowth.slotCount(player,path) || steps.size()>8)return false;
            PathAbilityDesign.Graph.validateRoute(steps);
            var rule=PathAbilitySources.rule(player,path,root);

            if(steps.stream().anyMatch(node -> node.kind()==PathAbilityDesign.Kind.EVENT_VALUE)
                && rule.trigger()!=PathAbilityRule.Trigger.HIT && rule.trigger()!=PathAbilityRule.Trigger.HURT)return false;
            var nodes=new ArrayList<>(graph.nodes());nodes.removeIf(node -> node.id().equals(target.id()));nodes.add(target);
            var edges=new ArrayList<>(graph.edges());edges.removeIf(edge -> edge.to().equals(target.id()));edges.add(new PathAbilityDesign.Edge(from,target.id()));
            var candidate=new PathAbilityDesign.Graph(nodes,edges);
            candidate.compile(PathInterfaceGrowth.slotCount(player,path));
            validateRules(player,path,candidate,-1,null);
            validateRulePrefix(candidate,PathAbilityDesign.rootId(root),rule,new HashSet<>());
            return true;
        } catch(IllegalArgumentException exception) {return false;}
    }
    public static PathAbilityDesign.Graph graph(Player player,PathType path) {
        return player.getData(SrpsPathData.ABILITY_DESIGNS).paths().getOrDefault(path,PathAbilityDesign.Graph.EMPTY);
    }
    public static List<PathAbilityDesign.Route> routes(Player player,PathType path) {
        var graph=graph(player,path);
        return player.getData(SrpsPathData.CIRCUIT_STATE).routes(graph,PathInterfaceGrowth.slotCount(player,path));
    }
    public static List<PathAbilityDesign.Route> activeRoutes(Player player,PathType path) {
        var graph=graph(player,path);var enabled=new boolean[5];
        for(int root=0;root<5;root++)enabled[root]=descendantsCost(graph,path,PathAbilityDesign.rootId(root))<=PathInterfaceGrowth.capacity(player,path,root);
        return routes(player,path).stream().filter(route -> route.steps().stream().allMatch(node -> PathAbilityDesign.Kind.AVAILABLE.contains(node.kind())) && enabled[route.root()]).toList();
    }
    public static void validate(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {validate(player,path,graph,-1,null);}
    public static void validate(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph,int overrideRoot,PathAbilityRule overrideRule) {
        validateAccess(player,path,graph);
        validateRules(player,path,graph,overrideRoot,overrideRule);
    }
    private static void validateAccess(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        if(player.getServer()==null || !player.getServer().isSameThread() || !player.isAlive() || player.isSpectator()
            || !PathAbilitySources.supported(path) || !PathData.get(player).selection().unlocked().contains(path) || PathData.getLevel(player,path)<20)
            throw new IllegalArgumentException("当前不能编辑技能图");
        for(var node:graph.nodes())if(!PathAbilityDesign.Kind.AVAILABLE.contains(node.kind()))throw new IllegalArgumentException("节点内容未注册");
    }
    public static void applyPreset(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph,List<PathAbilityRule> rules) {
        if(rules.size()!=5)throw new IllegalArgumentException("预设必须包含五个来源规则");
        validateAccess(player,path,graph);validateRules(player,path,graph,rules::get);
        var sources=player.getData(SrpsPathData.ABILITY_SOURCES);
        player.setData(SrpsPathData.ABILITY_SOURCES,sources.with(path,rules));commit(player,path,graph);
    }
    public static boolean canConfigureRule(Player player,PathType path,int root,PathAbilityRule rule) {
        try {
            var graph=graph(player,path);validateRules(player,path,graph,root,rule);
            validateRulePrefix(graph,PathAbilityDesign.rootId(root),rule,new HashSet<>());return true;
        }
        catch(IllegalArgumentException exception) {return false;}
    }
    private static void validateRulePrefix(PathAbilityDesign.Graph graph,String from,PathAbilityRule rule,Set<String> visited) {
        if(!visited.add(from))throw new IllegalArgumentException("不能连成环");
        for(var edge:graph.edges())if(edge.from().equals(from)) {
            var node=graph.nodes().stream().filter(n -> n.id().equals(edge.to())).findFirst().orElseThrow();

            if(node.kind()==PathAbilityDesign.Kind.EVENT_VALUE && rule.trigger()!=PathAbilityRule.Trigger.HIT && rule.trigger()!=PathAbilityRule.Trigger.HURT)
                throw new IllegalArgumentException("伤害数值需要命中或受伤触发");
            if((node.kind()==PathAbilityDesign.Kind.READ && node.preset()==0
                || node.kind()==PathAbilityDesign.Kind.DIRECTION && node.preset()!=1 && node.preset()!=3 && node.preset()!=4
                || node.kind()==PathAbilityDesign.Kind.FILTER && node.preset()==0) && rule.trigger()!=PathAbilityRule.Trigger.MOVE)
                throw new IllegalArgumentException("此参数需要移动触发");
            if((node.kind()==PathAbilityDesign.Kind.OTHER || node.kind()==PathAbilityDesign.Kind.RANGE && node.range().eventCenter()) && rule.trigger()!=PathAbilityRule.Trigger.HIT && rule.trigger()!=PathAbilityRule.Trigger.HURT)
                throw new IllegalArgumentException("事件对方需要命中或受伤触发");
            validateRulePrefix(graph,node.id(),rule,new HashSet<>(visited));
        }
    }
    private static void validateRules(Player player,PathType path,PathAbilityDesign.Graph graph,int overrideRoot,PathAbilityRule overrideRule) {
        validateRules(player,path,graph,root -> root==overrideRoot?overrideRule:PathAbilitySources.rule(player,path,root));
    }
    private static void validateRules(Player player,PathType path,PathAbilityDesign.Graph graph,java.util.function.IntFunction<PathAbilityRule> rules) {
        for(var node:graph.nodes())net.luoshu.srps.neoforge.initial.SrpsAbilityNodes.adapt(node).validateAvailable(path);
        for(int root=0;root<5;root++)rules.apply(root).validateAvailable(path);
        for(var route:graph.compile(PathInterfaceGrowth.slotCount(player,path))) {
            var rule=rules.apply(route.root());

            if(route.output().kind()==PathAbilityDesign.Kind.HARM && rule.trigger()!=PathAbilityRule.Trigger.HIT && rule.trigger()!=PathAbilityRule.Trigger.HURT && rule.trigger()!=PathAbilityRule.Trigger.MOVE)
                throw new IllegalArgumentException("伤害需要有效触发器");
        }
        for(int root=0;root<PathInterfaceGrowth.slotCount(player,path);root++)
            validateRulePrefix(graph,PathAbilityDesign.rootId(root),rules.apply(root),new HashSet<>());
    }
    public static void save(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        validate(player,path,graph);commit(player,path,graph);
    }
    public static void paste(ServerPlayer player,PathType path,PathAbilityDesign.Graph addition) {
        var before=graph(player,path);
        var ids=addition.nodes().stream().map(PathAbilityDesign.Node::id).collect(java.util.stream.Collectors.toSet());
        if(ids.isEmpty() || before.nodes().stream().anyMatch(n -> ids.contains(n.id())))throw new IllegalArgumentException("节点已存在或剪贴板为空");
        if(addition.edges().stream().anyMatch(e -> !ids.contains(e.from()) || !ids.contains(e.to())))throw new IllegalArgumentException("粘贴只能包含所复制节点之间的连线");
        var nodes=new ArrayList<>(before.nodes());nodes.addAll(addition.nodes());
        var edges=new ArrayList<>(before.edges());edges.addAll(addition.edges());
        save(player,path,new PathAbilityDesign.Graph(nodes,edges));
    }
    public static void commit(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        player.setData(SrpsPathData.ABILITY_DESIGNS,player.getData(SrpsPathData.ABILITY_DESIGNS).with(path,graph));
        PathAbilitySources.clearRuntime(player,path);PathAbilitySources.refresh(player);
    }
    static void restoreLayout(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        validate(player,path,graph);
        player.setData(SrpsPathData.ABILITY_DESIGNS,player.getData(SrpsPathData.ABILITY_DESIGNS).with(path,graph));
    }
    public static void connectConfigured(ServerPlayer player,PathType path,String from,String to,PathAbilityDesign.Node configured) {
        var existing=graph(player,path).nodes().stream().filter(node -> node.id().equals(to)).findFirst().orElseThrow(() -> new IllegalArgumentException("节点不存在"));
        var updated=new PathAbilityDesign.Node(existing.id(),existing.kind(),existing.x(),existing.y(),configured.preset(),configured.range());
        if(interfaceJudgment(from,updated)) {installInterfaceCondition(player,path,from,updated);return;}
        var graph=connected(player,path,from,to);
        var nodes=graph.nodes().stream().map(node -> node.id().equals(to)?new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y(),configured.preset(),configured.range()):node).toList();
        save(player,path,new PathAbilityDesign.Graph(nodes,graph.edges()));
    }
    public static void connect(ServerPlayer player,PathType path,String from,String to) {
        var node=graph(player,path).nodes().stream().filter(n -> n.id().equals(to)).findFirst().orElseThrow(() -> new IllegalArgumentException("节点不存在"));
        connectConfigured(player,path,from,to,node);
    }
    private static PathAbilityDesign.Graph connected(Player player,PathType path,String from,String to) {
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());var edges=new ArrayList<>(before.edges());
        edges.removeIf(edge -> edge.to().equals(to));edges.add(new PathAbilityDesign.Edge(from,to));
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    public static void disconnect(ServerPlayer player,PathType path,String target) {
        var before=graph(player,path);save(player,path,new PathAbilityDesign.Graph(before.nodes(),before.edges().stream().filter(edge -> !edge.to().equals(target)).toList()));
    }
    public static void add(ServerPlayer player,PathType path,PathAbilityDesign.Node node) {
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());nodes.add(node);save(player,path,new PathAbilityDesign.Graph(nodes,before.edges()));
    }
    public static void place(ServerPlayer player,PathType path,String source,PathAbilityDesign.Node node) {
        if(interfaceJudgment(source,node)) {
            if(graph(player,path).nodes().stream().anyMatch(existing -> existing.id().equals(node.id())))throw new IllegalArgumentException("这个节点已经放下了");
            installInterfaceCondition(player,path,source,node);
            return;
        }
        if(!canConnect(player,path,source,node))throw new IllegalArgumentException("这里接不了这个节点，请重新选一个输出口");
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());var edges=new ArrayList<>(before.edges());
        if(nodes.stream().anyMatch(existing -> existing.id().equals(node.id())))throw new IllegalArgumentException("这个节点已经放下了");
        nodes.add(node);edges.removeIf(edge -> edge.to().equals(node.id()));edges.add(new PathAbilityDesign.Edge(source,node.id()));
        save(player,path,new PathAbilityDesign.Graph(nodes,edges));
    }
    public static boolean interfaceJudgment(String source,PathAbilityDesign.Node node) {
        return source!=null && source.matches("root\\.[0-4]") && node.kind().judgment();
    }
    private static PathAbilityDesign.Graph interfaceConditionGraph(PathAbilityDesign.Graph graph,String source,PathAbilityDesign.Node node) {
        var nodes=graph.nodes().stream().filter(existing -> !existing.id().equals(node.id())).toList();
        var edges=graph.edges().stream().filter(edge -> !edge.to().equals(node.id()))
            .map(edge -> edge.from().equals(node.id())?new PathAbilityDesign.Edge(source,edge.to()):edge).toList();
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    private static void installInterfaceCondition(ServerPlayer player,PathType path,String source,PathAbilityDesign.Node node) {
        int root=Integer.parseInt(source.substring(5));
        if(root>=PathInterfaceGrowth.slotCount(player,path))throw new IllegalArgumentException("此接口尚未开放");
        var rules=new ArrayList<>(player.getData(SrpsPathData.ABILITY_SOURCES).rules(path));
        rules.set(root,rules.get(root).withCondition(new PathAbilityRule.Condition(node.kind(),node.preset())));
        applyPreset(player,path,interfaceConditionGraph(graph(player,path),source,node),rules);
    }
    public static void remove(ServerPlayer player,PathType path,String id) {
        var before=graph(player,path);save(player,path,new PathAbilityDesign.Graph(before.nodes().stream().filter(node -> !node.id().equals(id)).toList(),
            before.edges().stream().filter(edge -> !edge.from().equals(id) && !edge.to().equals(id)).toList()));
    }
    public static void move(ServerPlayer player,PathType path,String id,int x,int y) {
        var before=graph(player,path);var nodes=before.nodes().stream().map(node -> node.id().equals(id)
            ?node.relocated(node.id(),x,y):node).toList();
        var graph=new PathAbilityDesign.Graph(nodes,before.edges());validate(player,path,graph);
        player.setData(SrpsPathData.ABILITY_DESIGNS,player.getData(SrpsPathData.ABILITY_DESIGNS).with(path,graph));
    }
    public static void editSelection(ServerPlayer player,PathType path,Set<String> ids,int dx,int dy,boolean remove) {
        var before=graph(player,path);
        var known=before.nodes().stream().map(PathAbilityDesign.Node::id).collect(java.util.stream.Collectors.toSet());
        if(ids.isEmpty() || !known.containsAll(ids))throw new IllegalArgumentException("所选节点已变化，请重新框选");
        var nodes=before.nodes().stream().filter(n -> !remove || !ids.contains(n.id())).map(n -> !remove && ids.contains(n.id())
            ?n.relocated(n.id(),Math.addExact(n.x(),dx),Math.addExact(n.y(),dy)):n).toList();
        var edges=remove?before.edges().stream().filter(e -> !ids.contains(e.from()) && !ids.contains(e.to())).toList():before.edges();
        var graph=new PathAbilityDesign.Graph(nodes,edges);validate(player,path,graph);
        if(remove)commit(player,path,graph);
        else player.setData(SrpsPathData.ABILITY_DESIGNS,player.getData(SrpsPathData.ABILITY_DESIGNS).with(path,graph));
    }
    private static PathAbilityDesign.Graph append(PathAbilityDesign.Graph graph,String from,List<PathAbilityDesign.Node> additions) {
        var nodes=new ArrayList<>(graph.nodes());var edges=new ArrayList<>(graph.edges());String previous=from;
        for(var node:additions) {
            int index=-1;for(int i=0;i<nodes.size();i++)if(nodes.get(i).id().equals(node.id())) {index=i;break;}
            if(index<0)nodes.add(node);else nodes.set(index,node);
            edges.removeIf(e -> e.to().equals(node.id()));edges.add(new PathAbilityDesign.Edge(previous,node.id()));previous=node.id();
        }
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    public static Optional<List<PathAbilityDesign.Node>> completion(Player player,PathType path,String from) {return completion(player,path,graph(player,path),from);}
    private static Optional<List<PathAbilityDesign.Node>> completion(Player player,PathType path,PathAbilityDesign.Graph graph,String from) {
        if(from==null)return Optional.empty();int slots=PathInterfaceGrowth.slotCount(player,path);
        try {
            var routes=graph.compile(slots);
            if(routes.stream().anyMatch(r -> from.equals(PathAbilityDesign.rootId(r.root())) || r.steps().stream().anyMatch(n -> n.id().equals(from))))return Optional.of(List.of());
        }catch(IllegalArgumentException exception) {return Optional.empty();}
        var outputs=new ArrayList<PathAbilityDesign.Node>();
        for(var kind:PathAbilityDesign.Kind.AVAILABLE.stream().filter(PathAbilityDesign.Kind::terminal).toList())
            if(PathAbilityDesign.Kind.AVAILABLE.contains(kind))outputs.add(PathAbilityDesign.Node.module(freeId(graph,"finish."+kind.getSerializedName()),kind,0,0));
        var self=PathAbilityDesign.Kind.SELF;var ratio=PathAbilityDesign.Kind.RATIO;
        var value=PathAbilityDesign.Kind.EVENT_VALUE;var other=PathAbilityDesign.Kind.OTHER;
        List<List<PathAbilityDesign.Kind>> prefixes=List.of(List.of(),List.of(self),List.of(other),List.of(ratio),
            List.of(ratio,self),List.of(ratio,other),List.of(self,ratio),
            List.of(value,ratio,self),List.of(value,ratio,other),List.of(PathAbilityDesign.Kind.READ,ratio,self),
            List.of(PathAbilityDesign.Kind.READ,ratio,PathAbilityDesign.Kind.DIRECTION,self),List.of(PathAbilityDesign.Kind.DIRECTION,self));
        for(var prefix:prefixes)for(var output:outputs) {
            if(!PathAbilityDesign.Kind.AVAILABLE.containsAll(prefix))continue;
            var additions=new ArrayList<PathAbilityDesign.Node>();int x=230,y=170;
            var origin=graph.nodes().stream().filter(n -> n.id().equals(from)).findFirst().orElse(null);
            if(origin!=null) {x=Math.min(1200,origin.x()+96);y=origin.y();}
            for(int attempt=0;attempt<12 && overlaps(graph,x,y,prefix.size()+1);attempt++)y=y+90>1100?-400:y+90;
            for(int i=0;i<prefix.size();i++)additions.add(PathAbilityDesign.Node.module(freeId(graph,"finish."+prefix.get(i).getSerializedName()+"."+i),prefix.get(i),Math.min(1500,x+i*90),y));
            additions.add(new PathAbilityDesign.Node(output.id(),output.kind(),Math.min(1500,x+prefix.size()*90),y));
            try {
                var candidate=append(graph,from,additions);var compiled=candidate.compile(slots);
                validateRules(player,path,candidate,-1,null);
                if(compiled.stream().anyMatch(r -> r.output().id().equals(output.id())))return Optional.of(List.copyOf(additions));
            }catch(IllegalArgumentException exception) {}
        }
        return Optional.empty();
    }
    private static String freeId(PathAbilityDesign.Graph graph,String prefix) {
        var ids=new HashSet<String>();for(var node:graph.nodes())ids.add(node.id());String id=prefix;int suffix=0;
        while(ids.contains(id))id=prefix+"."+(++suffix);return id;
    }
    private static boolean overlaps(PathAbilityDesign.Graph graph,int x,int y,int length) {
        for(var node:graph.nodes()) {
            int width=78;
            if(node.x()+width+12>x && node.x()<x+length*90+220 && node.y()+78>y && node.y()<y+78)return true;
        }
        return false;
    }
    public static void finish(ServerPlayer player,PathType path,String from,PathAbilityDesign.Graph expected) {
        finish(player,path,from,expected,null);
    }
    public static String completionSignature(List<PathAbilityDesign.Node> nodes) {
        return String.join(";",nodes.stream().map(n -> n.kind().getSerializedName()+":"+n.preset()).toList());
    }
    public static void finish(ServerPlayer player,PathType path,String from,PathAbilityDesign.Graph expected,String signature) {
        var before=graph(player,path);if(!before.equals(expected))throw new IllegalArgumentException("技能图已改变，请重新预览");
        var additions=completion(player,path,from).filter(nodes -> !nodes.isEmpty()).orElseThrow(() -> new IllegalArgumentException("没有可补齐的路线，可能已接好或节点数量已满"));
        if(signature!=null && !signature.equals(completionSignature(additions)))throw new IllegalArgumentException("可用档位已改变，请重新预览");
        save(player,path,append(before,from,additions));
    }
    public static void configurePreset(ServerPlayer player,PathType path,String id,PathAbilityDesign.Node configured) {
        var before=graph(player,path);var node=before.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow(() -> new IllegalArgumentException("节点已删除"));
        if(!node.kind().configurable())throw new IllegalArgumentException("这个节点没有可调参数");
        var changed=new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y(),configured.preset(),configured.range());if(changed.equals(node))return;
        save(player,path,new PathAbilityDesign.Graph(before.nodes().stream().map(n -> n.id().equals(id)?changed:n).toList(),before.edges()));
    }
    public static String unavailable(Player player,PathType path,String from,PathAbilityDesign.Node node) {
        if(from==null)return "先选一个输出圆点";
        if(interfaceJudgment(from,node) && PathAbilitySources.rule(player,path,Integer.parseInt(from.substring(5))).trigger()==PathAbilityRule.Trigger.NONE)
            return "请先选择触发器";
        try {
            if(interfaceJudgment(from,node)) {
                int root=Integer.parseInt(from.substring(5));
                if(root>=PathInterfaceGrowth.slotCount(player,path))return "此接口尚未开放";
                var rule=PathAbilitySources.rule(player,path,root).withCondition(new PathAbilityRule.Condition(node.kind(),node.preset()));
                validateRules(player,path,interfaceConditionGraph(graph(player,path),from,node),root,rule);
                return "";
            }
            var graph=graph(player,path);var steps=new ArrayList<PathAbilityDesign.Node>();steps.add(node);String current=from;var visited=new HashSet<String>();
            while(!current.matches("root\\.[0-4]")) {
                if(!visited.add(current) || current.equals(node.id()))return "不能连成环";
                String id=current;var parent=graph.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow();
                steps.addFirst(parent);
                current=graph.edges().stream().filter(e -> e.to().equals(id)).map(PathAbilityDesign.Edge::from).findFirst().orElseThrow();
            }
            if(steps.size()>8)return "每条连线最多8个节点";
            PathAbilityDesign.Graph.validateRoute(steps);
            var candidate=append(graph,from,List.of(node));candidate.compile(PathInterfaceGrowth.slotCount(player,path));validateRules(player,path,candidate,-1,null);
        }catch(IllegalArgumentException exception) {return exception.getMessage();}
        catch(NoSuchElementException exception) {return "这条线尚未接到来源";}
        return "节点数量或参数不满足，无法完成有效路线";
    }
}
