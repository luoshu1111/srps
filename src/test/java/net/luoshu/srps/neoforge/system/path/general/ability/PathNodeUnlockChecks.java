package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.TeleportNode;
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
            for(var control:plan.kind().definition().controls(plan.initial())) {
                if(control instanceof PathGraphNode.Choice choice)for(var entry:choice.options())
                    if(entry instanceof PathGraphNode.Option option) check(PathNodeUnlocks.available(Set.of(base.id()),option.update().apply(plan.initial())),"base_includes_choice_"+option.id());
            }
            for(var branch:plan.branches()) {
                check(ids.add(branch.id()),"stable_unique_branch_ids");
                if(branch.type()==PathNodeUnlocks.BranchType.TIER) {
                    var baseOnly=Set.of(base.id());
                    var selection=PathNodeUnlocks.Selection.tier(plan,branch);
                    var chain=selection.branches();
                    int price=chain.stream().filter(part -> part!=base).mapToInt(PathNodeUnlocks.Branch::price).sum();
                    check(chain.getFirst()==base && PathNodeUnlocks.canPurchase(Set.of(),plan,branch,path,Math.max(base.level(),branch.level()),base.price()+price),"cumulative_from_unowned");
                    check(PathNodeUnlocks.canPurchase(baseOnly,plan,branch,path,branch.level(),price),"tier_at_level");
                    if (plan.owner()==null) {
                        check(branch.level()==(branch==plan.branches().getLast()?60:40),"common_stage_level");
                        check(!PathNodeUnlocks.canPurchase(baseOnly,plan,branch,path,branch.level()-1,price),"tier_level_gate");
                    } else check(branch.level()==0,"exclusive_tiers_follow_base");
                    check(!PathNodeUnlocks.canPurchase(baseOnly,plan,branch,path,100,price-1),"cumulative_price_gate");
                    check(selection.price(owned)==branch.price(),"no_charge_for_owned_tiers");
                } else check(branch.level()>=plan.level() && branch.level()<=100 && branch.level()%20==0,"milestone_levels");
                check(branch.price()>0,"positive_price");
                if(branch.prerequisite()!=null)check(owned.contains(branch.prerequisite()),"prerequisite_precedes_child");
                for(var candidate:PathType.values())
                    check(PathNodeUnlocks.canPurchase(owned,plan,branch,candidate,100,100000)==(plan.owner()==null || plan.owner()==candidate),"purchase_path_gate");
                if(branch.prerequisite()!=null)
                    check(!PathNodeUnlocks.canPurchase(Set.of(),plan,branch,path,base.level()-1,100000),"requires_base_level");
                owned.add(branch.id());
                check(!PathNodeUnlocks.canPurchase(owned,plan,branch,path,100,100000),"no_duplicate_charge");
                check(PathNodeUnlocks.available(owned,branch.preview()),"purchased_branch_is_usable");
            }
            for(var variant:plan.kind().definition().paletteVariants(plan.initial())) {
                check(PathNodeUnlocks.available(owned,variant),"all_variants_have_unlock_coverage");
                for(var foreign:PathType.values())check(variant.configuration().available(foreign)==foreign.acceptsNodesFrom(plan.owner()),"cross_path_usage_respects_compatibility");
            }
        }
        var common = PathNodeUnlocks.Selection.subtree(PathNodeUnlocks.plans().stream().filter(p -> p.owner()==null).toList(),net.minecraft.network.chat.Component.empty());
        check(common.forLevel(19).price(Set.of())==0 && common.forLevel(20).price(Set.of())==130
            && common.forLevel(40).price(Set.of())==220 && common.forLevel(60).price(Set.of())==400,"common_library_prices");
        var teleport=PathNodeUnlocks.plan(SrpsAbilityNodes.TELEPORT);
        var destination=((TeleportNode)teleport.kind().definition())
            .configure(teleport.initial(),TeleportNode.Destination.waystone(new UUID(0,1)));
        check(PathNodeUnlocks.available(Set.of(teleport.branches().getFirst().id()),destination),"base_includes_waystone_mode");
        var exclusive=PathNodeUnlocks.plan(SrpsAbilityNodes.MOTION);
        var subtree=PathNodeUnlocks.Selection.subtree(List.of(exclusive),net.minecraft.network.chat.Component.empty());
        var baseOnly=Set.of(exclusive.branches().getFirst().id());
        int subtreePrice=subtree.price(baseOnly);
        int required=subtree.requiredLevel(baseOnly);
        check(subtreePrice==exclusive.branches().stream().skip(1).mapToInt(PathNodeUnlocks.Branch::price).sum(),"root_skips_owned_base");
        check(subtree.available(baseOnly,exclusive.owner(),required,subtreePrice),"exact_root_requirements");
        check(required==0,"owned_base_removes_subtree_level_gate");
        check(!subtree.available(Set.of(),exclusive.owner(),exclusive.level()-1,100000),"subtree_requires_base_level");
        var legacyPurchases=Set.of(exclusive.branches().getFirst().id(),exclusive.id()+"/node/option/graph-choice-unlock-1");
        check(subtree.price(legacyPurchases)==subtreePrice && !PathNodeUnlocks.available(legacyPurchases,exclusive.branches().getLast().preview()),"legacy_option_does_not_buy_tiers");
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
