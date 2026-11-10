package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets.Snapshot;
import net.minecraft.server.level.ServerPlayer;

// 定义内置试玩组合，通过通用预设服务一次性补入缺少的样例。
public final class BuiltinAbilityPresets {
    private BuiltinAbilityPresets() {}
    public static Map<String,Snapshot> trialPresets() {
        var examples=new LinkedHashMap<String,Snapshot>();
        examples.put("试用_吸血",trial(SrpsTriggers.HIT,List.of(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL),false));
        examples.put("试用_反击",trial(SrpsTriggers.HURT,List.of(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.OTHER,SrpsAbilityNodes.HARM),false));
        examples.put("试用_蓄力分流",trial(SrpsTriggers.HIT,List.of(SrpsAbilityNodes.COUNT,SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.STORE,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL,SrpsAbilityNodes.OTHER,SrpsAbilityNodes.HARM),true));
        return Collections.unmodifiableMap(examples);
    }
    private static Snapshot trial(PathAbilityRule.Trigger<?> trigger,List<PathAbilityDesign.Kind> kinds,boolean fork) {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.size();i++) {
            int column=fork && i>=6?i-2:i;
            nodes.add(PathAbilityDesign.Node.module("trial."+i,kinds.get(i),240+column*105,fork && i>=6?370:240));
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"trial."+(fork && i==6?3:i-1),"trial."+i));
        }
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(trigger,List.of()));
        return new Snapshot(new PathAbilityDesign.Graph(nodes,edges),rules);
    }
    public static void storeTrials(ServerPlayer player) {
        PathAbilityPresets.storeMissing(player,SrpsPaths.TRAILBLAZE,trialPresets());
    }
}
