package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Codec;

public final class PathNodeUnlockChecks {
    public static void main(String[] args) {
        SrpsRegistries.bootstrapContent();run();
    }
    public static void run() {
        check(PathNodeUnlocks.plans().size()==PathAbilityDesign.Kind.availableTypes().size(),"every_node_has_unlock_plan");
        var ids=new HashSet<String>();
        for(var plan:PathNodeUnlocks.plans()) {
            var owned=new HashSet<String>();var path=plan.owner()==null?SrpsPaths.TRAILBLAZE:plan.owner();
            check(!PathNodeUnlocks.available(owned,plan.initial()),"base_requires_purchase");
            var base=plan.branches().getFirst();
            check(!PathNodeUnlocks.canPurchase(owned,plan,base,path,base.level()-1,100000),"level_gate");
            check(!PathNodeUnlocks.canPurchase(owned,plan,base,path,100,base.price()-1),"points_gate");
            for(var branch:plan.branches()) {
                check(ids.add(branch.id()),"stable_unique_branch_ids");
                if(branch.type()==PathNodeUnlocks.BranchType.TIER) {
                    var baseOnly=Set.of(base.id());
                    var chain=PathNodeUnlocks.tierChain(plan,branch);
                    int price=chain.stream().mapToInt(PathNodeUnlocks.Branch::price).sum();
                    check(branch.level()==0 && PathNodeUnlocks.canPurchase(baseOnly,plan,branch,path,1,price),"tier_without_level_gate");
                    check(!PathNodeUnlocks.canPurchase(baseOnly,plan,branch,path,100,price-1),"cumulative_price_gate");
                    check(PathNodeUnlocks.tierPrice(owned,chain)==branch.price(),"no_charge_for_owned_tiers");
                } else check(branch.level()>=plan.level() && branch.level()<=100 && branch.level()%20==0,"milestone_levels");
                check(branch.price()>0,"positive_price");
                if(branch.prerequisite()!=null)check(owned.contains(branch.prerequisite()),"prerequisite_precedes_child");
                for(var candidate:PathType.values())
                    check(PathNodeUnlocks.canPurchase(owned,plan,branch,candidate,100,100000)==(plan.owner()==null || plan.owner()==candidate),"purchase_path_gate");
                if(branch.prerequisite()!=null)
                    check(!PathNodeUnlocks.canPurchase(Set.of(),plan,branch,path,100,100000),"requires_previous_purchase");
                owned.add(branch.id());
                check(!PathNodeUnlocks.canPurchase(owned,plan,branch,path,100,100000),"no_duplicate_charge");
                check(PathNodeUnlocks.available(owned,branch.preview()),"purchased_branch_is_usable");
            }
            for(var variant:plan.kind().definition().paletteVariants(plan.initial())) {
                check(PathNodeUnlocks.available(owned,variant),"all_variants_have_unlock_coverage");
                for(var foreign:PathType.values())check(variant.configuration().available(foreign),"cross_path_usage");
            }
        }
        for(var kind:List.of(SrpsAbilityNodes.SNEAKING,SrpsAbilityNodes.SPRINTING,SrpsAbilityNodes.JUMPING)) {
            var plan=PathNodeUnlocks.plan(kind);
            check(plan.branches().size()==1 && PathNodeUnlocks.available(Set.of(plan.branches().getFirst().id()),plan.initial().withPreset(1)),"negation_included");
        }
        var filter=PathNodeUnlocks.plan(SrpsAbilityNodes.FILTER);
        var filterBase=filter.branches().getFirst().id();
        for(int previous:List.of(3,4)) {
            var owned=Set.of(filterBase,filterBase+"/option/graph-choice-unlock-"+previous);
            check(PathNodeUnlocks.available(owned,filter.initial().withPreset(3)) && PathNodeUnlocks.available(owned,filter.initial().withPreset(4)),"collision_polarities_shared");
            check(!PathNodeUnlocks.available(owned,filter.initial().withPreset(1)),"other_filter_types_still_locked");
        }
        var exclusive=PathNodeUnlocks.plan(SrpsAbilityNodes.MOTION);
        var subtree=PathNodeUnlocks.Selection.subtree(List.of(exclusive),net.minecraft.network.chat.Component.empty());
        var baseOnly=Set.of(exclusive.branches().getFirst().id());
        int subtreePrice=subtree.price(baseOnly);
        int required=subtree.requiredLevel(baseOnly);
        check(subtreePrice==exclusive.branches().stream().skip(1).mapToInt(PathNodeUnlocks.Branch::price).sum(),"root_skips_owned_base");
        check(subtree.available(baseOnly,exclusive.owner(),required,subtreePrice),"exact_root_requirements");
        check(!subtree.available(baseOnly,exclusive.owner(),required-1,subtreePrice),"subtree_level_gate");
        check(!subtree.available(baseOnly,exclusive.owner(),required,subtreePrice-1),"subtree_points_gate");
        check(!subtree.available(baseOnly,SrpsPaths.ABUNDANCE,required,subtreePrice),"subtree_path_gate");
        check(!subtree.available(ids,exclusive.owner(),100,100000),"completed_subtree_free_of_charges");
        var codec=Codec.STRING.listOf().xmap(Set::copyOf,List::copyOf);
        check(codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,ids).getOrThrow()).getOrThrow().equals(ids),"purchase_round_trip");
        for(var plan:PathNodeUnlocks.plans())for(var branch:plan.branches()) {
            var missing=new HashSet<>(ids);missing.remove(branch.id());
            check(!PathNodeUnlocks.available(missing,branch.preview()),"cannot_bypass_branch_with_other_purchases");
        }
        System.out.println("node_unlock_checks_passed_"+PathNodeUnlocks.plans().size()+"_nodes_"+ids.size()+"_branches");
    }
    private static void check(boolean valid,String id) {if(!valid)throw new AssertionError(id);}
}
