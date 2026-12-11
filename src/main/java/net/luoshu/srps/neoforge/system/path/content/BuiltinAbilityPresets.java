package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets.Snapshot;
import net.minecraft.server.level.ServerPlayer;

public final class BuiltinAbilityPresets {
    private BuiltinAbilityPresets() {}
    public static Map<String,Snapshot> trialPresets() {
        var examples=new LinkedHashMap<String,Snapshot>();
        examples.put(Texts.resolve("srps.builtin_ability_presets.text_3"),trial(SrpsTriggers.HIT,List.of(SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL),false));
        examples.put(Texts.resolve("srps.builtin_ability_presets.text_2"),trial(SrpsTriggers.HURT,List.of(SrpsAbilityNodes.OTHER,SrpsAbilityNodes.HARM),false));
        examples.put(Texts.resolve("srps.builtin_ability_presets.text_1"),trial(SrpsTriggers.HIT,List.of(SrpsAbilityNodes.COUNT,SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.STORE,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL,SrpsAbilityNodes.OTHER,SrpsAbilityNodes.HARM),true));
        return Collections.unmodifiableMap(examples);
    }
    private static Snapshot trial(PathAbilityRule.Trigger<?> trigger,List<PathAbilityDesign.Kind> kinds,boolean fork) {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.size();i++) {
            int column=fork && i>=6?i-2:i;
            var node=PathAbilityDesign.Node.module("trial."+i,kinds.get(i),240+column*105,fork && i>=6?370:240);
            if(!fork && node.kind().terminal())node=node.withActionTier(1);
            if(fork && node.kind()==SrpsAbilityNodes.CONSTANT)node=node.withPreset(4);
            if(fork && node.kind()==SrpsAbilityNodes.RATIO)node=node.withPreset(1200);
            nodes.add(node);
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"trial."+(fork && i==6?3:i-1),"trial."+i));
        }
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(trigger,List.of()));
        return new Snapshot(new PathAbilityDesign.Graph(nodes,edges),rules);
    }
    public static void storeTrials(ServerPlayer player) {
        PathAbilityPresets.storeMissing(player,SrpsPaths.TRAILBLAZE,trialPresets());
    }
}
