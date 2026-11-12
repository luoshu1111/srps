package net.luoshu.srps.neoforge.ui;

import java.util.ArrayList;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.ui.ability.AbilityGraphBudget;

// 核对大图缓存与原费用规则一致，反复读取不会重新统计接口。
public final class AbilityGraphBudgetChecks {
    private AbilityGraphBudgetChecks() {}
    public static void run() {
        for(int count:new int[]{48,128,256}) {
            var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<count;i++) {
                nodes.add(new PathAbilityDesign.Node("budget."+i,i%3==0?SrpsAbilityNodes.HEAL:SrpsAbilityNodes.CONSTANT,0,0));
                if(i<count-1)edges.add(new PathAbilityDesign.Edge(i<5?"root."+i:"budget."+(i-5),"budget."+i));
            }
            var graph=new PathAbilityDesign.Graph(nodes,edges);var calls=new int[1];
            var budget=new AbilityGraphBudget(graph,SrpsPaths.ABUNDANCE,root -> {calls[0]++;return 30;});
            var expected=new double[count];
            for(int i=0;i<count;i++) {
                int root=PathAbilityCircuits.rootOf(graph,nodes.get(i).id());
                check(budget.root(nodes.get(i).id())==root,"root association changed");
                expected[i]=root<0?0:Math.round((30-PathAbilityCircuits.descendantsCost(graph,SrpsPaths.ABUNDANCE,"root."+root))*100)/100.0;
            }
            for(int frame=0;frame<120;frame++)for(int i=0;i<count;i++)
                check(budget.remaining(nodes.get(i).id())==expected[i],"cached budget differs from original formula");
            check(calls[0]==5,"frame reads must reuse all five interface budgets");
            var upgraded=new AbilityGraphBudget(graph,SrpsPaths.ABUNDANCE,root -> 40);
            check(upgraded.remaining("budget.0")==budget.remaining("budget.0")+10,"capacity change refreshes budget");
            var detached=new PathAbilityDesign.Graph(nodes,java.util.List.of());
            var edited=new AbilityGraphBudget(detached,SrpsPaths.ABUNDANCE,root -> 30);
            check(edited.root("budget.0")==-1 && edited.remaining("budget.0")==0,"disconnection refreshes root and remaining budget");
        }
        System.out.println("Graph budget checks passed: 48/128/256 nodes, exact fees, capacity changes and 120 frames without repeated totals.");
    }
    private static void check(boolean condition,String message) {if(!condition)throw new AssertionError(message);}
}
