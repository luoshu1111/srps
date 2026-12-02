package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.registry.*;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import com.mojang.serialization.JsonOps;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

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
        return nodeCost(graph,path,node,20);
    }
    public static double nodeCost(PathAbilityDesign.Graph graph,PathType path,PathAbilityDesign.Node node,long level) {
        return nodeCost(graph,node,new PathNodePricing(path,level,false));
    }
    public static double nodeCost(PathAbilityDesign.Graph graph,PathAbilityDesign.Node node,PathNodePricing pricing) {
        var priced=pricing.nodeForCost(node);
        double fee=PathNodeAffinities.configuredCost(priced,pricing.path())+priced.kind().definition().graphExtraCost(graph,priced,pricing);
        return Math.round(fee*duplicateMultiplier(graph,node)*100)/100.0;
    }
    public static double descendantsCost(PathAbilityDesign.Graph graph,String from) {
        return descendantsCost(graph,null,from,20);
    }
    public static double descendantsCost(PathAbilityDesign.Graph graph,PathType path,String from) {
        return descendantsCost(graph,path,from,20);
    }
    public static double descendantsCost(PathAbilityDesign.Graph graph,PathType path,String from,long level) {
        return descendantsCost(graph,from,new PathNodePricing(path,level,false));
    }
    public static double descendantsCost(PathAbilityDesign.Graph graph,String from,PathNodePricing pricing) {
        return descendantsCost(graph,from,pricing,new HashSet<>());
    }
    private static double descendantsCost(PathAbilityDesign.Graph graph,String from,PathNodePricing pricing,Set<String> seen) {
        if(!seen.add(from))throw Texts.error("srps.path_ability_circuits.text_24");
        double total=0;
        for(var edge:graph.edges())if(edge.from().equals(from)) {
            var node=graph.nodes().stream().filter(n -> n.id().equals(edge.to())).findFirst().orElseThrow(() -> Texts.error("srps.path_ability_circuits.text_15"));
            total+=nodeCost(graph,node,pricing)+descendantsCost(graph,node.id(),pricing,seen);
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
        var pricing=PathNodePricing.forPlayer(player,path);
        var graph=graph(player,path);int root=rootOf(graph,from);
        return root<0?0:Math.round((PathInterfaceGrowth.capacity(player,path,root)-descendantsCost(graph,PathAbilityDesign.rootId(root),pricing))*100)/100.0;
    }
    public static boolean overBudget(Player player,PathType path,String id) {
        return rootOf(graph(player,path),id)>=0 && remaining(player,path,id)<0;
    }
    public static boolean wouldOverBudget(Player player,PathType path,String from,PathAbilityDesign.Node target) {
        var pricing=PathNodePricing.forPlayer(player,path);
        if(interfaceJudgment(from,target))return descendantsCost(interfaceConditionGraph(graph(player,path),from,target),from,pricing)>PathInterfaceGrowth.capacity(player,path,Integer.parseInt(from.substring(5)));
        var candidate=append(graph(player,path),from,List.of(target));int root=rootOf(candidate,target.id());
        return root>=0 && descendantsCost(candidate,PathAbilityDesign.rootId(root),pricing)>PathInterfaceGrowth.capacity(player,path,root);
    }
    public static String budgetDescription(Player player,PathType path,String id) {
        var pricing=PathNodePricing.forPlayer(player,path);
        var graph=graph(player,path);int root=rootOf(graph,id);
        return Texts.format("srps.path_ability_circuits.text_23", PathAbilityDesign.Node.number(descendantsCost(graph,id,pricing)), (root<0?"srps.path_ability_circuits.text_22":Texts.format("srps.path_ability_circuits.text_21", (root+1), PathAbilityDesign.Node.number(descendantsCost(graph,PathAbilityDesign.rootId(root),pricing)), PathInterfaceGrowth.capacity(player,path,root), PathAbilityDesign.Node.number(remaining(player,path,id)))));
    }
    public static boolean skillBudgetExhausted(Player player,PathType path,String from) {
        return remaining(player,path,from)<4;
    }
    public static boolean canConnect(Player player,PathType path,String from,PathAbilityDesign.Node target) {
        if(interfaceJudgment(from,target)) {
            int root=Integer.parseInt(from.substring(5));
            if(root>=PathInterfaceGrowth.slotCount(player,path))return false;
            try {
                var rule=PathAbilitySources.rule(player,path,root).withCondition(new PathAbilityRule.Condition(target));
                validateRules(player,path,interfaceConditionGraph(graph(player,path),from,target),root,rule);return true;
            }
            catch(IllegalArgumentException invalid) {return false;}
        }
        return compatible(player,path,from,target);
    }
    private static boolean compatible(Player player,PathType path,String from,PathAbilityDesign.Node target) {
        if(!PathAbilityDesign.Kind.availableTypes().contains(target.kind()) || !PathNodeUnlocks.available(player,target))return false;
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
            if(root>=PathInterfaceGrowth.slotCount(player,path))return false;
            PathAbilityDesign.Graph.validateRoute(steps);
            var rule=PathAbilitySources.rule(player,path,root);

            var nodes=new ArrayList<>(graph.nodes());nodes.removeIf(node -> node.id().equals(target.id()));nodes.add(target);
            var edges=new ArrayList<>(graph.edges());edges.removeIf(edge -> edge.to().equals(target.id()));edges.add(new PathAbilityDesign.Edge(from,target.id()));
            var candidate=new PathAbilityDesign.Graph(nodes,edges);
            candidate.compile(PathInterfaceGrowth.slotCount(player,path));
            validateRules(player,path,candidate,-1,null);
            validateRulePrefix(candidate,PathAbilityDesign.rootId(root),rule,new HashSet<>(),new PathNodeFlow(rule.trigger(),path));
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
        var pricing=PathNodePricing.forPlayer(player,path);
        var graph=graph(player,path);var enabled=new boolean[5];
        for(int root=0;root<5;root++)enabled[root]=descendantsCost(graph,PathAbilityDesign.rootId(root),pricing)<=PathInterfaceGrowth.capacity(player,path,root);
        return routes(player,path).stream().filter(route -> route.steps().stream().allMatch(node -> PathAbilityDesign.Kind.availableTypes().contains(node.kind()) && PathNodeUnlocks.available(player,node)) && PathAbilitySources.rule(player,path,route.root()).modifiers().stream().allMatch(condition -> PathNodeUnlocks.available(player,condition.node())) && enabled[route.root()]).toList();
    }
    public static void validate(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {validate(player,path,graph,-1,null);}
    public static void validate(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph,int overrideRoot,PathAbilityRule overrideRule) {
        validateAccess(player,path,graph);
        validateRules(player,path,graph,overrideRoot,overrideRule);
    }
    static void validateEditorAccess(ServerPlayer player,PathType path) {
        if(player.getServer()==null || !player.getServer().isSameThread() || !player.isAlive() || player.isSpectator()
            || !PathAbilitySources.supported(path) || !PathData.get(player).selection().unlocked().contains(path) || PathData.getLevel(player,path)<20)
            throw Texts.error("srps.path_ability_circuits.text_20");
    }
    private static void validateAccess(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        validateEditorAccess(player,path);
        for(var node:graph.nodes())if(!PathAbilityDesign.Kind.availableTypes().contains(node.kind()))throw Texts.error("srps.path_ability_circuits.text_19");
    }
    public static void applyPreset(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph,List<PathAbilityRule> rules) {
        if(rules.size()!=5)throw Texts.error("srps.path_ability_circuits.text_18");
        validateAccess(player,path,graph);validateRules(player,path,graph,rules::get);
        var sources=player.getData(SrpsPathData.ABILITY_SOURCES);
        player.setData(SrpsPathData.ABILITY_SOURCES,sources.with(path,rules));commit(player,path,graph);
    }
    public static boolean canConfigureRule(Player player,PathType path,int root,PathAbilityRule rule) {
        try {
            var graph=graph(player,path);validateRules(player,path,graph,root,rule);
            validateRulePrefix(graph,PathAbilityDesign.rootId(root),rule,new HashSet<>(),new PathNodeFlow(rule.trigger(),path));return true;
        }
        catch(IllegalArgumentException exception) {return false;}
    }
    static void validateRulePrefix(PathAbilityDesign.Graph graph,String from,PathAbilityRule rule,Set<String> visited,PathNodeFlow flow) {
        if(!visited.add(from))throw Texts.error("srps.path_ability_circuits.text_3");
        for(var edge:graph.edges())if(edge.from().equals(from)) {
            var node=graph.nodes().stream().filter(n -> n.id().equals(edge.to())).findFirst().orElseThrow();
            var next=flow.copy();node.kind().definition().validateParameters(node,next.parameters);
            if(rule.trigger()!=SrpsTriggers.NONE)node.kind().definition().validateOrigin(rule.trigger());
            node.kind().definition().validateSource(node,next,rule.trigger());next.advance(node);
            validateRulePrefix(graph,node.id(),rule,new HashSet<>(visited),next);
        }
    }
    private static void validateRules(Player player,PathType path,PathAbilityDesign.Graph graph,int overrideRoot,PathAbilityRule overrideRule) {
        validateRules(player,path,graph,root -> root==overrideRoot?overrideRule:PathAbilitySources.rule(player,path,root));
    }
    private static void validateRules(Player player,PathType path,PathAbilityDesign.Graph graph,IntFunction<PathAbilityRule> rules) {
        graph.validateSize(graph(player,path),PathAbilityConfig.nodeLimit(),PathAbilityConfig.edgeLimit());
        graph.compile(PathInterfaceGrowth.slotCount(player,path));
        for(var node:graph.nodes()) {node.configuration().validateAvailable(path);PathNodeUnlocks.validate(player,node); }
        for(int root=0;root<5;root++) {rules.apply(root).validateAvailable(path);for(var condition:rules.apply(root).modifiers())PathNodeUnlocks.validate(player,condition.node());}
        for(int root=0;root<PathInterfaceGrowth.slotCount(player,path);root++)
            validateRulePrefix(graph,PathAbilityDesign.rootId(root),rules.apply(root),new HashSet<>(),new PathNodeFlow(rules.apply(root).trigger(),path));
    }
    public static void save(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        validate(player,path,graph);commit(player,path,graph);
    }
    public static void paste(ServerPlayer player,PathType path,PathAbilityDesign.Graph addition) {
        var before=graph(player,path);
        var ids=addition.nodes().stream().map(PathAbilityDesign.Node::id).collect(Collectors.toSet());
        if(ids.isEmpty() || before.nodes().stream().anyMatch(n -> ids.contains(n.id())))throw Texts.error("srps.path_ability_circuits.text_17");
        if(addition.edges().stream().anyMatch(e -> !ids.contains(e.from()) || !ids.contains(e.to())))throw Texts.error("srps.path_ability_circuits.text_16");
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
        var existing=graph(player,path).nodes().stream().filter(node -> node.id().equals(to)).findFirst().orElseThrow(() -> Texts.error("srps.path_ability_circuits.text_15"));
        var updated=new PathAbilityDesign.Node(existing.id(),existing.kind(),existing.x(),existing.y(),configured.configuration());
        if(interfaceJudgment(from,updated)) {installInterfaceCondition(player,path,from,updated);return;}
        var graph=connected(player,path,from,to);
        var nodes=graph.nodes().stream().map(node -> node.id().equals(to)?new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y(),configured.configuration()):node).toList();
        save(player,path,new PathAbilityDesign.Graph(nodes,graph.edges()));
    }
    public static void connect(ServerPlayer player,PathType path,String from,String to) {
        var node=graph(player,path).nodes().stream().filter(n -> n.id().equals(to)).findFirst().orElseThrow(() -> Texts.error("srps.path_ability_circuits.text_15"));
        connectConfigured(player,path,from,to,node);
    }
    private static PathAbilityDesign.Graph connected(Player player,PathType path,String from,String to) {
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());var edges=new ArrayList<>(before.edges());
        edges.removeIf(edge -> edge.to().equals(to));edges.add(new PathAbilityDesign.Edge(from,to));
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    public static void disconnect(ServerPlayer player,PathType path,String target) {
        disconnect(player,path,target,false);
    }
    public static void disconnect(ServerPlayer player,PathType path,String target,boolean output) {
        save(player,path,graph(player,path).withoutConnections(target,output));
    }
    public static void disconnect(ServerPlayer player,PathType path,PathAbilityDesign.Edge edge) {
        save(player,path,graph(player,path).withoutConnection(edge));
    }
    public static void add(ServerPlayer player,PathType path,PathAbilityDesign.Node node) {
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());nodes.add(node);save(player,path,new PathAbilityDesign.Graph(nodes,before.edges()));
    }
    public static void place(ServerPlayer player,PathType path,String source,PathAbilityDesign.Node node) {
        if(interfaceJudgment(source,node)) {
            if(graph(player,path).nodes().stream().anyMatch(existing -> existing.id().equals(node.id())))throw Texts.error("srps.path_ability_circuits.text_13");
            installInterfaceCondition(player,path,source,node);
            return;
        }
        if(!canConnect(player,path,source,node))throw Texts.error("srps.path_ability_circuits.text_14");
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());var edges=new ArrayList<>(before.edges());
        if(nodes.stream().anyMatch(existing -> existing.id().equals(node.id())))throw Texts.error("srps.path_ability_circuits.text_13");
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
        if(root>=PathInterfaceGrowth.slotCount(player,path))throw Texts.error("srps.path_ability_circuits.text_4");
        var rules=new ArrayList<>(player.getData(SrpsPathData.ABILITY_SOURCES).rules(path));
        rules.set(root,rules.get(root).withCondition(new PathAbilityRule.Condition(node)));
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
        var known=before.nodes().stream().map(PathAbilityDesign.Node::id).collect(Collectors.toSet());
        if(ids.isEmpty() || !known.containsAll(ids))throw Texts.error("srps.path_ability_circuits.text_12");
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
        for(var kind:PathAbilityDesign.Kind.availableTypes().stream().filter(PathAbilityDesign.Kind::terminal).toList())
            if(PathAbilityDesign.Kind.availableTypes().contains(kind))outputs.add(PathAbilityDesign.Node.module(freeId(graph,"finish."+kind.getSerializedName().replace(':','.').replace('/','.')),kind,0,0));
        for(var output:outputs)for(var prefix:output.kind().definition().completionPrefixes()) {
            if(!PathAbilityDesign.Kind.availableTypes().containsAll(prefix))continue;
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
        return String.join(";",nodes.stream().map(n -> PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,n.relocated("signature",0,0)).getOrThrow().toString()).toList());
    }
    public static void finish(ServerPlayer player,PathType path,String from,PathAbilityDesign.Graph expected,String signature) {
        var before=graph(player,path);if(!before.equals(expected))throw Texts.error("srps.path_ability_circuits.text_11");
        var additions=completion(player,path,from).filter(nodes -> !nodes.isEmpty()).orElseThrow(() -> Texts.error("srps.path_ability_circuits.text_10"));
        if(signature!=null && !signature.equals(completionSignature(additions)))throw Texts.error("srps.path_ability_circuits.text_9");
        save(player,path,append(before,from,additions));
    }
    public static void configurePreset(ServerPlayer player,PathType path,String id,PathAbilityDesign.Node configured) {
        var before=graph(player,path);var node=before.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow(() -> Texts.error("srps.path_ability_circuits.text_8"));
        if(!node.kind().configurable())throw Texts.error("srps.path_ability_circuits.text_7");
        var changed=new PathAbilityDesign.Node(node.id(),node.kind(),node.x(),node.y(),configured.configuration());if(changed.equals(node))return;
        save(player,path,new PathAbilityDesign.Graph(before.nodes().stream().map(n -> n.id().equals(id)?changed:n).toList(),before.edges()));
    }
    public static String unavailable(Player player,PathType path,String from,PathAbilityDesign.Node node) {
        if(!PathNodeUnlocks.available(player,node))return Texts.format("srps.node_unlock.locked",node.kind().label());
        if(from==null)return "srps.path_ability_circuits.text_6";
        if(interfaceJudgment(from,node) && PathAbilitySources.rule(player,path,Integer.parseInt(from.substring(5))).trigger()==SrpsTriggers.NONE)
            return "srps.path_ability_circuits.text_5";
        try {
            if(interfaceJudgment(from,node)) {
                int root=Integer.parseInt(from.substring(5));
                if(root>=PathInterfaceGrowth.slotCount(player,path))return "srps.path_ability_circuits.text_4";
                var rule=PathAbilitySources.rule(player,path,root).withCondition(new PathAbilityRule.Condition(node));
                validateRules(player,path,interfaceConditionGraph(graph(player,path),from,node),root,rule);
                return "";
            }
            var graph=graph(player,path);var steps=new ArrayList<PathAbilityDesign.Node>();steps.add(node);String current=from;var visited=new HashSet<String>();
            while(!current.matches("root\\.[0-4]")) {
                if(!visited.add(current) || current.equals(node.id()))return "srps.path_ability_circuits.text_3";
                String id=current;var parent=graph.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow();
                steps.addFirst(parent);
                current=graph.edges().stream().filter(e -> e.to().equals(id)).map(PathAbilityDesign.Edge::from).findFirst().orElseThrow();
            }
            PathAbilityDesign.Graph.validateRoute(steps);
            var candidate=append(graph,from,List.of(node));candidate.compile(PathInterfaceGrowth.slotCount(player,path));validateRules(player,path,candidate,-1,null);
        }catch(IllegalArgumentException exception) {return Texts.message(exception).getString();}
        catch(NoSuchElementException exception) {return "srps.path_ability_circuits.text_2";}
        return "srps.path_ability_circuits.text_1";
    }
}
