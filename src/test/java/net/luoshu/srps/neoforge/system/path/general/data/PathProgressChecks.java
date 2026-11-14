package net.luoshu.srps.neoforge.system.path.general.data;

import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySources;
import net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.system.path.general.data.PathHistory;
import net.luoshu.srps.neoforge.system.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.data.PathSelection;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySourceConfig;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.progression.PathUnlocks;

import io.netty.buffer.Unpooled;
import net.luoshu.srps.neoforge.system.path.nihility.NihilityConversion;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathCombat;
import net.luoshu.srps.neoforge.system.path.general.progression.ImaginaryEnergyRecovery;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;

public final class PathProgressChecks {
    private static void interfaceGrowthChecks() {
        var alternative=new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan(
            java.util.List.of(new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.Upgrade(21,1),
                new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.Upgrade(44,2),
                new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.Upgrade(77,3),
                new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.Upgrade(100,2)),
            java.util.List.of(new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.Branch("early",20,1,-54,190),
                new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.Branch("middle",51,2,0,220),
                new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.Branch("late",97,4,54,170)));
        for(int limit:new int[]{1,13,30,1000}) {
            int amount=alternative.branches().stream().mapToInt(branch -> alternative.amount(branch.id(),limit)).sum();
            check(amount==net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.branchBudget(limit),"nonuniform_three_branch_plan_preserves_purchase_total");
            for(int level=20;level<=100;level++) {
                var view=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.project(level,amount,0,limit,alternative);
                int total=Math.min(12,limit)+alternative.upgradeGrowth(level,limit)+amount;
                check(view.capacities().stream().mapToInt(Integer::intValue).sum()==total && total<=5*limit,"nonuniform_upgrade_and_branch_plan_conserves_all_growth");
                if(level==100)check(view.capacity(4)==limit,"alternative_plan_finishes_every_interface_exactly_full");
            }
        }
        for(int limit:new int[]{1,12,13,30,60,1000})for(int level=0;level<=100;level++)for(int purchased:new int[]{0,1,18,80,5000}) {
            var view=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.project(level,purchased,0,limit);
            check(view.count()>=0 && view.count()<=5,"interface_count_bounds");
            int sum=view.capacities().stream().mapToInt(Integer::intValue).sum();
            int total=level<20?0:Math.min(12,limit)+net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.upgradeGrowth(level,limit)+Math.min(purchased,net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.branchBudget(limit));
            check(sum==total && sum<=5*limit,"all_earned_growth_is_allocated_without_overflow");
            if(level<20)check(view.count()==0,"purchased_growth_cannot_bypass_level_twenty");
            for(int root=0;root<5;root++) {
                int capacity=view.capacity(root);
                check(capacity>=0 && capacity<=limit,"configured_capacity_bounds");
                if(root<view.count()-1)check(capacity==limit,"previous_interface_is_full_before_auto_unlock");
            }
        }
        for(int limit=1;limit<=1000;limit++) {
            int branches=0;
            for(var branch:net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.DEFAULT.branches())branches+=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.DEFAULT.amount(branch.id(),limit);
            check(branches==net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.branchBudget(limit),"nine_branches_exactly_exhaust_purchase_budget");
            var all=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.project(100,branches,0,limit);
            check(all.capacities().stream().allMatch(value -> value==all.capacity(0)) && all.capacity(4)==limit,"all_configurations_finish_exactly_full");
            var natural=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.project(100,0,0,limit);
            check(natural.count()==5 && natural.capacity(4)==Math.min(12,limit),"upgrades_give_every_interface_capacity");
        }
        var full=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.project(100,18,0,30);
        check(full.capacities().equals(java.util.List.of(30,30,30,30,30)),"level_one_hundred_can_finish_final_interface_with_eighteen_branch_growth");
        var retained=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.project(20,18,5,60);
        check(retained.count()==5 && retained.capacity(0)==30 && retained.capacity(4)==0,"raised_limit_retains_interfaces_and_purchased_growth");
        var data=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.EMPTY.with(SrpsPaths.TRAILBLAZE,
            new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.Entry(18,2));
        var codec=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.CODEC;
        check(codec.parse(NbtOps.INSTANCE,codec.encodeStart(NbtOps.INSTANCE,data).getOrThrow()).getOrThrow().equals(data),"interface_growth_nbt_round_trip");
        var buffer=Unpooled.buffer();
        try {
            var stream=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.STREAM_CODEC;
            stream.encode(buffer,data);check(stream.decode(buffer).equals(data) && !buffer.isReadable(),"interface_growth_network_isolation");
        } finally {buffer.release();}
        check(codec.parse(NbtOps.INSTANCE,new CompoundTag()).getOrThrow().equals(net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.EMPTY),"empty_progress_map_is_valid");
    }
    private static void abilityRuleChecks() {
        var sneaking=new PathAbilityRule.Condition(net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.SNEAKING,1);
        var sprinting=new PathAbilityRule.Condition(net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.SPRINTING);
        var jumping=new PathAbilityRule.Condition(net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.JUMPING);
        var rule=new PathAbilityRule(SrpsTriggers.HIT,java.util.List.of(sneaking,sprinting,jumping));
        var sources=PathAbilitySourceConfig.EMPTY.with(SrpsPaths.TRAILBLAZE,0,rule);
        var tag=PathAbilitySourceConfig.CODEC.encodeStart(NbtOps.INSTANCE,sources).getOrThrow();
        check(PathAbilitySourceConfig.CODEC.parse(NbtOps.INSTANCE,tag).getOrThrow().equals(sources),"source_config_nbt_round_trip");
        var buffer=Unpooled.buffer();
        try {
            PathAbilitySourceConfig.STREAM_CODEC.encode(buffer,sources);
            check(PathAbilitySourceConfig.STREAM_CODEC.decode(buffer).equals(sources) && !buffer.isReadable(),"source_network_round_trip");
        } finally {buffer.release();}
        for(var path:PathType.values())if(path!=SrpsPaths.TRAILBLAZE)
            check(sources.rules(path).equals(java.util.Collections.nCopies(5,PathAbilityRule.DEFAULT)),"source_path_isolation");
        rejects(() -> new PathAbilityRule(SrpsTriggers.NONE,java.util.List.of(sneaking)));
        rejects(() -> new PathAbilityRule(SrpsTriggers.HIT,java.util.List.of(sneaking,new PathAbilityRule.Condition(sneaking.kind()))));
        rejects(() -> sources.with(SrpsPaths.TRAILBLAZE,java.util.List.of(rule)));
        var mutable=new java.util.ArrayList<>(sources.rules(SrpsPaths.TRAILBLAZE));
        var copied=sources.with(SrpsPaths.HUNT,mutable);mutable.set(0,PathAbilityRule.DEFAULT);
        check(copied.rules(SrpsPaths.HUNT).getFirst().equals(rule),"source_config_owns_rule_lists");
        var malformed=(CompoundTag)PathAbilityRule.CODEC.encodeStart(NbtOps.INSTANCE,rule).getOrThrow();malformed.putString("trigger","sprint");
        check(PathAbilityRule.CODEC.parse(NbtOps.INSTANCE,malformed).error().isPresent(),"removed_trigger_rejected");
    }
    private static void trialContentChecks() {
        check(PathAbilityRule.Trigger.availableTypes().equals(java.util.List.of(SrpsTriggers.HIT,SrpsTriggers.HURT,SrpsTriggers.MOVE,SrpsTriggers.HEALTH_CHANGE,SrpsTriggers.BLOCK_INTERACT,SrpsTriggers.BLOCK_BREAK,SrpsTriggers.BLOCK_PLACE)),"combat_movement_health_and_block_triggers_are_open");
        check(PathAbilityRule.Condition.availableTypes().size()==3,"shared_crouch_sprint_and_jump_judgments");
        check(net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Kind.availableTypes().size()==29,"built_in_and_registered_extension_nodes_are_available_as_graph_nodes");
    }
    public static void main(String[] args) {
        net.luoshu.srps.neoforge.registry.SrpsRegistries.bootstrapContent();
        net.luoshu.srps.neoforge.ui.AbilityParameterFeedbackChecks.run();
        net.luoshu.srps.neoforge.ui.AbilityGraphBudgetChecks.run();
        net.luoshu.srps.neoforge.ui.PathThemeChecks.run();
        net.luoshu.srps.neoforge.client.ui.PathGalaxyChecks.run();
        net.luoshu.srps.neoforge.ui.overview.PathDetailChecks.run();
        trialContentChecks();
        net.luoshu.srps.neoforge.system.path.general.ability.PathNodeRegistrationChecks.run();
        net.luoshu.srps.neoforge.system.path.general.ability.AbilityBalanceChecks.run();
        net.luoshu.srps.neoforge.system.path.general.ability.PathMovementChecks.run();
        net.luoshu.srps.neoforge.system.path.abundance.ErosionChecks.run();
        net.luoshu.srps.neoforge.render.entity.ErosionCrackChecks.run();
        for (var path : PathType.values()) {
            String[] conditions=PathUnlocks.condition(path).split("\n");
            check(conditions.length==PathUnlocks.specialConditions(path).size()+(PathUnlocks.hasFallback(path)?1:0),"numbered_conditions_include_applicable_fallback");
            for(int i=0;i<conditions.length;i++)
                check(conditions[i].startsWith((i+1)+"，") && !conditions[i].contains("srps.path_progress_checks.text_56"),"one_numbered_unlock_condition_per_line");
            double threshold=path==SrpsPaths.ELATION?225:625;
            var below=PathState.EMPTY.withProgress(path,new PathProgress(threshold-0.01,0));
            check(!PathUnlocks.apply(below).selection().unlocked().contains(path), "below_fallback_threshold");
            var reached=PathUnlocks.apply(below.withProgress(path,new PathProgress(threshold,0)));
            if (!path.enabled()) {
                check(!reached.selection().unlocked().contains(path), "disabled_path_cannot_unlock_from_points");
                check(!PathAbilitySources.supported(path), "disabled_path_has_no_usable_talents");
                rejects(path::requireEnabled);
                continue;
            }
            if(path==SrpsPaths.NIHILITY) {
                check(!reached.selection().unlocked().contains(path),"nihility_has_no_point_fallback");
                check(!PathUnlocks.apply(below.withProgress(path,new PathProgress(10000,100))).selection().unlocked().contains(path),"nihility_high_points_and_level_cannot_unlock");
                check(conditions.length==3 && !PathUnlocks.condition(path).contains("625"),"nihility_lists_only_three_special_conditions");
                continue;
            }
            check(reached.selection().unlocked().contains(path), "625_unlocks_at_level_zero");
            check(reached.selection().unlocked().size()==1, "fallback_isolated_by_path");
            check(reached.progress(path).pathExp()==threshold, "unlock_does_not_spend_points");
            check(PathUnlocks.apply(reached.withProgress(path,new PathProgress(0,0))).selection().unlocked().contains(path), "unlock_persists_after_spending");
            check(!PathUnlocks.apply(PathState.EMPTY.withProgress(path,new PathProgress(0,25))).selection().unlocked().contains(path), "level_alone_no_longer_grants_fallback");
        }
        var original = new PathProgress(100, 10);
        check(original.add(-100).equals(new PathProgress(0, 10)), "spending_does_not_downgrade");
        check(new PathProgress(10000).level() == 0, "points_do_not_auto_level");
        check(original.withLevel(15).pathExp() == 100, "admin_level_changes_preserve_balance");
        check(PathLeveling.upgrade(new PathProgress(25, 4)).equals(new PathProgress(16, 5)), "square_difference_upgrade");
        rejects(() -> PathLeveling.upgrade(new PathProgress(8, 4)));
        try {
            PathLeveling.upgrade(new PathProgress(5,8));
            throw new AssertionError("insufficient_points_accepted");
        } catch(IllegalArgumentException expected) {
            check(net.luoshu.srps.neoforge.i18n.Texts.message(expected).getString().equals(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.path_u_i_smoke_test.text_10")),"upgrade_error_is_localized");
        }
        long total = 0;
        for (long level = 0; level < PathProgress.MAX_LEVEL; level++) {
            total += PathLeveling.nextCost(level);
            check(total == (level + 1) * (level + 1), "upgrade_costs_telescope_to_square_total");
        }
        rejects(() -> PathLeveling.nextCost(PathProgress.MAX_LEVEL));
        rejects(() -> new PathProgress(-1, 0));
        rejects(() -> new PathProgress(0, -1));
        rejects(() -> new PathProgress(0, PathProgress.MAX_LEVEL + 1));
        rejects(() -> new PathProgress(Double.NaN));
        rejects(() -> original.add(Double.POSITIVE_INFINITY));
        rejects(() -> original.add(-101));
        rejects(() -> new PathProgress(PathProgress.MAX_PATH_EXP).add(1));
        var fractional = PathProgress.EMPTY;
        for (int i = 0; i < 2000; i++) fractional = fractional.add(0.05);
        check(fractional.equals(new PathProgress(100, 0)), "exact_fractional_accumulation_without_auto_level");
        check(new PathProgress(0.3, 4).add(-0.1).equals(new PathProgress(0.2, 4)), "decimal_subtraction");
        CompoundTag tag = (CompoundTag) PathProgress.CODEC.encodeStart(NbtOps.INSTANCE, original).getOrThrow();
        check(PathProgress.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow().equals(original), "progress_nbt");
        tag.putLong("level", 999);
        check(PathProgress.CODEC.parse(NbtOps.INSTANCE,tag).error().isPresent(),"out_of_range_stored_level_rejected");
        check(PathProgress.MAX_LEVEL == 100 && total == 10000, "formal_level_cap_and_full_upgrade_cost");
        growthChecks();
        abilityRuleChecks();
        for(int level=0;level<=100;level++)check(PathInterfaceGrowth.project(level,0,0,PathAbilityConfig.interfaceCapacityLimit()).count()==(level<20?0:Math.min(5,1+(12+3*(level-20)/2)/30)),"full_capacity_unlocks_the_next_interface");
        interfaceGrowthChecks();
        var state = PathState.EMPTY;
        for (var path : PathType.values()) state = state.withProgress(path, new PathProgress(100 + path.ordinal(), path.ordinal()));
        state = state.withMaxImaginaryEnergy(750).withImaginaryEnergy(749.5)
            .withSelection(PathSelection.EMPTY.unlock(SrpsPaths.HUNT).select(SrpsPaths.HUNT));
        var changed = state.withProgress(SrpsPaths.HUNT, state.progress(SrpsPaths.HUNT).add(-100));
        for (var path : PathType.values()) if (path != SrpsPaths.HUNT)
            check(changed.progress(path).equals(state.progress(path)), "path_balances_isolated");
        check(changed.progress(SrpsPaths.HUNT).level() == state.progress(SrpsPaths.HUNT).level(), "consumption_preserves_level");
        check(ImaginaryEnergyRecovery.recover(state).imaginaryEnergy() == 750, "energy_cap");
        check(ImaginaryEnergyRecovery.recover(PathState.EMPTY).imaginaryEnergy() == 1, "base_energy_recovery");
        rejects(() -> PathState.EMPTY.withImaginaryEnergy(501));
        rejects(() -> PathState.EMPTY.withMaxImaginaryEnergy(-1));
        check(PathState.CODEC.parse(NbtOps.INSTANCE, PathState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow())
            .getOrThrow().equals(state), "full_state_save");
        var invalidState=new CompoundTag();invalidState.putInt("path_exp",100);
        check(PathState.CODEC.parse(NbtOps.INSTANCE,invalidState).error().isPresent(),"single_balance_schema_rejected");
        for (var value : new PathState[] {PathState.EMPTY, state, changed}) {
            var buffer = Unpooled.buffer();
            try {
                PathState.STREAM_CODEC.encode(buffer, value);
                check(PathState.STREAM_CODEC.decode(buffer).equals(value) && !buffer.isReadable(), "network_round_trip");
            } finally { buffer.release(); }
        }
        var selection = PathSelection.EMPTY.unlock(SrpsPaths.HUNT).unlock(SrpsPaths.DESTRUCTION).select(SrpsPaths.HUNT);
        check(selection.select(SrpsPaths.DESTRUCTION).primary().orElseThrow() == SrpsPaths.DESTRUCTION, "switch_selection");
        check(selection.abandon(SrpsPaths.HUNT).primary().isEmpty(), "abandon_selection");
        rejects(() -> selection.abandon(SrpsPaths.DESTRUCTION));
        rejects(() -> selection.select(SrpsPaths.NIHILITY));
        check(PathRewards.amount(selection, SrpsPaths.HUNT, 100, 100) == 100, "boss_cap_after_multiplier");
        check(PathRewards.amount(selection, SrpsPaths.DESTRUCTION, 0.05, 100) == 0.05, "disabled_primary_does_not_reduce_rewards");
        check(NihilityConversion.output(100) == 50 && NihilityConversion.healthCost(50) == 10, "conversion 100 unit");
        rejects(() -> NihilityConversion.output(20));
        rejects(() -> NihilityConversion.output(100.5));
        rejects(() -> NihilityConversion.output(Double.NaN));
        check(PathCombat.attackMultiplier(1) == 1 && PathCombat.attackMultiplier(5000) == 5, "attack_endpoints");
        check(PathCombat.damageReduction(0) == 0 && PathCombat.damageReduction(8000) == 0.8, "defense_endpoints");
        check(PathCombat.damageReduction(9000)==0.9 && PathCombat.damageReduction(18000)==0.9,"new_defense_cap");
        var history = PathHistory.EMPTY.remember("a", "one").withCounter("ready", 100);
        check(PathHistory.CODEC.parse(NbtOps.INSTANCE, PathHistory.CODEC.encodeStart(NbtOps.INSTANCE, history).getOrThrow())
            .getOrThrow().equals(history), "personal_history");
        System.out.println("path_checks_passed_independent_levels_square_difference_spending_conversion_attributes_nbt_and_network");
        net.luoshu.srps.neoforge.system.path.general.ability.ContentExtensionChecks.run();
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private static void growthChecks() {
        int[][] expected = {
            {60,1800,1500,0,0}, {30,2400,0,0,45}, {90,0,0,0,135},
            {0,0,0,2250,45}, {20,0,6000,600,0}, {0,0,0,450,225},
            {90,1200,0,450,0}, {100,0,2000,600,0}, {60,800,2000,0,60}, {36,720,1800,540,54}
        };
        for (var path : PathType.values()) {
            var wanted = expected[path.ordinal()];
            check(PathGrowth.total(path,100).equals(new PathGrowth.Bonus(wanted[0],wanted[1],wanted[2],wanted[3],wanted[4])),
                "approved full growth for " + path);
            check(PathGrowth.total(path,0).equals(PathGrowth.NONE), "no_growth_at_zero");
            int small = 0;
            for (int level = 1; level <= 100; level++) {
                var delta = PathGrowth.node(path,level);
                if (level % 10 == 0) check(delta.equals(PathGrowth.NONE), "other_milestones_do_not_grant_stats");
                else { small++; check(!delta.equals(PathGrowth.NONE), "small_node_must_grant_stats"); }
                check(PathGrowth.total(path,level-1).add(delta).equals(PathGrowth.total(path,level)), "level_boundary_reward");
            }
            check(small == 90, "exactly_ninety_attribute_nodes");
        }
        var reserve = PathState.EMPTY.withMaxImaginaryEnergy(750).withProgress(SrpsPaths.NIHILITY,new PathProgress(123,100));
        check(reserve.maxImaginaryEnergy()==750, "inactive_path_must_not_grant_capacity");
        var active = reserve.withSelection(PathSelection.EMPTY.unlock(SrpsPaths.NIHILITY).select(SrpsPaths.NIHILITY))
            .withImaginaryEnergy(700);
        check(active.maxImaginaryEnergy()==750 && active.baseMaxImaginaryEnergy()==750, "disabled_path_grants_no_capacity_despite_saved_primary");
        var encoded = PathState.CODEC.encodeStart(NbtOps.INSTANCE,active).getOrThrow();
        var restored = PathState.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow();
        check(restored.equals(active) && restored.maxImaginaryEnergy()==750, "save_reload_does_not_duplicate_capacity");
        var buffer=Unpooled.buffer();
        try {
            PathState.STREAM_CODEC.encode(buffer,active);
            check(PathState.STREAM_CODEC.decode(buffer).equals(active) && !buffer.isReadable(), "active_capacity_network_round_trip");
        } finally { buffer.release(); }
        var abandoned=active.withSelection(active.selection().abandon(SrpsPaths.NIHILITY));
        check(abandoned.maxImaginaryEnergy()==750 && abandoned.imaginaryEnergy()==700, "abandoning_disabled_path_keeps_energy_and_baseline");
        check(active.withProgress(SrpsPaths.NIHILITY,new PathProgress(123,0)).maxImaginaryEnergy()==750, "admin_downgrade_removes_capacity");
        check(active.withMaxImaginaryEnergy(900).maxImaginaryEnergy()==900, "baseline_changes_preserve_growth");

    }
    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException | ArithmeticException expected) { return; }
        throw new AssertionError("invalid_value_accepted");
    }
}
