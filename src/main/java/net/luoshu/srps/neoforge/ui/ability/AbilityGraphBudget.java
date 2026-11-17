package net.luoshu.srps.neoforge.ui.ability;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;

public final class AbilityGraphBudget {
    private final Map<String,Integer> roots=new HashMap<>();
    private final double[] remaining=new double[5];
    public AbilityGraphBudget(PathAbilityDesign.Graph graph,PathType path,IntUnaryOperator capacity) {
        this(graph,path,capacity,20);
    }
    public AbilityGraphBudget(PathAbilityDesign.Graph graph,PathType path,IntUnaryOperator capacity,long level) {
        for(int root=0;root<5;root++) {
            String id=PathAbilityDesign.rootId(root);roots.put(id,root);
            remaining[root]=Math.round((capacity.applyAsInt(root)-PathAbilityCircuits.descendantsCost(graph,path,id,level))*100)/100.0;
        }
        for(var node:graph.nodes())roots.put(node.id(),PathAbilityCircuits.rootOf(graph,node.id()));
    }
    public int root(String id) {return roots.getOrDefault(id,-1);}
    public double remaining(String id) {int root=root(id);return root<0?0:remaining[root];}
}
