package net.luoshu.srps.neoforge.system.path.abundance;

import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.nbt.*;
import net.luoshu.srps.neoforge.network.ErosionPossessionSync;
import net.luoshu.srps.neoforge.system.path.content.CondensationNode;
import net.minecraft.util.Mth;

public final class ErosionChecks {
    public static void run() {
        var particleBudget=new ErosionParticles.Budget();
        check(particleBudget.take(10,3)==3 && particleBudget.take(10,3)==1 && particleBudget.take(10,3)==0,
            "crowded_erosion_effects_share_a_per_viewer_tick_budget");
        check(particleBudget.take(11,3)==3 && new ErosionParticles.Budget().take(11,3)==3,
            "effect_budgets_reset_each_tick_and_remain_independent_for_different_viewers");
        var pursuit=new ErosionPossession.AttackProgress();
        var unreachable=UUID.randomUUID();var alternative=UUID.randomUUID();
        pursuit.target(unreachable);
        for(int tick=1;tick<100;tick++) {
            pursuit.tick();check(pursuit.available(unreachable) && !pursuit.decay(),"keep_the_locked_target_during_its_grace_period");
        }
        pursuit.tick();check(!pursuit.available(unreachable) && pursuit.available(alternative),"skip_an_unreachable_target_after_five_seconds");
        pursuit.target(alternative);
        for(int tick=101;tick<200;tick++) {pursuit.tick();check(!pursuit.decay(),"switching_targets_retains_the_original_decay_deadline");}
        pursuit.tick();check(pursuit.decay() && !pursuit.available(alternative),"ten_seconds_without_a_hit_starts_decay_despite_retargeting");
        pursuit.target(null);
        for(int tick=201;tick<=300;tick++) {pursuit.tick();check(pursuit.decay()==(tick%20==0),"no_target_still_loses_health_once_each_second");}
        check(pursuit.available(unreachable) && !pursuit.available(alternative),"each_skipped_target_has_its_own_ten_second_retry_delay");
        pursuit.target(unreachable);pursuit.hit();check(!pursuit.decay(),"a_successful_hit_immediately_stops_decay");
        for(int tick=1;tick<=240;tick++) {
            pursuit.tick();
            if(tick%40==0)pursuit.hit();
            check(pursuit.available(unreachable) && !pursuit.decay(),"regular_hits_preserve_the_target_and_prevent_decay");
        }
        pursuit.target(null);
        for(int tick=1;tick<200;tick++) {pursuit.tick();check(!pursuit.decay(),"successful_hits_restart_the_full_decay_grace_period");}
        pursuit.tick();check(pursuit.decay(),"decay_resumes_after_another_ten_seconds_without_a_hit");
        double[] boundaries={0,349.99,350,649.99,650,999.99,1000};int[] cooldowns={1200,1200,600,600,300,300,200};
        for(int i=0;i<boundaries.length;i++)near(CondensationNode.cooldownTicks(new ErosionState(boundaries[i],0)),cooldowns[i]);
        near(CondensationNode.cooldownTicks(new ErosionState(200,0,true)),200);
        var cooldownState=new PathAbilityCircuitState();cooldownState.activate(SrpsPaths.ABUNDANCE);cooldownState.cooldown("summon",100,1200);
        cooldownState.clear();cooldownState.clearPath(SrpsPaths.ABUNDANCE);
        var savedCooldown=PathAbilityCircuitState.CODEC.parse(NbtOps.INSTANCE,PathAbilityCircuitState.CODEC.encodeStart(NbtOps.INSTANCE,cooldownState).getOrThrow()).getOrThrow();
        savedCooldown.activate(SrpsPaths.ABUNDANCE);
        check(!savedCooldown.ready("summon",1299) && savedCooldown.ready("summon",1300) && savedCooldown.ready("other",100),"summon_cooldown_survives_runtime_clear_and_saving_with_an_exact_boundary_and_independent_nodes");
        var erosionNumber=new PathAbilityDesign.Node("erosion_number",SrpsAbilityNodes.CURRENT_EROSION,0,0);
        check(erosionNumber.configuration().exclusivePath()==SrpsPaths.ABUNDANCE && erosionNumber.kind().definition().category()==PathGraphNode.Category.NUMBER,"erosion_reader_is_an_abundance_numeric_node");
        check(!erosionNumber.kind().definition().configurable() && !erosionNumber.kind().terminal(),"erosion_reader_is_a_fixed_registrar");
        check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,erosionNumber).getOrThrow()).getOrThrow().equals(erosionNumber),"erosion_reader_survives_saving");
        var numberFlow=new PathNodeFlow();numberFlow.stores=1;erosionNumber.kind().definition().advance(erosionNumber,numberFlow);
        check(numberFlow.value && numberFlow.stores==0,"fresh_erosion_number_replaces_accumulation_binding");
        var condensation=new PathAbilityDesign.Node("condensation",SrpsAbilityNodes.CONDENSATION,0,0);
        check(condensation.configuration().exclusivePath()==SrpsPaths.ABUNDANCE,"condensation_is_abundance_exclusive");
        check(condensation.kind().definition().category()==PathGraphNode.Category.ACTION,"condensation_belongs_to_the_existing_action_category");
        check(condensation.affinity(SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.CONFLICT,"condensation_conflicts_with_other_paths");
        for(int tier=1;tier<=5;tier++) {
            var node=condensation.withActionTier(tier);near(node.setting(),tier);near(node.cost(),4+2*(tier-1));
            near(node.kind().definition().tier(node).current(),tier);
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,node).getOrThrow()).getOrThrow().equals(node),"summon_tiers_survive_save_and_load");
        }
        for(int tier:new int[]{0,6}) {
            boolean invalid=false;try {condensation.withActionTier(tier);}catch(IllegalArgumentException expected) {invalid=true;}
            check(invalid,"summon_tier_bounds_are_enforced");
        }
        var summonFlow=new PathNodeFlow();condensation.kind().definition().advance(condensation,summonFlow);
        check(summonFlow.target==SrpsAbilityNodes.CONDENSATION && !summonFlow.value,"summons_supply_entities_without_overwriting_the_number");
        check(ErosionParticles.interval(0,false)==0 && ErosionParticles.count(0,false)==0,"zero_erosion_has_no_effects");
        check(ErosionParticles.interval(.01,false)==80 && ErosionParticles.interval(349.99,false)==80 && ErosionParticles.count(.01,false)==2,"stage_one_plays_two_effects_every_four_seconds");
        check(ErosionParticles.interval(350,false)==80 && ErosionParticles.interval(649.99,false)==80 && ErosionParticles.count(350,false)==4,"stage_two_plays_four_effects_every_four_seconds");
        check(ErosionParticles.interval(650,false)==40 && ErosionParticles.interval(999.99,false)==40 && ErosionParticles.count(650,false)==3,"stage_three_plays_three_effects_every_two_seconds");
        check(ErosionParticles.interval(1000,false)==20 && ErosionParticles.interval(1,true)==20 && ErosionParticles.count(1,true)==3,"terminal_erosion_plays_three_effects_each_second_even_after_withdrawal");
        double[] mobPoints={0,.01,19.99,20,79.99,80,99.99,100};
        int[] intervals={0,80,80,80,80,40,40,20},counts={0,2,2,4,4,3,3,3};
        for(int i=0;i<mobPoints.length;i++) {
            int stage=MobErosion.stage(mobPoints[i]);
            check(ErosionParticles.interval(stage)==intervals[i] && ErosionParticles.count(stage)==counts[i],"mob_photon_timing_and_counts_follow_mob_thresholds");
        }
        var transfer=new PathAbilityDesign.Node("transfer",SrpsAbilityNodes.EROSION_TRANSFER,0,0);
        near(transfer.setting(),.1);check(transfer.configuration().exclusivePath()==SrpsPaths.ABUNDANCE,"transfer_belongs_only_to_abundance");
        check(transfer.affinity(SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.CONFLICT,"transfer_conflicts_with_other_paths");
        double[] ratios={-.4,.1,.2,.4,.6,.8,1,1.2,1.4,1.6};
        for(int tier=1;tier<=10;tier++) {
            var node=transfer.withActionTier(tier);near(node.setting(),ratios[tier-1]);
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,node).getOrThrow()).getOrThrow().equals(node),"transfer_tiers_persist");
            check(node.cost()<=12,"transfer_maximum_tier_fits_a_mature_interface");
        }
        var missing=new PathNodeFlow();boolean rejected=false;
        try {transfer.kind().definition().advance(transfer,missing);}catch(IllegalArgumentException expected) {rejected=true;}
        check(rejected,"transfer_requires_an_entity");
        missing.target=SrpsAbilityNodes.OTHER;transfer.kind().definition().advance(transfer,missing);
        check(missing.value && missing.position && missing.target==SrpsAbilityNodes.EROSION_TRANSFER,"transfer_provides_number_position_and_entity");
        near(MobErosion.aggression(19.99,false,false),0);near(MobErosion.aggression(20,false,false),3);
        near(MobErosion.aggression(39.99,false,false),3);near(MobErosion.aggression(39.99,true,false),0);
        near(MobErosion.aggression(40,false,false),1);near(MobErosion.aggression(40,true,false),1);near(MobErosion.aggression(40,false,true),0);
        near(MobErosion.aggression(80,false,false),2);near(MobErosion.aggression(80,true,false),2);
        check(MobErosion.speedModifier(79.99)<0 && MobErosion.speedModifier(80)>0,"80_points_reverses_the_speed_penalty");
        var redirected=new ArrayList<Double>();var otherSettlement=new ArrayList<Double>();
        var redirect=new PathParameterSettlement(List.of(SrpsPaths.EROSION),0,SrpsTriggers.IMAGINARY_ENERGY_HIT,(parameter,points) -> otherSettlement.add(points));
        var sink=redirect.redirect(SrpsPaths.EROSION.id(),() -> redirected::add);
        check(redirect.redirect(SrpsPaths.EROSION.id(),() -> points -> {throw new AssertionError("duplicate_redirect");})==sink,"one_handler_per_activation_parameter");
        redirect.passed(transfer);redirect.retain();redirect.release();check(redirected.isEmpty(),"redirect_waits_for_delayed_branches");
        near(redirect.totalAfter(SrpsPaths.EROSION,transfer),0.2);
        redirect.passed(transfer);redirect.release();check(redirected.equals(List.of(0.2)) && otherSettlement.isEmpty(),"redirect_settles_discounted_erosion_once");
        var pose=new ErosionPossessionSync(0,0,0,179,0);
        var target=new ErosionPossessionSync(3,0,0,-179,0);
        var first=pose.interpolate(target,1.0/3);
        near(first.x(),1);check(first.yaw()>179 && first.yaw()<181,"camera_crosses_the_angle_boundary_by_the_shortest_arc");
        var second=first.interpolate(target,.5);var third=second.interpolate(target,1);
        near(second.x(),2);near(third.x(),3);near(Mth.wrapDegrees(third.yaw()-target.yaw()),0);
        near(third.interpolate(target,1).x(),3);
        near(SrpsPaths.EROSION.sourcePoints(20),0);near(SrpsPaths.EROSION.sourcePoints(100),0);
        var fixed=ErosionState.EMPTY.withLevel(20);near(fixed.points(),6.45);near(fixed.levelBase(),6.45);
        check(fixed.withLevel(20)==fixed,"same_level_never_adds_its_base_twice");
        var raised=fixed.withLevel(50);near(raised.points(),30.04);near(raised.levelBase(),30.04);
        near(ErosionState.EMPTY.withLevel(100).points(),200);
        var maxLevel=ErosionState.EMPTY.withLevel(100);
        near(maxLevel.activePoints(Long.MAX_VALUE),200);
        var resting=new ErosionState(600,20,false,0,0,1,200);
        near(resting.activePoints(19),600);near(resting.activePoints(20),200);near(resting.points(),600);
        var middleEarly=AbundanceErosion.curve(maxLevel.activePoints(0));
        check(middleEarly.attackBonus()>.7 && middleEarly.speedLoss()<.04 && middleEarly.healingLoss()<.07,"max_level_alone_grants_the_middle_of_the_early_stage");
        double priorIncrement=0;
        for(int level=1;level<=100;level++) {
            double increment=AbundanceErosion.fixedBase(level)-AbundanceErosion.fixedBase(level-1);
            check(increment+.011>=priorIncrement,"exponential_level_increments_grow_despite_rounding_to_cents");priorIncrement=increment;
        }
        var baseline=new ErosionState(150,0,false,0,0,1,50);
        var rebased=baseline.withLevel(50);near(rebased.points(),130.04);near(rebased.points()-rebased.levelBase(),100);
        check(rebased.withLevel(50)==rebased,"rebalancing_the_old_linear_base_preserves_node_accumulation_exactly_once");
        near(rebased.withLevel(60).points()-rebased.withLevel(60).levelBase(),100);
        var grown=new ArrayList<Double>();
        new PathParameterSettlement(List.of(SrpsPaths.EROSION),100,SrpsTriggers.HIT,(parameter,points) -> grown.add(points)).release();
        check(grown.isEmpty(),"level_base_is_never_charged_as_activation_workload");
        var heal=new PathAbilityDesign.Node("heal",SrpsAbilityNodes.HEAL,0,0);
        var energyHit=new PathParameterSettlement(List.of(SrpsPaths.EROSION),100,SrpsTriggers.IMAGINARY_ENERGY_HIT,(parameter,points) -> grown.add(points));
        energyHit.passed(heal.withActionTier(3));energyHit.release();near(grown.getFirst(),0.05);
        for(int tier=1;tier<=10;tier++)near(AbundanceErosion.contribution(heal.withActionTier(tier)),tier<5?(tier-1)/4.0:tier-4);
        near(AbundanceErosion.contribution(new PathAbilityDesign.Node("constant",SrpsAbilityNodes.CONSTANT,0,0,19)),1);
        var totals=new ArrayList<Double>();
        var settlement=new PathParameterSettlement(List.of(SrpsPaths.EROSION),(parameter,points) -> totals.add(points));
        settlement.passed(heal.withActionTier(8));settlement.retain();settlement.retain();settlement.release();
        check(totals.isEmpty(),"synchronous_completion_waits_for_both_delayed_branches");
        settlement.passed(heal.withActionTier(3));settlement.release();check(totals.isEmpty(),"first_delayed_branch_cannot_settle_early");
        settlement.passed(heal);settlement.release();near(totals.getFirst(),5.5);
        var state=new PathAbilityCircuitState();var canceled=new ArrayList<Double>();
        var cancellation=new PathParameterSettlement(List.of(SrpsPaths.EROSION),(parameter,points) -> canceled.add(points));
        cancellation.passed(heal);cancellation.retain();cancellation.release();
        state.defer(SrpsPaths.ABUNDANCE,0,100,() -> {},cancellation::release);state.clearPath(SrpsPaths.ABUNDANCE);state.clear();
        check(canceled.equals(List.of(1.0)),"canceling_delayed_work_settles_passed_nodes_exactly_once");
        double previousAttack=0,previousSpeed=0,previousHealing=0;
        for(int points=0;points<=1000;points++) {
            var curve=AbundanceErosion.curve(points);
            check(curve.attackBonus()>=previousAttack && curve.speedLoss()>=previousSpeed && curve.healingLoss()>=previousHealing,"curves_are_monotonic");
            check(curve.attackBonus()<=.85 && curve.speedLoss()<.55 && curve.healingLoss()<.8 && curve.durationTicks()<=800,"finite_gameplay_bounds");
            previousAttack=curve.attackBonus();previousSpeed=curve.speedLoss();previousHealing=curve.healingLoss();
        }
        var early=AbundanceErosion.curve(50);check(early.attackBonus()>.3 && early.speedLoss()<.001 && early.healingLoss()<.002,"early_lifetime_erosion_is_mainly_beneficial");
        var late=AbundanceErosion.curve(700);check(late.attackBonus()>.84 && late.speedLoss()>.4 && late.healingLoss()>.6,"sustained_overload_carries_meaningful_penalties");
        var fresh=AbundanceErosion.accumulate(ErosionState.EMPTY,13.5,1,100);
        near(fresh.points(),213.5);near(fresh.workload(),13.5);
        near(AbundanceErosion.accumulate(ErosionState.EMPTY.withMultiplier(10),13.5,1,100).points()-200,(fresh.points()-200)*10);
        near(AbundanceErosion.accumulate(ErosionState.EMPTY.withMultiplier(0),13.5,1,100).points(),200);
        near(AbundanceErosion.accumulate(fresh,0,2,100).points(),fresh.points());
        var low=new ErosionState(200,0,false,0,0,1,AbundanceErosion.fixedBase(20));
        var high=new ErosionState(200,0,false,0,0,1,200);
        near(AbundanceErosion.accumulate(low,13.5,1,20).points(),AbundanceErosion.accumulate(high,13.5,1,100).points());
        check(fresh.workloadAt(1201)<fresh.workload(),"recent_workload_recovers_while_lifetime_points_remain");
        var busy=new ErosionState(200,0,false,100000,0,1,200);
        near(AbundanceErosion.accumulate(busy,13.5,1,100).points(),fresh.points());
        near(AbundanceErosion.accumulate(ErosionState.EMPTY,13.5,12000,100).points(),fresh.points());
        var crossing=AbundanceErosion.accumulate(new ErosionState(349,0,false,0,0,1,200),2,1,100);
        near(crossing.points(),351);
        var paused=AbundanceErosion.accumulate(new ErosionState(500,0,false,0,0,0,200),13.5,1,100);
        near(paused.points(),500);
        for(double raw:new double[]{1,2,13.5}) {
            var accumulated=ErosionState.EMPTY;int casts=0;
            while(!accumulated.terminal()) {casts++;accumulated=AbundanceErosion.accumulate(accumulated,raw,casts*200L,100);}
            check(casts==(int)Math.ceil(800/raw),"normal_use_reaches_terminal_after_its_node_count_without_a_rate_threshold");
            System.out.printf(Locale.ROOT,"Normal use %.2f node points per cast: terminal after %d casts%n",raw,casts);
        }
        for(long level:new long[]{20,50,100}) {
            var progress=ErosionState.EMPTY;int casts=0;
            while(!progress.terminal()) {casts++;progress=AbundanceErosion.accumulate(progress,13.5,casts*200L,level);}
            check(casts==(int)Math.ceil((1000-AbundanceErosion.fixedBase(level))/13.5),"only_the_exponential_level_base_changes_the_required_node_count");
        }
        var fiveInterfaces=ErosionState.EMPTY;int ticks=0;
        while(!fiveInterfaces.terminal() && ticks<200) {
            ticks++;
            for(int root=0;root<5;root++)fiveInterfaces=AbundanceErosion.accumulate(fiveInterfaces,(ticks-1)%20==0?2:1,ticks,100);
        }
        check(fiveInterfaces.terminal() && ticks==152,"five_interfaces_are_counted_directly_even_during_frequent_triggers");
        near(AbundanceErosion.accumulate(ErosionState.EMPTY,Double.MAX_VALUE,1,100).points(),1000);
        var saved=new ErosionState(14.5,600);
        check(ErosionState.CODEC.parse(NbtOps.INSTANCE,ErosionState.CODEC.encodeStart(NbtOps.INSTANCE,saved).getOrThrow()).getOrThrow().equals(saved),"erosion_round_trips_through_nbt");
        check(saved.at(600)==saved && saved.activePoints(599)==14.5 && saved.activePoints(600)==0,"only_active_effects_expire_lifetime_points_remain");
        var legacy=new CompoundTag();legacy.putDouble("points",150);legacy.putLong("expires",600);legacy.putDouble("workload",36000);
        var migrated=ErosionState.CODEC.parse(NbtOps.INSTANCE,legacy).getOrThrow().withLevel(100);
        near(migrated.points(),350);near(migrated.levelBase(),200);near(migrated.workload(),0);
        check(migrated.withLevel(100)==migrated,"legacy_points_acquire_the_fixed_base_once_without_converting_old_trigger_pressure_into_node_overload");
        var terminal=new ErosionState(1000,1,true,3600,1,10,200);
        check(terminal.at(Long.MAX_VALUE)==terminal && terminal.remaining(1000)==Long.MAX_VALUE,"terminal_erosion_never_expires");
        check(ErosionState.CODEC.parse(NbtOps.INSTANCE,ErosionState.CODEC.encodeStart(NbtOps.INSTANCE,terminal).getOrThrow()).getOrThrow().equals(terminal),"terminal_state_survives_saving");
        near(AbundanceErosion.healthAfter(10,6,20,80),6);near(AbundanceErosion.healthAfter(0,20,20,80),20);
        near(AbundanceErosion.healthAfter(10,1000,20,80),10+10*(1-AbundanceErosion.curve(80).healingLoss()));
        near(AbundanceErosion.healthAfter(10,12,20,0),12);
        for(double points:new double[]{1,10,50,100,200,350,650,900}) {
            var curve=AbundanceErosion.curve(points);
            System.out.printf(Locale.ROOT,"Erosion %.1f: attack +%.2f%%, speed -%.2f%%, healing -%.2f%%, %.2fs%n",
                points,curve.attackBonus()*100,curve.speedLoss()*100,curve.healingLoss()*100,curve.durationTicks()/20.0);
        }
    }
    private static void near(double actual,double expected) {check(Math.abs(actual-expected)<.00001,"Expected "+expected+", got "+actual);}
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
