package net.luoshu.srps.neoforge.path.general.talent;

import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 将原词条配置迁移到同一张图，并在服务端校验每次真实拓扑修改。
public final class PathAbilityCircuits {
    private PathAbilityCircuits() {}
    public static boolean composable(AffixType affix) {return !affix.exclusive() || affix.owner()==PathType.TRAILBLAZE;}
    public static boolean canConnect(Player player,PathType path,String from,PathAbilityDesign.Node target) {
        if(from==null || from.equals(target.id()))return false;
        try {
            var graph=graph(player,path);var byId=new HashMap<String,PathAbilityDesign.Node>();
            for(var node:graph.nodes())byId.put(node.id(),node);
            var steps=new ArrayList<PathAbilityDesign.Node>();steps.add(target);
            var visited=new HashSet<String>();String current=from;
            while(!current.matches("root\\.[0-4]")) {
                if(!visited.add(current) || current.equals(target.id()))return false;
                var node=byId.get(current);if(node==null || node.kind().terminal())return false;
                steps.addFirst(node);String id=current;
                current=graph.edges().stream().filter(edge -> edge.to().equals(id)).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
                if(current==null)return false;
            }
            int root=Integer.parseInt(current.substring(5));
            if(root>=PathTalentRules.slotCount(PathData.getLevel(player,path)) || steps.size()>8)return false;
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
            candidate.compile(PathTalentRules.slotCount(PathData.getLevel(player,path)));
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
        return player.getData(SrpsPathData.CIRCUIT_STATE).routes(graph(player,path),PathTalentRules.slotCount(PathData.getLevel(player,path)));
    }
    public static void validate(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {validate(player,path,graph,-1,null);}
    public static void validate(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph,int overrideRoot,PathAbilityRule overrideRule) {
        if(player.getServer()==null || !player.getServer().isSameThread() || !player.isAlive() || player.isSpectator()
            || !PathTalentRules.supported(path) || !PathData.get(player).selection().unlocked().contains(path) || PathData.getLevel(player,path)<20)
            throw new IllegalArgumentException("当前不能编辑技能图");
        for(var node:graph.nodes())if(node.kind()==PathAbilityDesign.Kind.AFFIX) {
            if(!node.id().equals(PathAbilityDesign.effectId(node.affix())) || node.affix().exclusive() && node.affix().owner()!=path
                || PathData.getLevel(player,path)<PathTalentRules.requiredLevel(path,node.affix())
                || node.tier()>PathTalentRules.maxTier(path,node.affix()) || node.tier()>PathDetectorTalents.unlockedTier(player,path,node.affix()))
                throw new IllegalArgumentException("图中效果未解锁或档位无效");
        }
        validateRules(player,path,graph,overrideRoot,overrideRule);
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
            validateRulePrefix(graph,node.id(),combined,new HashSet<>(visited));
        }
    }
    private static void validateRules(Player player,PathType path,PathAbilityDesign.Graph graph,int overrideRoot,PathAbilityRule overrideRule) {
        for(var route:graph.compile(PathTalentRules.slotCount(PathData.getLevel(player,path)))) {
            var rule=route.root()==overrideRoot?overrideRule:PathDetectorTalents.slot(player,path,route.root()).rule();
            var conditions=new ArrayList<>(rule.modifiers());
            for(var node:route.steps())if(node.kind()==PathAbilityDesign.Kind.CONDITION && !conditions.contains(node.condition()))conditions.add(node.condition());
            var combined=new PathAbilityRule(rule.trigger(),conditions);
            if(route.output().kind()==PathAbilityDesign.Kind.AFFIX) {
                if(!composable(route.output().affix())) {
                    combined.validate(route.output().affix());
                    if(route.steps().size()>1)throw new IllegalArgumentException("此专有动作尚未开放修饰器输入");
                }
            } else if(rule.trigger()!=PathAbilityRule.Trigger.HIT && rule.trigger()!=PathAbilityRule.Trigger.HURT)
                throw new IllegalArgumentException("数值动作需要造成伤害或受到伤害事件，请先配置来源接口");
        }
    }
    public static void save(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        validate(player,path,graph);commit(player,path,graph);
    }
    public static void commit(ServerPlayer player,PathType path,PathAbilityDesign.Graph graph) {
        player.setData(SrpsPathData.ABILITY_DESIGNS,player.getData(SrpsPathData.ABILITY_DESIGNS).with(path,graph));
        PathDetectorTalents.clearRuntime(player,path);PathDetectorTalents.refresh(player);
    }
    public static PathAbilityDesign.Graph direct(Player player,PathType path,int root,AffixType affix,int tier) {
        var before=graph(player,path);var nodes=new ArrayList<>(before.nodes());var edges=new ArrayList<>(before.edges());
        if(affix!=null && before.compile(PathTalentRules.slotCount(PathData.getLevel(player,path))).stream().anyMatch(route -> route.root()==root && route.output().id().equals(PathAbilityDesign.effectId(affix)))) {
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
            ?new PathAbilityDesign.Node(node.id(),node.kind(),node.affix(),node.tier(),node.condition(),x,y):node).toList();
        var graph=new PathAbilityDesign.Graph(nodes,before.edges());validate(player,path,graph);
        player.setData(SrpsPathData.ABILITY_DESIGNS,player.getData(SrpsPathData.ABILITY_DESIGNS).with(path,graph));
    }
    public static int installedTier(Player player,PathType path,AffixType affix) {
        try {return routes(player,path).stream().map(PathAbilityDesign.Route::output).filter(node -> node.kind()==PathAbilityDesign.Kind.AFFIX && node.affix()==affix)
            .mapToInt(PathAbilityDesign.Node::tier).findFirst().orElse(-1);}catch(IllegalArgumentException exception) {return -1;}
    }
}
