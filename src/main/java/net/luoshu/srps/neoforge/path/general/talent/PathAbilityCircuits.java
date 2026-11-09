package net.luoshu.srps.neoforge.path.general.talent;

import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeNode;

import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 将原词条配置迁移到同一张图，并在服务端校验每次真实拓扑修改。
public final class PathAbilityCircuits {
    private PathAbilityCircuits() {}
    public static int capacity(long level,int root) {
        return PathInterfaceGrowth.project(level,0,0,PathAbilityConfig.interfaceCapacityLimit()).capacity(root);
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
            total+=node.cost(path)+descendantsCost(graph,path,node.id(),seen);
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
    public static boolean composable(AffixType affix) {return !affix.exclusive() || affix.owner()==PathType.TRAILBLAZE;}
    public static boolean canConnect(Player player,PathType path,String from,PathAbilityDesign.Node target) {
        if(!compatible(player,path,from,target))return false;
        if(target.kind().terminal())return true;
        try {return completion(player,path,append(graph(player,path),from,List.of(target)),target.id()).isPresent();}
        catch(IllegalArgumentException exception) {return false;}
    }
    private static boolean compatible(Player player,PathType path,String from,PathAbilityDesign.Node target) {
        if(from==null || from.equals(target.id()) || !target.belongsTo(path))return false;
        if(target.kind().trailblaze() && !TrailblazeNode.of(target.kind()).available(player,path,target))return false;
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
            var rule=PathDetectorTalents.slot(player,path,root).rule();var conditions=new ArrayList<>(rule.modifiers());
            for(var node:steps)if(node.kind()==PathAbilityDesign.Kind.CONDITION && !conditions.contains(node.condition()))conditions.add(node.condition());
            var combined=new PathAbilityRule(rule.trigger(),conditions);
            if(steps.stream().anyMatch(node -> node.kind()==PathAbilityDesign.Kind.EVENT_VALUE)
                && rule.trigger()!=PathAbilityRule.Trigger.HIT && rule.trigger()!=PathAbilityRule.Trigger.HURT)return false;
            if(target.kind()==PathAbilityDesign.Kind.AFFIX) {
                if(!PathTalentRules.configurableAffixes(path).contains(target.affix()) || PathData.getLevel(player,path)<PathTalentRules.requiredLevel(path,target.affix()))return false;
                if(!composable(target.affix())) {combined.validate(target.affix());if(steps.size()>1)return false;}
            }
            var nodes=new ArrayList<>(graph.nodes());nodes.removeIf(node -> node.id().equals(target.id()));nodes.add(target);
            var edges=new ArrayList<>(graph.edges());edges.removeIf(edge -> edge.to().equals(target.id()));edges.add(new PathAbilityDesign.Edge(from,target.id()));
            var candidate=new PathAbilityDesign.Graph(nodes,edges);
            candidate.compile(PathInterfaceGrowth.slotCount(player,path));
            validateRules(player,path,candidate,-1,null);
            validateRulePrefix(candidate,PathAbilityDesign.rootId(root),rule,new HashSet<>());
            return true;
        } catch(IllegalArgumentException exception) {return false;}
    }
    public static boolean managed(Player player,PathType path) {return player.getData(SrpsPathData.ABILITY_DESIGNS).paths().containsKey(path);}
    public static PathAbilityDesign.Graph graph(Player player,PathType path) {
        var saved=player.getData(SrpsPathData.ABILITY_DESIGNS).paths().get(path);if(saved!=null)return saved;
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<5;i++) {
            var slot=PathDetectorTalents.slot(player,path,i);if(slot.isEmpty())continue;
            nodes.add(PathAbilityDesign.Node.effect(slot.affix(),slot.tier()));
            edges.add(new PathAbilityDesign.Edge(PathAbilityDesign.rootId(i),PathAbilityDesign.effectId(slot.affix())));
        }
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    public static List<PathAbilityDesign.Route> routes(Player player,PathType path) {
        var graph=graph(player,path);
        return player.getData(SrpsPathData.CIRCUIT_STATE).routes(graph,PathInterfaceGrowth.slotCount(player,path));
    }
    public static List<PathAbilityDesign.Route> activeRoutes(Player player,PathType path) {
        var graph=graph(player,path);var enabled=new boolean[5];
        for(int root=0;root<5;root++)enabled[root]=descendantsCost(graph,path,PathAbilityDesign.rootId(root))<=PathInterfaceGrowth.capacity(player,path,root);
        return routes(player,path).stream().filter(route -> enabled[route.root()] && route.steps().stream().allMatch(node -> node.belongsTo(path) && (!node.kind().trailblaze() || TrailblazeNode.of(node.kind()).available(player,path,node)))).toList();
    }
    public static void validate(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {validate(player,path,graph,-1,null);}
    public static void validate(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph,int overrideRoot,PathAbilityRule overrideRule) {
        validateAccess(player,path,graph);
        validateRules(player,path,graph,overrideRoot,overrideRule);
    }
    private static void validateAccess(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        if(player.getServer()==null || !player.getServer().isSameThread() || !player.isAlive() || player.isSpectator()
            || !PathTalentRules.supported(path) || !PathData.get(player).selection().unlocked().contains(path) || PathData.getLevel(player,path)<20)
            throw new IllegalArgumentException("当前不能编辑技能图");
        for(var node:graph.nodes())if(!node.belongsTo(path))throw new IllegalArgumentException("专属节点不属于当前命途");
        for(var node:graph.nodes())if(node.kind().trailblaze() && !TrailblazeNode.of(node.kind()).available(player,path,node))
            throw new IllegalArgumentException("开拓节点命途或等级不符");
        for(var node:graph.nodes())if(node.kind()==PathAbilityDesign.Kind.AFFIX) {
            if(!node.id().equals(PathAbilityDesign.effectId(node.affix())) || node.affix().exclusive() && node.affix().owner()!=path
                || PathData.getLevel(player,path)<PathTalentRules.requiredLevel(path,node.affix())
                || node.tier()>PathTalentRules.maxTier(path,node.affix()) || node.tier()>PathDetectorTalents.unlockedTier(player,path,node.affix()))
                throw new IllegalArgumentException("图中效果未解锁或档位无效");
        }
    }
    public static void applyPreset(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph,List<PathAbilityRule> rules) {
        if(rules.size()!=5)throw new IllegalArgumentException("预设必须包含五个来源规则");
        validateAccess(player,path,graph);validateRules(player,path,graph,rules::get);
        var loadout=player.getData(SrpsPathData.TALENTS);var entry=loadout.entry(path);
        for(int i=0;i<5;i++)entry=entry.withSlot(i,new PathTalentLoadout.Slot(AffixType.SPEED,-1,rules.get(i)));
        player.setData(SrpsPathData.TALENTS,loadout.with(path,entry));commit(player,path,graph);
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
            var conditions=new ArrayList<>(rule.modifiers());
            if(node.kind()==PathAbilityDesign.Kind.CONDITION && !conditions.contains(node.condition()))conditions.add(node.condition());
            var combined=new PathAbilityRule(rule.trigger(),conditions);
            if(node.kind()==PathAbilityDesign.Kind.EVENT_VALUE && rule.trigger()!=PathAbilityRule.Trigger.HIT && rule.trigger()!=PathAbilityRule.Trigger.HURT)
                throw new IllegalArgumentException("伤害数值需要命中或受伤触发");
            if(node.kind()==PathAbilityDesign.Kind.OTHER && rule.trigger()!=PathAbilityRule.Trigger.HIT && rule.trigger()!=PathAbilityRule.Trigger.HURT)
                throw new IllegalArgumentException("事件对方需要命中或受伤触发");
            validateRulePrefix(graph,node.id(),combined,new HashSet<>(visited));
        }
    }
    private static void validateRules(Player player,PathType path,PathAbilityDesign.Graph graph,int overrideRoot,PathAbilityRule overrideRule) {
        validateRules(player,path,graph,root -> root==overrideRoot?overrideRule:PathDetectorTalents.slot(player,path,root).rule());
    }
    private static void validateRules(Player player,PathType path,PathAbilityDesign.Graph graph,java.util.function.IntFunction<PathAbilityRule> rules) {
        for(var route:graph.compile(PathInterfaceGrowth.slotCount(player,path))) {
            var rule=rules.apply(route.root());
            var conditions=new ArrayList<>(rule.modifiers());
            for(var node:route.steps())if(node.kind()==PathAbilityDesign.Kind.CONDITION && !conditions.contains(node.condition()))conditions.add(node.condition());
            var combined=new PathAbilityRule(rule.trigger(),conditions);
            if(route.output().kind()==PathAbilityDesign.Kind.AFFIX) {
                if(!composable(route.output().affix())) {
                    combined.validate(route.output().affix());
                    if(route.steps().size()>1)throw new IllegalArgumentException("此专有动作尚未开放修饰器输入");
                }
            } else if(route.output().kind()==PathAbilityDesign.Kind.HARM && rule.trigger()!=PathAbilityRule.Trigger.HIT && rule.trigger()!=PathAbilityRule.Trigger.HURT)
                throw new IllegalArgumentException("伤害需要真实命中或受伤事件");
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
        PathDetectorTalents.clearRuntime(player,path);PathDetectorTalents.refresh(player);
    }
    static void restoreLayout(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        validate(player,path,graph);
        player.setData(SrpsPathData.ABILITY_DESIGNS,player.getData(SrpsPathData.ABILITY_DESIGNS).with(path,graph));
    }
    public static PathAbilityDesign.Graph direct(Player player,PathType path,int root,AffixType affix,int tier) {
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());var edges=new ArrayList<>(before.edges());
        if(affix!=null && before.compile(PathInterfaceGrowth.slotCount(player,path)).stream().anyMatch(route -> route.root()==root && route.output().id().equals(PathAbilityDesign.effectId(affix)))) {
            nodes.removeIf(node -> node.id().equals(PathAbilityDesign.effectId(affix)));nodes.add(before.nodes().stream().filter(node -> node.id().equals(PathAbilityDesign.effectId(affix))).findFirst().orElse(PathAbilityDesign.Node.effect(affix,tier)).withTier(tier));
            return new PathAbilityDesign.Graph(nodes,edges);
        }
        edges.removeIf(edge -> edge.from().equals(PathAbilityDesign.rootId(root)));
        if(affix!=null) {
            String id=PathAbilityDesign.effectId(affix);
            if(edges.stream().anyMatch(edge -> edge.to().equals(id)))throw new IllegalArgumentException("此效果已有输入连线，请先断开");
            nodes.removeIf(node -> node.id().equals(id));nodes.add(before.nodes().stream().filter(node -> node.id().equals(PathAbilityDesign.effectId(affix))).findFirst().orElse(PathAbilityDesign.Node.effect(affix,tier)).withTier(tier));
            edges.add(new PathAbilityDesign.Edge(PathAbilityDesign.rootId(root),id));
        }
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    public static void connectConfigured(ServerPlayer player,PathType path,String from,String to,int tier,int preset) {
        var graph=connected(player,path,from,to,tier);
        var nodes=graph.nodes().stream().map(node -> node.id().equals(to)?node.withPreset(preset):node).toList();
        save(player,path,new PathAbilityDesign.Graph(nodes,graph.edges()));
    }
    public static void connect(ServerPlayer player,PathType path,String from,String to,int tier) {
        save(player,path,connected(player,path,from,to,tier));
    }
    public static void connect(ServerPlayer player,PathType path,String from,String to,int tier,int root,PathAbilityRule rule) {
        var graph=connected(player,path,from,to,tier);String current=from;
        for(int i=0;i<25 && !current.startsWith("root.");i++) {
            String target=current;current=graph.edges().stream().filter(edge -> edge.to().equals(target)).findFirst().map(PathAbilityDesign.Edge::from).orElse("");
        }
        if(!current.equals(PathAbilityDesign.rootId(root)))throw new IllegalArgumentException("连接的来源接口不匹配");
        validate(player,path,graph,root,rule);
        var loadout=player.getData(SrpsPathData.TALENTS);
        player.setData(SrpsPathData.TALENTS,loadout.with(path,loadout.entry(path).withSlot(root,new PathTalentLoadout.Slot(AffixType.SPEED,-1,rule))));
        commit(player,path,graph);
    }
    private static PathAbilityDesign.Graph connected(Player player,PathType path,String from,String to,int tier) {
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());var edges=new ArrayList<>(before.edges());
        if(to.startsWith("effect.")) {
            var affix=Arrays.stream(AffixType.values()).filter(value -> PathAbilityDesign.effectId(value).equals(to)).findFirst().orElseThrow(() -> new IllegalArgumentException("未知效果"));
            nodes.removeIf(node -> node.id().equals(to));nodes.add(before.nodes().stream().filter(node -> node.id().equals(PathAbilityDesign.effectId(affix))).findFirst().orElse(PathAbilityDesign.Node.effect(affix,tier)).withTier(tier));
        }
        edges.removeIf(edge -> edge.to().equals(to));edges.add(new PathAbilityDesign.Edge(from,to));
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    public static void disconnect(ServerPlayer player,PathType path,String target) {
        var before=graph(player,path);save(player,path,new PathAbilityDesign.Graph(before.nodes(),before.edges().stream().filter(edge -> !edge.to().equals(target)).toList()));
    }
    public static void add(ServerPlayer player,PathType path,PathAbilityDesign.Node node) {
        if(node.kind()==PathAbilityDesign.Kind.AFFIX)throw new IllegalArgumentException("请通过已解锁词条建立效果节点");
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());nodes.add(node);save(player,path,new PathAbilityDesign.Graph(nodes,before.edges()));
    }
    public static void place(ServerPlayer player,PathType path,String source,PathAbilityDesign.Node node) {
        if(!canConnect(player,path,source,node))throw new IllegalArgumentException("这里接不了这个节点，请重新选一个输出口");
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());var edges=new ArrayList<>(before.edges());
        if(node.kind()==PathAbilityDesign.Kind.AFFIX)nodes.removeIf(existing -> existing.id().equals(node.id()));
        else if(nodes.stream().anyMatch(existing -> existing.id().equals(node.id())))throw new IllegalArgumentException("这个节点已经放下了");
        nodes.add(node);edges.removeIf(edge -> edge.to().equals(node.id()));edges.add(new PathAbilityDesign.Edge(source,node.id()));
        save(player,path,new PathAbilityDesign.Graph(nodes,edges));
    }
    public static void remove(ServerPlayer player,PathType path,String id) {
        var before=graph(player,path);save(player,path,new PathAbilityDesign.Graph(before.nodes().stream().filter(node -> !node.id().equals(id)).toList(),
            before.edges().stream().filter(edge -> !edge.from().equals(id) && !edge.to().equals(id)).toList()));
    }
    public static void move(ServerPlayer player,PathType path,String id,int x,int y) {
        var before=graph(player,path);var nodes=before.nodes().stream().map(node -> node.id().equals(id)
            ?new PathAbilityDesign.Node(node.id(),node.kind(),node.affix(),node.tier(),node.condition(),x,y,node.preset()):node).toList();
        var graph=new PathAbilityDesign.Graph(nodes,before.edges());validate(player,path,graph);
        player.setData(SrpsPathData.ABILITY_DESIGNS,player.getData(SrpsPathData.ABILITY_DESIGNS).with(path,graph));
    }
    public static void editSelection(ServerPlayer player,PathType path,Set<String> ids,int dx,int dy,boolean remove) {
        var before=graph(player,path);
        var known=before.nodes().stream().map(PathAbilityDesign.Node::id).collect(java.util.stream.Collectors.toSet());
        if(ids.isEmpty() || !known.containsAll(ids))throw new IllegalArgumentException("所选节点已变化，请重新框选");
        var nodes=before.nodes().stream().filter(n -> !remove || !ids.contains(n.id())).map(n -> !remove && ids.contains(n.id())
            ?new PathAbilityDesign.Node(n.id(),n.kind(),n.affix(),n.tier(),n.condition(),Math.addExact(n.x(),dx),Math.addExact(n.y(),dy),n.preset()):n).toList();
        var edges=remove?before.edges().stream().filter(e -> !ids.contains(e.from()) && !ids.contains(e.to())).toList():before.edges();
        var graph=new PathAbilityDesign.Graph(nodes,edges);validate(player,path,graph);
        if(remove)commit(player,path,graph);
        else player.setData(SrpsPathData.ABILITY_DESIGNS,player.getData(SrpsPathData.ABILITY_DESIGNS).with(path,graph));
    }
    public static int installedTier(Player player,PathType path,AffixType affix) {
        try {return routes(player,path).stream().map(PathAbilityDesign.Route::output).filter(node -> node.kind()==PathAbilityDesign.Kind.AFFIX && node.affix()==affix)
            .mapToInt(PathAbilityDesign.Node::tier).findFirst().orElse(-1);}catch(IllegalArgumentException exception) {return -1;}
    }
    private static PathAbilityDesign.Graph append(PathAbilityDesign.Graph graph,String from,List<PathAbilityDesign.Node> additions) {
        var nodes=new ArrayList<>(graph.nodes());var edges=new ArrayList<>(graph.edges());String previous=from;
        for(var node:additions) {
            nodes.removeIf(n -> n.id().equals(node.id()));nodes.add(node);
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
        for(var affix:PathTalentRules.configurableAffixes(path)) {
            int tier=PathDetectorTalents.unlockedTier(player,path,affix);
            if(tier<0 || PathData.getLevel(player,path)<PathTalentRules.requiredLevel(path,affix) || graph.edges().stream().anyMatch(e -> e.to().equals(PathAbilityDesign.effectId(affix))))continue;
            if(!affix.exclusive() && !affix.isRepair() && affix!=AffixType.FOOD && affix.value(tier)<=1)continue;
            outputs.add(PathAbilityDesign.Node.effect(affix,tier));
        }
        for(var kind:List.of(PathAbilityDesign.Kind.HEAL,PathAbilityDesign.Kind.REPAIR,PathAbilityDesign.Kind.HARM))
            outputs.add(PathAbilityDesign.Node.module(freeId(graph,"finish."+kind.getSerializedName()),kind,0,0));
        var self=PathAbilityDesign.Kind.SELF;var strength=PathAbilityDesign.Kind.STRENGTH;var ratio=PathAbilityDesign.Kind.RATIO;var base=PathAbilityDesign.Kind.BASE_VALUE;
        List<List<PathAbilityDesign.Kind>> prefixes=List.of(List.of(),List.of(self),List.of(strength),List.of(ratio),List.of(base),
            List.of(self,strength),List.of(strength,self),List.of(ratio,self),List.of(self,ratio),List.of(base,self),List.of(self,base));
        for(var prefix:prefixes)for(var output:outputs) {
            var additions=new ArrayList<PathAbilityDesign.Node>();int x=230,y=170;
            var origin=graph.nodes().stream().filter(n -> n.id().equals(from)).findFirst().orElse(null);
            if(origin!=null) {x=Math.min(1200,origin.x()+96);y=origin.y();}
            for(int attempt=0;attempt<12 && overlaps(graph,x,y,prefix.size()+1);attempt++)y=y+90>1100?-400:y+90;
            for(int i=0;i<prefix.size();i++)additions.add(PathAbilityDesign.Node.module(freeId(graph,"finish."+prefix.get(i).getSerializedName()+"."+i),prefix.get(i),Math.min(1500,x+i*90),y));
            additions.add(new PathAbilityDesign.Node(output.id(),output.kind(),output.affix(),output.tier(),output.condition(),Math.min(1500,x+prefix.size()*90),y));
            try {
                var candidate=append(graph,from,additions);var compiled=candidate.compile(slots);
                var route=compiled.stream().filter(r -> r.output().id().equals(output.id())).findFirst().orElse(null);
                if(output.kind()==PathAbilityDesign.Kind.REPAIR && route!=null && route.steps().stream().anyMatch(n -> n.kind()==PathAbilityDesign.Kind.BASE_VALUE)
                    && route.steps().stream().noneMatch(n -> n.kind()==PathAbilityDesign.Kind.STORE)) {
                    var end=additions.removeLast();
                    additions.add(PathAbilityDesign.Node.module(freeId(graph,"finish.store"),PathAbilityDesign.Kind.STORE,end.x(),end.y()));
                    additions.add(new PathAbilityDesign.Node(end.id(),end.kind(),end.affix(),end.tier(),end.condition(),Math.min(1500,end.x()+90),end.y()));
                    candidate=append(graph,from,additions);compiled=candidate.compile(slots);
                }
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
            int width=node.kind()==PathAbilityDesign.Kind.AFFIX?220:78;
            if(node.x()+width+12>x && node.x()<x+length*90+220 && node.y()+78>y && node.y()<y+78)return true;
        }
        return false;
    }
    public static void finish(ServerPlayer player,PathType path,String from,PathAbilityDesign.Graph expected) {
        finish(player,path,from,expected,null);
    }
    public static String completionSignature(List<PathAbilityDesign.Node> nodes) {
        return String.join(";",nodes.stream().map(n -> n.kind().getSerializedName()+":"+n.affix().getSerializedName()+":"+n.tier()).toList());
    }
    public static void finish(ServerPlayer player,PathType path,String from,PathAbilityDesign.Graph expected,String signature) {
        var before=graph(player,path);if(!before.equals(expected))throw new IllegalArgumentException("技能图已改变，请重新预览");
        var additions=completion(player,path,from).filter(nodes -> !nodes.isEmpty()).orElseThrow(() -> new IllegalArgumentException("没有可补齐的路线，可能已接好或节点数量已满"));
        if(signature!=null && !signature.equals(completionSignature(additions)))throw new IllegalArgumentException("可用档位已改变，请重新预览");
        save(player,path,append(before,from,additions));
    }
    public static void configurePreset(ServerPlayer player,PathType path,String id,int preset) {
        var before=graph(player,path);var node=before.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow(() -> new IllegalArgumentException("节点已删除"));
        if(node.kind().presets().isEmpty())throw new IllegalArgumentException("这个节点没有可调参数");
        var changed=node.withPreset(preset);if(changed.equals(node))return;
        save(player,path,new PathAbilityDesign.Graph(before.nodes().stream().map(n -> n.id().equals(id)?changed:n).toList(),before.edges()));
    }
    public static String unavailable(Player player,PathType path,String from,PathAbilityDesign.Node node) {
        if(node.kind().trailblaze() && !TrailblazeNode.of(node.kind()).available(player,path,node))return "需要开拓"+TrailblazeNode.of(node.kind()).level(node)+"级";
        if(from==null)return "先选一个输出圆点";
        try {
            var graph=graph(player,path);var steps=new ArrayList<PathAbilityDesign.Node>();steps.add(node);String current=from;var visited=new HashSet<String>();
            while(!current.matches("root\\.[0-4]")) {
                if(!visited.add(current) || current.equals(node.id()))return "不能连成环";
                String id=current;var parent=graph.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow();
                steps.addFirst(parent);
                current=graph.edges().stream().filter(e -> e.to().equals(id)).map(PathAbilityDesign.Edge::from).findFirst().orElseThrow();
            }
            if(steps.size()>8)return "每条连线最多8个节点";
            PathAbilityDesign.Graph.validateRoute(steps);
            if(node.kind()==PathAbilityDesign.Kind.AFFIX && PathData.getLevel(player,path)<PathTalentRules.requiredLevel(path,node.affix()))return "尚未达到技能开放等级";
            var candidate=append(graph,from,List.of(node));candidate.compile(PathInterfaceGrowth.slotCount(player,path));validateRules(player,path,candidate,-1,null);
        }catch(IllegalArgumentException exception) {return exception.getMessage();}
        catch(NoSuchElementException exception) {return "这条线尚未接到来源";}
        return "节点数量或参数不满足，无法完成有效路线";
    }
}
