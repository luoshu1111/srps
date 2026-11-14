package net.luoshu.srps.neoforge.ui;

import java.util.ArrayList;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.ui.ability.AbilityGraphBudget;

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
                check(budget.root(nodes.get(i).id())==root,"root_association_changed");
                expected[i]=root<0?0:Math.round((30-PathAbilityCircuits.descendantsCost(graph,SrpsPaths.ABUNDANCE,"root."+root))*100)/100.0;
            }
            for(int frame=0;frame<120;frame++)for(int i=0;i<count;i++)
                check(budget.remaining(nodes.get(i).id())==expected[i],"cached_budget_differs_from_original_formula");
            check(calls[0]==5,"frame_reads_must_reuse_all_five_interface_budgets");
            var upgraded=new AbilityGraphBudget(graph,SrpsPaths.ABUNDANCE,root -> 40);
            check(upgraded.remaining("budget.0")==budget.remaining("budget.0")+10,"capacity_change_refreshes_budget");
            var detached=new PathAbilityDesign.Graph(nodes,java.util.List.of());
            var edited=new AbilityGraphBudget(detached,SrpsPaths.ABUNDANCE,root -> 30);
            check(edited.root("budget.0")==-1 && edited.remaining("budget.0")==0,"disconnection_refreshes_root_and_remaining_budget");
        }
        System.out.println("graph_budget_checks_passed_48_128_256_nodes_exact_fees_capacity_changes_and_120_frames_without_repeated_totals");
    }
    private static void check(boolean condition,String message) {if(!condition)throw new AssertionError(message);}
}
