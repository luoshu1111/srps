package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.network.PathMovementSync;
import net.luoshu.srps.neoforge.registry.*;

import java.util.*;
import net.minecraft.world.phys.*;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.*;
import net.luoshu.srps.neoforge.system.path.general.progression.PathUnlocks;
import net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback;
import net.minecraft.core.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;

public final class PathMovementChecks {
    private static void primaryPathAccess() {
        var paths=PathType.enabledValues();
        var state=PathState.EMPTY;
        for(var path:paths)state=state.withSelection(state.selection().unlock(path))
            .withProgress(path,new PathProgress(625,20));
        for(var path:paths)check(!PathAbilitySources.eligible(state,path),"no_primary_disables_all_circuits");
        for(var primary:paths) {
            state=state.withSelection(state.selection().select(primary));
            for(var path:paths)check(PathAbilitySources.eligible(state,path)==(path==primary && PathAbilitySources.supported(path)),"only_primary_circuit_is_eligible");
            for(var kind:PathAbilityDesign.Kind.availableTypes())for(var candidate:kind.definition().paletteVariants(node(kind))) {
                var owner=candidate.configuration().exclusivePath();
                if(primary==SrpsPaths.HUNT && owner==SrpsPaths.ABUNDANCE || primary==SrpsPaths.ABUNDANCE && owner==SrpsPaths.HUNT) {
                    check(candidate.affinity(primary)==PathNodeAffinities.Status.INCOMPATIBLE,"hunt_abundance_exclusives_are_incompatible");
                    rejects(() -> candidate.configuration().validateAvailable(primary));
                    continue;
                }
                candidate.configuration().validateAvailable(primary);
                if(owner!=null && owner!=primary)check(candidate.affinity(primary)==(primary==SrpsPaths.ERUDITION
                    ?PathNodeAffinities.Status.POOR:PathNodeAffinities.Status.CONFLICT),"foreign_exclusive_affinity_for_every_path");
            }
            for(var trigger:PathAbilityRule.Trigger.availableTypes())check(trigger.available(primary)==(trigger.exclusivePath()==null
                || trigger.exclusivePath()==primary || primary==SrpsPaths.ERUDITION),"trigger_ownership_restrictions_retained");
        }
        state=state.withSelection(state.selection().abandon(state.selection().primary().orElseThrow()));
        for(var path:paths)check(!PathAbilitySources.eligible(state,path),"abandon_disables_all_circuits");
    }

    private static void erudition() {
        var path=SrpsPaths.ERUDITION;
        check(PathAbilitySources.supported(path) && path.definition().growthWeights().equals(List.of(10,10,10,30,30)),"erudition_opens_with_energy_focused_growth");
        for(var kind:PathAbilityDesign.Kind.availableTypes())for(var candidate:kind.definition().paletteVariants(node(kind))) {
            candidate.configuration().validateAvailable(path);
            var expected=candidate.configuration().exclusivePath()!=null && candidate.configuration().exclusivePath()!=path?PathNodeAffinities.Status.POOR:switch(kind.definition().category()) {
                case NUMBER,OPERATOR,JUDGMENT -> PathNodeAffinities.Status.GOOD;
                default -> PathNodeAffinities.Status.POOR;
            };
            check(candidate.affinity(path)==expected,"erudition category and exclusive priority: "+kind);
            double extra=candidate.parameterExtraCost(),adjusted=candidate.cost()-extra;
            double expectedCost=Math.round((adjusted+Math.max(candidate.defaultCost(),adjusted)*expected.extraPercent()/100+extra)*100)/100.0;
            check(candidate.cost(path)==expectedCost,"erudition_uses_shared_affinity_cost");
        }
        for(var trigger:PathAbilityRule.Trigger.availableTypes()) {
            var rule=new PathAbilityRule(trigger,List.of());rule.validateAvailable(path);
            check(trigger.pathParameters(path).isEmpty(),"borrowed_trigger_does_not_inherit_erosion");
        }
        check(!SrpsTriggers.NONE.available(path),"empty_source_remains_unavailable");
        rejects(() -> new PathAbilityRule(SrpsTriggers.HEALTH_CHANGE.instantiate(PathAbilityRule.ChangeDirection.NEGATIVE),List.of()).validateAvailable(path));
        var state=PathUnlocks.apply(
            PathState.EMPTY.withProgress(path,new PathProgress(625,20)));
        check(!PathAbilitySources.eligible(state,path),"secondary_erudition_cannot_trigger");
        var active=state.withSelection(state.selection().select(path));
        check(PathAbilitySources.eligible(active,path),"primary_erudition_can_trigger");
        check(!PathAbilitySources.eligible(active.withProgress(path,new PathProgress(625,19)),path),"primary_still_needs_level_twenty");
        var codec=PathState.CODEC;
        check(codec.parse(NbtOps.INSTANCE,codec.encodeStart(NbtOps.INSTANCE,active).getOrThrow()).getOrThrow().equals(active),"erudition_state_roundtrip");
        var target=node(SELF);var transfer=node(EROSION_TRANSFER);
        var graph=new PathAbilityDesign.Graph(List.of(target,transfer),List.of(new PathAbilityDesign.Edge("root.0",target.id()),new PathAbilityDesign.Edge(target.id(),transfer.id())));
        var feedback=AbilityParameterFeedback.evaluate(graph,target.id(),SrpsTriggers.HEALTH_CHANGE,transfer,true,path);
        check(feedback.required().stream().anyMatch(p -> p.label().equals("srps.parameter.erosion") && !p.available() && !p.optional()),"borrowed_transfer_requires_erosion");
        var generator=node(EX_NIHILO);
        var generatedFlow=new PathNodeFlow();generatedFlow.advance(generator);
        check(!generatedFlow.value && generatedFlow.parameters.equals(List.of(SrpsPaths.EROSION)),"ex_nihilo_provides_only_erosion");
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(generator,node(RATIO),node(STORE))));
        generatedFlow.value=true;generatedFlow.stores=2;generatedFlow.advance(generator);
        check(generatedFlow.value && generatedFlow.stores==2,"ex_nihilo_preserves_upstream_number_and_accumulation_binding");
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),generator,node(RATIO),node(STORE)));
        var reader=node(CURRENT_EROSION);
        reader.kind().definition().validateParameters(reader,List.of());
        reader.kind().definition().validateParameters(reader,generatedFlow.parameters);
        PathAbilityDesign.Graph.validateRoute(List.of(generator,reader,node(RATIO),node(STORE)));
        check(generator.kind().definition().type().outputs().stream().noneMatch(port -> port.type()==PathNodeType.ValueType.NUMBER),"ex_nihilo_has_no_numerical_output_port");
        var mark=node(APPLY_HUNT_MARK);
        graph=new PathAbilityDesign.Graph(List.of(generator,target,transfer,mark),List.of(
            new PathAbilityDesign.Edge("root.0",generator.id()),new PathAbilityDesign.Edge(generator.id(),target.id()),
            new PathAbilityDesign.Edge(target.id(),transfer.id()),new PathAbilityDesign.Edge(target.id(),mark.id())));
        var rules=PathAbilitySourceConfig.EMPTY.with(path,0,new PathAbilityRule(SrpsTriggers.HIT,List.of())).rules(path);
        var mixed=new PathAbilityPresets.Snapshot(graph,rules);
        check(new PathReferencePreset(path,mixed,1).routes.size()==2,"erudition_can_combine_hunt_and_abundance_in_one_graph");
        rejects(() -> new PathReferencePreset(SrpsPaths.HUNT,mixed,1));
        rejects(() -> new PathReferencePreset(SrpsPaths.ABUNDANCE,mixed,1));
        feedback=AbilityParameterFeedback.evaluate(graph,target.id(),SrpsTriggers.HEALTH_CHANGE,transfer,true,path);
        check(feedback.required().stream().allMatch(p -> p.available() || p.optional()),"generated_erosion_satisfies_foreign_transfer");
        var generated=AbilityParameterFeedback.evaluate(graph,"root.0",SrpsTriggers.HEALTH_CHANGE,generator,true,path);
        check(generated.provided().stream().anyMatch(p -> p.label().equals("srps.parameter.erosion") && p.available()),"erosion_output_is_used_by_downstream_nodes");
        check(generated.provided().stream().noneMatch(p -> p.label().equals("srps.parameter.number")),"ex_nihilo_tooltip_has_no_number_output");
        check(generator.configuration().exclusivePath()==path && generator.affinity(path)==PathNodeAffinities.Status.GOOD,"own_processing_node_remains_good");
        var empty=PathAbilityExecution.Frame.empty();var supplied=empty.provideParameters(List.of(SrpsPaths.EROSION));
        check(generator.kind().definition().execute(null,generator,empty)==empty,"ex_nihilo_does_not_create_a_runtime_number");
        var charged=supplied.withValue(7.125).withCharge("stored");
        check(generator.kind().definition().execute(null,generator,charged)==charged,"ex_nihilo_preserves_the_full_runtime_input");
        check(empty.pathParameters().isEmpty() && supplied.withValue(3.0).withTargets(List.of()).withFilters(1).withCharge("x").withDirection(Vec3.ZERO).withPosition(null).withBlock(null).pathParameters().equals(supplied.pathParameters()),"parameters_survive_frame_transformations_without_leaking_to_siblings");
        var totals=new ArrayList<Double>();var settlement=new PathParameterSettlement(List.of(),(parameter,amount) -> totals.add(amount));
        settlement.passed(target,List.of());settlement.passed(generator,List.of());settlement.passed(target,supplied.pathParameters());
        settlement.passed(transfer,supplied.provideParameters(supplied.pathParameters()).pathParameters());settlement.passed(target,List.of());settlement.release();
        check(totals.equals(List.of(2.0)),"only_nodes_after_generation_count_with_no_sibling_leak_or_duplicate_parameter");
    }
    public static void run() {
        erudition();
        primaryPathAccess();
        positionDirections();
        parameterReplacement();
        portDisconnection();
        var phase=node(IGNORE_COLLISION);
        check(phase.kind().definition().category()==PathGraphNode.Category.ACTION,"ignore_collision_is_an_action");
        check(phase.configuration().exclusivePath()==SrpsPaths.TRAILBLAZE,"ignore_collision_belongs_to_trailblaze");
        PathAbilityDesign.Graph.validateRoute(List.of(phase));
        check(phase.initialTarget()==SELF && phase.kind().definition().type().inputs().getFirst().optional(),"ignore_collision_accepts_an_optional_entity_and_defaults_to_self");
        PathAbilityDesign.Graph.validateRoute(List.of(node(SELF),phase,node(SUPPORT)));
        check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,
            PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,phase).getOrThrow()).getOrThrow().equals(phase),"ignore_collision_roundtrip");
        for(var kinds:List.of(List.of(SELF,FILTER,SUPPORT),List.of(SELF,SUPPORT),
            List.of(READ,RATIO,DIRECTION,SELF,FILTER,MOTION),List.of(READ,RATIO,DIRECTION,SELF,MOTION),
            List.of(READ,RATIO,RANGE,FILTER,HARM),List.of(READ,RATIO,DIRECTION,RANGE,MOTION))) {
            var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<kinds.size();i++) {
                nodes.add(PathAbilityDesign.Node.module("n"+i,kinds.get(i),0,0));
                edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"n"+(i-1),"n"+i));
            }
            check(new PathAbilityDesign.Graph(nodes,edges).compile(1).size()==1,"composed result must compile: "+kinds);
        }
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(READ),node(RATIO),node(SELF),node(MOTION))));
        rejects(() -> node(FILTER).withPreset(1000));
        rejects(() -> node(CONSTANT).withPreset(-1));rejects(() -> node(CONSTANT).withPreset(5));rejects(() -> node(CONSTANT).withPreset(1100));
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(READ)));
        rejects(() -> node(RANGE).withPreset(1201));
        var motion=node(MOTION);
        var controls=MOTION.definition().controls(motion);
        check(controls.size()==1 && controls.getFirst() instanceof PathGraphNode.NumberControl,"motion_only_has_strength_control");
        check(MOTION.definition().paletteVariants(motion).equals(List.of(motion)),"motion_has_one_palette_entry");
        for(int tier=1;tier<=PathAbilityDesign.Node.MAX_ACTION_TIER;tier++) {
            var configured=motion.withActionTier(tier);
            int legacyIndex=tier==5?0:tier<5?tier:tier-1;
            check(motion.withPreset(2*legacyIndex).actionTier()==tier && motion.withPreset(2*legacyIndex+1).actionTier()==tier,"legacy_motion_presets_keep_strength");
            check(configured.configuration().exclusivePath()==SrpsPaths.TRAILBLAZE,"all_motion_tiers_share_trailblaze_ownership");
            check(configured.actionTier()==tier,"motion_tier_matches_selection");
            for(var candidatePath:PathType.values()) {
                var heal=node(HEAL).withActionTier(tier);
                check(heal.configuration().exclusivePath()==SrpsPaths.ABUNDANCE,"healing_belongs_to_abundance_at_every_tier");
                if(candidatePath==SrpsPaths.HUNT)rejects(() -> heal.configuration().validateAvailable(candidatePath));
                else heal.configuration().validateAvailable(candidatePath);
                configured.configuration().validateAvailable(candidatePath);
                node(SUPPORT).withActionTier(tier).configuration().validateAvailable(candidatePath);
            }
            check(configured.setting()==tier/10.0 && configured.cost()>=2 && configured.cost()<=11.9,"movement_tiers_retain_refunds_and_an_affordable_maximum");
            var nodes=List.of(node(READ),node(RATIO),node(DIRECTION),node(SELF),configured);
            var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
            var snapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(nodes,edges),Collections.nCopies(5,PathAbilityRule.DEFAULT));
            var path=SrpsPaths.TRAILBLAZE;
            check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"movement_tier_survives_share_roundtrip");
        }
        rejects(() -> motion.withActionTier(0));rejects(() -> motion.withActionTier(11));rejects(() -> motion.withPreset(20));
        var path=SrpsPaths.TRAILBLAZE;
        check(PathNodeAffinities.Status.POOR.extraPercent()==30,"poor_affinity_adds_thirty_percent");
        check(PathNodeAffinities.Status.CONFLICT.extraPercent()==80,"conflict_affinity_adds_eighty_percent");
        try(var affinity=PathNodeAffinities.register(path,"tier-check",PathNodeAffinities.Status.CONFLICT,n -> n.kind()==MOTION)) {
            check(Math.abs(motion.withActionTier(9).cost(path)-11.83)<1e-8,"tier_fee_is_not_multiplied_by_affinity_penalty");
        } catch(Exception error) {throw new AssertionError(error);}
        check(node(RATIO).withPreset(2000).setting()==2,"amplification_reaches_200_percent");
        check(node(RANGE).withRange(new PathAbilityDesign.RangeSettings(8,true,false)).setting()==8,"range_reaches_eight_blocks");
        check(node(RANGE).withRange(new PathAbilityDesign.RangeSettings(60,true,false)).setting()==8,"oversized_range_is_capped_without_losing_saved_nodes");
        check(node(RANGE).withRange(new PathAbilityDesign.RangeSettings(.01,false,true)).setting()==.01,"positive_fractional_radius_is_retained");
        for(double invalid:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY})rejects(() -> new PathAbilityDesign.RangeSettings(invalid,false,true));
        rejects(() -> new PathAbilityRule(SrpsTriggers.MOVE,List.of()).validateAvailable(SrpsPaths.HUNT));
        var state=new PathAbilityCircuitState();state.cooldown("a",10);state.clear();
        check(!state.ready("a",29) && state.ready("a",30) && state.ready("b",10),"independent_cooldown_survives_editing");
        check(state.accumulate("charge",12,10,2)==12,"charge_retains_overflow");
        check(state.charge("charge",210)==0,"charge_expires_after_200_ticks");
        var shared=new PathAbilityCircuitState();
        var abundance=SrpsPaths.ABUNDANCE;
        var trailblaze=SrpsPaths.TRAILBLAZE;
        shared.activate(abundance);shared.accumulate("same",2,10);shared.cooldown("same",10);
        check(!shared.count("same",2),"first_abundance_count_waits");
        shared.activate(trailblaze);
        check(shared.charge("same",10)==0 && shared.ready("same",10) && !shared.count("same",2),"paths_isolate_identical_node_ids");
        shared.accumulate("same",5,10);
        shared.activate(abundance);
        check(shared.charge("same",10)==2 && !shared.ready("same",10) && shared.count("same",2),"other_path_events_preserve_runtime_state");
        shared.clearPath(trailblaze);
        check(shared.charge("same",10)==2,"editing_another_path_preserves_charge");
        var encoded=PathAbilityCircuitState.CODEC.encodeStart(NbtOps.INSTANCE,shared).getOrThrow();
        var restored=PathAbilityCircuitState.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow();
        restored.activate(abundance);check(!restored.ready("same",10),"path_cooldown_survives_reload");
        restored.activate(trailblaze);check(restored.ready("same",10),"reloaded_cooldown_stays_isolated");
        shared.activate(trailblaze);
        check(shared.charge("same",10)==0 && !shared.count("same",2),"editing_clears_only_changed_path");
        var segment=new PathAbilityMovement.Segment(new AABB(0,0,0,1,2,1),new Vec3(4,0,0));
        check(PathAbilityMovement.intersects(segment,new AABB(2,0,0,3,2,1)),"fast_movement_detects_crossed_entity");
        check(!PathAbilityMovement.intersects(segment,new AABB(2,0,2,3,2,3)),"nearby_entity_is_not_a_collision");
        var diagonal=new PathAbilityMovement.Segment(new AABB(0,0,0,1,1,1),new Vec3(4,0,4));
        check(!PathAbilityMovement.intersects(diagonal,new AABB(0,0,3,1,1,4)),"swept_aabb_alone_is_insufficient");
        check(!PathAbilityMovement.finite(new Vec3(Double.NaN,0,0)),"reject_non_finite_movement");
        var impulse=new PathMovementSync.Impulse(.01,0,-.02);
        var downward=new PathMovementSync.Impulse(0,-2,0,true);
        check(downward.apply(new Vec3(0,-.424,0)).equals(new Vec3(0,-2,0)),"set_downward_velocity_uses_absolute_client_target");
        check(downward.apply(new Vec3(0,4,0)).equals(new Vec3(0,-2,0)),"set_downward_velocity_cancels_upward_flight");
        check(impulse.then(downward).equals(downward),"later_assignment_replaces_earlier_impulse");
        check(downward.then(new PathMovementSync.Impulse(0,.5,0)).apply(new Vec3(0,4,0)).equals(new Vec3(0,-1.5,0)),"impulse_after_assignment_adds_to_assigned_velocity");
        var current=new Vec3(-.2,-.0784,.1);
        check(impulse.apply(current).distanceTo(new Vec3(-.19,-.0784,.08))<1e-10,"relative_impulse_preserves_gravity_and_newer_controls");
        check(Math.abs(new PathMovementSync.Impulse(.1,0,0).apply(new Vec3(1.99,0,0)).length()-2.09)<1e-10,"client_does_not_cap_impulses");
        check(new PathMovementSync.Impulse(.1,0,0).apply(new Vec3(3,0,0)).equals(new Vec3(3.1,0,0)),"do_not_erase_faster_vanilla_flight_or_knockback");
        var buffer=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),RegistryAccess.EMPTY);
        try {
            PathMovementSync.Impulse.CODEC.encode(buffer,impulse);
            check(PathMovementSync.Impulse.CODEC.decode(buffer).equals(impulse),"relative_impulse_network_roundtrip");
            PathMovementSync.Impulse.CODEC.encode(buffer,downward);
            check(PathMovementSync.Impulse.CODEC.decode(buffer).equals(downward),"absolute_velocity_network_roundtrip");
        } finally {buffer.release();}
        rejects(() -> new PathMovementSync.Impulse(Double.NaN,0,0));
        check(new PathMovementSync.Impulse(20,20,0).apply(Vec3.ZERO).equals(new Vec3(20,20,0)),"large_impulse_is_not_truncated");
        check(node(READ).affinity(SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.GOOD,"speed_has_movement_affinity");
        check(node(READ).withPreset(1).affinity(SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.POOR,"health_is_not_movement_affinity");
        for(var kind:List.of(DIRECTION,SNEAKING,SPRINTING,JUMPING,FILTER))
            check(node(kind).affinity(abundance)==PathNodeAffinities.Status.POOR,"abundance_movement_affinity_is_poor");
        check(node(READ).affinity(abundance)==PathNodeAffinities.Status.POOR,"abundance_speed_reading_is_poor");
        check(node(READ).withPreset(1).affinity(abundance)==PathNodeAffinities.Status.GOOD,"health_reading_retains_good_affinity");
        for(var kind:List.of(RATIO,COUNT,STORE,CONSTANT)) {
            var math=node(kind);
            check(math.affinity(abundance)==PathNodeAffinities.Status.POOR,"abundance_mathematics_affinity_is_poor");
            check(Math.abs(math.cost(abundance)-Math.round(math.cost()*1.3*100)/100.0)<1e-8,"default_mathematics_fee_adds_thirty_percent");
        }
        check(node(EVENT_VALUE).affinity(abundance)==PathNodeAffinities.Status.POOR,"generic_event_value_has_no_life_affinity");
        for(var kind:List.of(DIRECTION,EVENT_VALUE,READ,CONSTANT,RANDOM_DECIMAL,RATIO,COUNT,STORE))
            for(var candidate:kind.definition().paletteVariants(node(kind))) {
                check(candidate.affinity(SrpsPaths.PRESERVATION)==PathNodeAffinities.Status.POOR,"preservation_rejects_directions_and_numbers");
                check(!PathNodeAffinities.paths(candidate).contains(SrpsPaths.PRESERVATION),"preservation_numbers_excluded_from_good_affinity");
                check(candidate.cost(SrpsPaths.PRESERVATION)==Math.round((candidate.cost()+Math.max(candidate.defaultCost(),candidate.cost()-candidate.parameterExtraCost())*.3)*100)/100.0,
                    "preservation_numbers_apply_poor_affinity_cost");
            }
        var decimal=(net.luoshu.srps.neoforge.system.path.content.RandomNode)RANDOM_DECIMAL.definition();
        check(decimal.configure(node(RANDOM_DECIMAL),true).affinity(SrpsPaths.PRESERVATION)==PathNodeAffinities.Status.POOR,"preservation_rejects_random_direction");
        for(var kind:List.of(HARM,ENTITY_BLOCK,BLOCK_RANGE,AMBER_CREATE,AMBER_GROWTH,AMBER_STATE))
            check(node(kind).affinity(SrpsPaths.PRESERVATION)==PathNodeAffinities.Status.POOR,"preservation_rejects_damage_and_blocks");
        for(var kind:List.of(HARM,ENTITY_BLOCK,BLOCK_RANGE,RANDOM_DECIMAL,WAIT_TRIGGER))
            check(node(kind).affinity(abundance)==PathNodeAffinities.Status.POOR,"abundance_rejects_non_life_nodes");
        for(var kind:List.of(SELF,OTHER,RANGE,ENTITY_POSITION,HEAL,CONDENSATION,CURRENT_EROSION,EROSION_TRANSFER))
            check(node(kind).affinity(abundance)==PathNodeAffinities.Status.GOOD,"abundance_accepts_life_nodes");
        var entityFilter=(net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode)ENTITY_TYPE_FILTER.definition();
        for(int type=0;type<3;type++)for(var lifePath:List.of(SrpsPaths.PRESERVATION,abundance)) {
            var filtered=entityFilter.configure(node(ENTITY_TYPE_FILTER),type);
            check(filtered.affinity(lifePath)==(type==2?PathNodeAffinities.Status.POOR:PathNodeAffinities.Status.GOOD),"life_affinity_tracks_entity_filter_mode");
            check(PathNodeAffinities.paths(filtered).contains(lifePath)==(type!=2),"life_affinity_filter_matches_status");
        }
        for(var kind:List.of(RANDOM_INTEGER,RANDOM_DECIMAL)) {
            var random=(net.luoshu.srps.neoforge.system.path.content.RandomNode)kind.definition();
            for(boolean direction:List.of(false,true))check(random.configure(node(kind),direction).affinity(SrpsPaths.ELATION)==PathNodeAffinities.Status.GOOD,"elation_accepts_random_numbers_and_directions");
        }
        check(node(MOTION).withPreset(1).affinity(abundance)==PathNodeAffinities.Status.CONFLICT,"legacy_motion_preset_retains_exclusive_ownership");
        for(var kind:List.of(MOTION,SUPPORT))
            check(node(kind).affinity(abundance)==PathNodeAffinities.Status.CONFLICT,"exclusive_movement_overrides_poor_affinity");
        check(node(HEAL).affinity(trailblaze)==PathNodeAffinities.Status.CONFLICT,"foreign_exclusive_node_cannot_show_good_affinity");
        check(node(HEAL).affinity(abundance)==PathNodeAffinities.Status.GOOD,"owner_retains_good_affinity");
        check(PathNodeAffinities.Status.INCOMPATIBLE.color()==0xFF6464,"incompatible_affinity_is_red");
        System.out.println("movement_checks_passed_compositions_parameter_bounds_swept_contacts_and_independent_cooldowns");
    }
    private static void positionDirections() {
        var destination=node(DIRECTION).withPreset(6);
        var horizontal=node(DIRECTION).withPreset(2);
        var reverse=node(DIRECTION).withPreset(5);
        var definition=DIRECTION.definition();
        var flow=new PathNodeFlow();
        var look=node(DIRECTION).withPreset(1);
        check(definition.requirements(look,flow,SrpsTriggers.BLOCK_INTERACT,true,true).stream().anyMatch(requirement -> requirement.label().equals("srps.parameter.entities") && requirement.optional() && !requirement.available()),"look_direction_accepts_optional_entity_input");
        var entityFlow=new PathNodeFlow();entityFlow.advance(node(OTHER));
        check(definition.requirements(look,entityFlow,SrpsTriggers.HIT,true,true).stream().anyMatch(requirement -> requirement.label().equals("srps.parameter.entities") && requirement.available()),"look_direction_recognizes_upstream_entities");
        rejects(() -> definition.validateSource(destination,flow,SrpsTriggers.HIT));
        definition.validateSource(destination,flow,SrpsTriggers.BLOCK_INTERACT);
        definition.advance(destination,flow);
        definition.validateSource(reverse,flow,SrpsTriggers.HIT);
        definition.validateSource(horizontal,flow,SrpsTriggers.HIT);
        check(flow.copy().positionalDirection,"branches_retain_positional_direction_validation");
        definition.advance(horizontal,flow);definition.advance(reverse,flow);
        check(flow.positionalDirection,"horizontal_and_reverse_preserve_positional_direction");
        definition.advance(node(DIRECTION).withPreset(1),flow);
        check(!flow.positionalDirection,"explicit_look_direction_replaces_positional_direction");
        definition.validateSource(reverse,flow,SrpsTriggers.HIT);
        definition.advance(reverse,flow);
        check(flow.direction && !flow.positionalDirection,"reversing_fixed_direction_does_not_make_it_positional");
        rejects(() -> definition.validateSource(reverse,new PathNodeFlow(),SrpsTriggers.HIT));
        definition.validateSource(reverse,new PathNodeFlow(),SrpsTriggers.MOVE);
        rejects(() -> definition.validateSource(horizontal,flow,SrpsTriggers.HIT));
        var center=new Vec3(10,6,10);
        var input=PathAbilityExecution.Frame.empty().withPosition(new PathPositionParameter(center,Optional.empty()));
        check(destination.execute(null,PathAbilityExecution.Frame.empty())==null,"missing_position_does_not_invent_a_direction");
        var toward=destination.execute(null,input);
        var radialReverse=reverse.execute(null,toward);
        check(radialReverse.motionDirection().resolve(new Vec3(8,4,10)).distanceTo(new Vec3(-2,-2,0))<1e-10,"reverse_stacks_directly_on_target_position_direction");
        check(radialReverse.position().equals(input.position()),"reverse_preserves_the_upstream_position_parameter");
        var fixed=input.withDirection(new Vec3(0,1,0)).withValue(3.0);
        var fixedReverse=reverse.execute(null,fixed);
        check(fixedReverse.direction().distanceTo(new Vec3(0,-1,0))<1e-10 && fixedReverse.value()==3.0,"reverse_stacks_on_fixed_direction_and_preserves_other_parameters");
        check(reverse.execute(null,fixedReverse).direction().equals(fixed.direction()) && fixed.direction().y==1,"two_fixed_reversals_cancel_without_mutating_sibling_frames");
        check(!input.hasDirection() && !node(CONSTANT).execute(null,input).hasDirection(),"ordinary_nodes_preserve_missing_direction_for_movement_fallback");
        check(reverse.execute(null,input.withDirection(Vec3.ZERO)).hasDirection(),"explicit_zero_direction_remains_provided_rather_than_using_movement_fallback");
        check(toward.motionDirection().resolve(new Vec3(8,4,10)).equals(new Vec3(2,2,0)),"west_target_moves_east_and_up");
        check(toward.motionDirection().resolve(new Vec3(12,4,10)).equals(new Vec3(-2,2,0)),"east_target_moves_west_and_up");
        check(toward.motionDirection().resolve(center).lengthSqr()==0,"coincident_target_has_no_direction");
        var away=reverse.execute(null,horizontal.execute(null,toward));
        check(away.motionDirection().resolve(new Vec3(8,4,10)).distanceTo(new Vec3(-2,0,0))<1e-10,"horizontal_repulsion_points_away_from_center");
        check(away.motionDirection().resolve(new Vec3(10,4,10)).lengthSqr()==0,"horizontal_coincident_target_has_no_direction");
        check(reverse.execute(null,away).motionDirection().resolve(new Vec3(8,4,10)).equals(new Vec3(2,0,0)),"two_reversals_cancel");
        check(toward.motionDirection().resolve(new Vec3(8,4,10)).equals(new Vec3(2,2,0)),"sibling_transformations_do_not_mutate_the_original");
        check(node(CONSTANT).execute(null,away).motionDirection().equals(away.motionDirection()),"ordinary_nodes_preserve_positional_directions");
        check(away.withPosition(new PathPositionParameter(Vec3.ZERO,Optional.empty())).motionDirection().equals(away.motionDirection()),"later_position_writes_do_not_retarget_an_existing_direction");
        check(!away.withDirection(new Vec3(0,1,0)).motionDirection().positional(),"fixed_directions_clear_positional_transforms");
        rejects(() -> PathDirectionParameter.toward(new Vec3(Double.NaN,0,0)));
        for(int preset=0;preset<=6;preset++) {
            var configured=node(DIRECTION).withPreset(preset);
            var json=JsonParser.parseString("{\"kind\":\"direction\",\"id\":\"direction\",\"x\":0,\"y\":0,\"preset\":"+preset+"}");
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow().equals(configured),"legacy_direction_fields_retain_preset_identity");
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,configured).getOrThrow();
            check(encoded.equals(json),"direction_writes_the_existing_fields_without_migration");
            check(configured.cost()==1,"direction_modes_preserve_base_cost");
            check(definition.consumes(configured,"srps.parameter.entities")== (preset==1),"only_look_direction_reads_entity_input");
            check(definition.stacks(configured,"srps.parameter.direction")== (preset==5) && !definition.stacks(configured,"srps.parameter.position"),"only_reverse_registers_direction_stacking");
        }
        rejects(() -> destination.withPreset(7));
        var nodes=List.of(node(ENTITY_POSITION),node(RANGE),destination,horizontal.relocated("horizontal",0,0),reverse.relocated("reverse",0,0),node(MOTION));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var graph=new PathAbilityDesign.Graph(nodes,edges);
        check(graph.compile(1).size()==1,"position_and_transformed_direction_compose_with_range_motion");
        var snapshot=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,PathAbilityRule.DEFAULT));
        var path=SrpsPaths.TRAILBLAZE;
        check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"position_direction_survives_srps2_share");
    }
    private static void parameterReplacement() {
        for(var provider:List.of(CONSTANT,READ,EVENT_VALUE)) {
            var flow=new PathNodeFlow();
            for(var step:List.of(node(CONSTANT),node(RATIO),node(STORE),node(SELF),node(provider)))step.kind().definition().advance(step,flow);
            check(flow.value && flow.stores==0 && flow.target==SELF,"new_numbers_reset_accumulation_tracking_and_preserve_targets");
            RATIO.definition().advance(node(RATIO),flow);STORE.definition().advance(node(STORE),flow);
        }
        for(var provider:List.of(SELF,OTHER,RANGE)) {
            var flow=new PathNodeFlow();
            for(var step:List.of(node(CONSTANT),node(SELF),node(provider)))step.kind().definition().advance(step,flow);
            check(flow.target==provider && flow.value,"new_target_selectors_replace_targets_and_preserve_numbers");
        }
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(OTHER),node(SELF),node(HARM))));
        PathAbilityDesign.Graph.validateRoute(List.of(node(SELF),node(OTHER),node(HARM)));
        rejects(() -> EVENT_VALUE.definition().validateSource(node(EVENT_VALUE),new PathNodeFlow(),SrpsTriggers.MOVE));
        rejects(() -> OTHER.definition().validateSource(node(OTHER),new PathNodeFlow(),SrpsTriggers.BLOCK_PLACE));
        var nodes=List.of(node(CONSTANT).withPreset(4),node(TRANSFIGURE),node(IGNORE_COLLISION),node(DIRECTION).withPreset(1),
            node(CONSTANT).withPreset(2).relocated("replacement",0,0),node(RATIO),node(MOTION));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        var flow=new PathNodeFlow();
        for(int i=0;i<nodes.size();i++) {
            var step=nodes.get(i);step.kind().definition().validateSource(step,flow,SrpsTriggers.BLOCK_PLACE);step.kind().definition().advance(step,flow);
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),step.id()));
        }
        var graph=new PathAbilityDesign.Graph(nodes,edges);
        check(graph.compile(1).size()==3,"transfigure_and_phasing_can_use_an_earlier_constant_while_motion_uses_a_later_one");
        var snapshot=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.BLOCK_PLACE,List.of())));
        var path=SrpsPaths.TRAILBLAZE;
        check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"replacement_graph_survives_sharing");
        var block=new PathBlockParameter(new BlockPos(3,4,5));
        var input=PathAbilityExecution.Frame.empty().withBlock(block).withDirection(new Vec3(0,1,0)).withFilters(2).withCharge("old_charge");
        var earlier=node(CONSTANT).withPreset(4).execute(null,input).withCharge("old_charge");
        var later=node(CONSTANT).withPreset(2).execute(null,earlier);
        check(earlier.value()==5 && earlier.charge().equals("old_charge"),"replacement_does_not_mutate_upstream_or_sibling_frames");
        check(later.value()==3 && later.charge()==null,"new_number_replaces_value_without_consuming_an_unrelated_old_accumulator");
        check(later.block().equals(block) && later.position().equals(input.position()) && later.motionDirection().equals(input.motionDirection()) && later.filters()==2,
            "number_replacement_preserves_other_parameters");
        var scaled=node(RATIO).withPreset(1250).execute(null,later);
        check(Math.abs(scaled.value()-1.5)<1e-8,"ratio_uses_the_replacement_number");
        var rescaled=node(RATIO).withPreset(0).execute(null,scaled);
        check(Math.abs(rescaled.value()-.3)<1e-8 && scaled.value()==1.5,"later_ratios_use_the_latest_result_without_changing_earlier_frames");
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(RATIO),node(RATIO),node(STORE),node(RATIO),node(HEAL)));
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(HEAL),node(RATIO),node(HEAL)));
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(STORE),node(HEAL)));
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(RATIO))));
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(STORE))));
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(STORE),node(RATIO),node(STORE))));
        var down=node(DIRECTION).withPreset(4).execute(null,scaled);
        check(down.direction().equals(new Vec3(0,-1,0)) && down.value().equals(scaled.value()),"direction_replacement_preserves_the_number");
    }
    private static void portDisconnection() {
        var nodes=List.of(node(CONSTANT),node(COUNT),node(SELF),node(HEAL));
        var edges=List.of(new PathAbilityDesign.Edge("root.0",nodes.get(0).id()),
            new PathAbilityDesign.Edge(nodes.get(0).id(),nodes.get(1).id()),new PathAbilityDesign.Edge(nodes.get(0).id(),nodes.get(2).id()),
            new PathAbilityDesign.Edge(nodes.get(1).id(),nodes.get(3).id()));
        var graph=new PathAbilityDesign.Graph(nodes,edges);
        var input=graph.withoutConnections(nodes.get(1).id(),false);
        var single=graph.withoutConnection(edges.get(1));
        check(single.equals(input),"confirming_one_highlighted_edge_preserves_the_other_output_branch");
        rejects(() -> single.withoutConnection(edges.get(1)));
        rejects(() -> graph.withoutConnection(new PathAbilityDesign.Edge("root.1",nodes.get(1).id())));
        check(input.nodes().equals(nodes) && input.edges().equals(List.of(edges.get(0),edges.get(2),edges.get(3))),
            "disconnecting_an_input_preserves_nodes_sibling_wires_and_downstream_wires");
        var output=graph.withoutConnections(nodes.get(0).id(),true);
        check(output.nodes().equals(nodes) && output.edges().equals(List.of(edges.get(0),edges.get(3))),
            "disconnecting_an_output_removes_both_branches_at_that_port_only");
        var root=graph.withoutConnections("root.0",true);
        check(root.nodes().equals(nodes) && root.edges().equals(edges.subList(1,4)),"disconnecting_a_root_port_preserves_the_detached_subgraph");
        check(graph.withoutConnections(nodes.get(3).id(),true).equals(graph),"an_empty_output_does_not_change_the_graph");
        check(graph.edges().equals(edges),"disconnecting_ports_preserves_the_original_history_snapshot");
        for(var detached:List.of(input,output,root))detached.compile(1);
    }
    private static PathAbilityDesign.Node node(PathAbilityDesign.Kind kind) {return PathAbilityDesign.Node.module(kind.getSerializedName(),kind,0,0);}
    private static void check(boolean success,String message) {if(!success)throw new AssertionError(message);}
    private static void rejects(Runnable action) {
        try {action.run();}catch(IllegalArgumentException expected) {return;}
        throw new AssertionError("expected_invalid_movement_graph_or_parameter");
    }
}
