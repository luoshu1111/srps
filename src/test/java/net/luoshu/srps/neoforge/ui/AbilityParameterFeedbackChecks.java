package net.luoshu.srps.neoforge.ui;

import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback;

import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Kind;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule.Trigger;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.content.EntityPositionNode;

public final class AbilityParameterFeedbackChecks {
    public static void run() {
        pathParameters();
        imaginaryEnergyParameters();
        int limit=PathAbilityConfig.nodeLimit();
        var longKinds=new Kind[limit];Arrays.fill(longKinds,SrpsAbilityNodes.COUNT);
        longKinds[0]=SrpsAbilityNodes.CONSTANT;longKinds[limit-1]=SrpsAbilityNodes.HEAL;
        var longRoute=chain(longKinds);
        check(feedback(longRoute,0,SrpsTriggers.HIT).provided().getFirst().available(),"numeric_use_is_traced_past_eight_nodes");
        check(longRoute.compile(1).getFirst().steps().size()==limit,"a_route_can_use_the_whole_graph_capacity");
        check(feedback(longRoute,limit-1,SrpsTriggers.HIT).required().stream().anyMatch(p -> p.label().equals("srps.parameter.number") && p.available()),"long_route_keeps_its_numeric_input");
        var snapshot=new PathAbilityPresets.Snapshot(longRoute,
            Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.HIT,List.of())));
        var sharePath=SrpsPaths.ABUNDANCE;
        check(PathAbilityPresets.unshare(sharePath,
            PathAbilityPresets.share(sharePath,snapshot)).equals(snapshot),"long_routes_survive_sharing");
        longKinds[limit-1]=SrpsAbilityNodes.COUNT;
        check(chain(longKinds).compile(1).isEmpty(),"unfinished_routes_are_valid_without_forcing_another_action");
        var oversized=Arrays.copyOf(longKinds,limit+1);oversized[limit]=SrpsAbilityNodes.HEAL;
        try {chain(oversized).validateSize(PathAbilityDesign.Graph.EMPTY,limit,PathAbilityConfig.edgeLimit());throw new AssertionError("graph_capacity_must_remain_enforced");}
        catch(IllegalArgumentException expected) {}
        for(var kinds:List.of(
            new Kind[]{SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.HEAL},
            new Kind[]{SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.HEAL,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.HEAL},
            new Kind[]{SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.STORE,SrpsAbilityNodes.HEAL},
            new Kind[]{SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.STORE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.HEAL})) {
            var inherited=chain(kinds);
            check(feedback(inherited,2,SrpsTriggers.HIT).required().getFirst().available(),"latest_numeric_output_remains_a_valid_input_without_redefining_it");
            check(!inherited.compile(1).isEmpty(),"numeric_processing_chains_compile_without_a_replacement_provider");
            check(feedback(inherited,3,SrpsTriggers.HIT).required().stream().anyMatch(p -> p.label().equals("srps.parameter.number") && p.available()),
                "downstream_actions_inherit_the_processed_number");
        }
        var linked=chain(SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.HEAL);
        var erosionNumber=chain(SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.CURRENT_EROSION,SrpsAbilityNodes.HEAL);
        check(!feedback(erosionNumber,0,SrpsTriggers.HIT).provided().getFirst().available()
            && feedback(erosionNumber,1,SrpsTriggers.HIT).provided().getFirst().available(),"erosion_reader_replaces_the_previous_number_and_feeds_actions");
        for(var providerKind:List.of(SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.READ,SrpsAbilityNodes.EVENT_VALUE)) {
            var trigger=providerKind==SrpsAbilityNodes.READ?SrpsTriggers.MOVE:SrpsTriggers.HIT;
            var replacement=chain(SrpsAbilityNodes.CONSTANT,providerKind,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.HEAL);
            check(!feedback(replacement,0,trigger).provided().getFirst().available(),"overwritten_number_is_not_used_downstream");
            check(feedback(replacement,1,trigger).provided().getFirst().available(),"replacement_number_can_be_scaled_downstream");
            var actual=chain(SrpsAbilityNodes.HEAL,providerKind,SrpsAbilityNodes.HEAL);
            check(!feedback(actual,0,trigger).provided().get(1).available(),"overwritten_actual_effect_number_is_not_used_downstream");
        }
        for(var providerKind:List.of(SrpsAbilityNodes.SELF,SrpsAbilityNodes.OTHER,SrpsAbilityNodes.RANGE)) {
            var replacement=chain(SrpsAbilityNodes.SELF,providerKind,SrpsAbilityNodes.HEAL);
            check(!feedback(replacement,0,SrpsTriggers.HIT).provided().getFirst().available(),"overwritten_targets_are_not_used_downstream");
            check(feedback(replacement,1,SrpsTriggers.HIT).provided().getFirst().available(),"replacement_targets_are_used_downstream");
        }
        var positionReplacement=chain(SrpsAbilityNodes.ENTITY_POSITION,SrpsAbilityNodes.ENTITY_POSITION,SrpsAbilityNodes.RANGE,SrpsAbilityNodes.HEAL);
        var summons=chain(SrpsAbilityNodes.ENTITY_POSITION,SrpsAbilityNodes.CONDENSATION,SrpsAbilityNodes.EROSION_TRANSFER);
        check(feedback(summons,0,SrpsTriggers.HIT).provided().getFirst().available(),"condensation_consumes_the_upstream_position");
        check(feedback(summons,1,SrpsTriggers.HIT).required().stream().anyMatch(p -> p.label().equals("srps.parameter.position") && p.optional() && p.available()),"summon_position_is_optional_and_recognizes_upstream_data");
        check(feedback(summons,1,SrpsTriggers.HIT).provided().getFirst().available(),"summons_provide_entities_to_downstream_transfer");
        var unpositioned=chain(SrpsAbilityNodes.CONDENSATION);
        check(feedback(unpositioned,0,SrpsTriggers.HIT).required().stream().anyMatch(p -> p.label().equals("srps.parameter.position") && p.status().equals("optional")),"missing_summon_position_uses_the_optional_default");
        check(feedback(unpositioned,0,SrpsTriggers.BLOCK_PLACE).required().stream().anyMatch(p -> p.label().equals("srps.parameter.position") && p.available()),"summons_can_use_a_trigger_position");
        check(!feedback(positionReplacement,0,SrpsTriggers.HIT).provided().getFirst().available()
            && feedback(positionReplacement,1,SrpsTriggers.HIT).provided().getFirst().available(),"range_uses_the_latest_position");
        var blockReplacement=chain(SrpsAbilityNodes.ENTITY_BLOCK,SrpsAbilityNodes.ENTITY_BLOCK,SrpsAbilityNodes.TRANSFIGURE);
        check(feedback(blockReplacement,0,SrpsTriggers.HIT).provided().stream().noneMatch(AbilityParameterFeedback.Parameter::available)
            && feedback(blockReplacement,1,SrpsTriggers.HIT).provided().get(1).available(),"transfigure_uses_the_latest_block");
        var timedReplacement=chain(SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.TRANSFIGURE,SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.IGNORE_COLLISION);
        check(feedback(timedReplacement,0,SrpsTriggers.BLOCK_PLACE).provided().getFirst().available()
            && feedback(timedReplacement,2,SrpsTriggers.BLOCK_PLACE).provided().getFirst().available(),"each_action_uses_the_number_available_at_its_own_step");
        var provider=linked.nodes().getFirst();
        var reversedEdges=linked.edges().reversed();
        var disconnected=new PathAbilityDesign.Graph(linked.nodes(),List.of(reversedEdges.getFirst()));
        check(!AbilityParameterFeedback.evaluate(disconnected,null,SrpsTriggers.MOVE,provider,true).provided().getFirst().available(),"downstream_first_connection_stays_gray_until_the_root_is_linked");
        var moved=new PathAbilityDesign.Graph(List.of(provider.relocated(provider.id(),120,80),linked.nodes().getLast()),reversedEdges);
        check(AbilityParameterFeedback.evaluate(moved,"root.0",SrpsTriggers.MOVE,provider,true).provided().getFirst().available(),"moved_provider_turns_green_after_upstream_connection_regardless_of_edge_order");
        check(AbilityParameterFeedback.evaluate(linked,"root.0",SrpsTriggers.MOVE,provider,true).provided().equals(
            AbilityParameterFeedback.evaluate(moved,"root.0",SrpsTriggers.MOVE,provider,true).provided()),"position_and_connection_order_do_not_change_output_feedback");
        check(!AbilityParameterFeedback.evaluate(linked,"root.0",SrpsTriggers.MOVE,provider.withPreset(2),true).provided().getFirst().available(),"uninstalled_parameter_preview_stays_gray");
        var healthValue=feedback(chain(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.HEAL),0,SrpsTriggers.HEALTH_CHANGE);
        check(healthValue.required().getFirst().label().equals("srps.srps_triggers.text_4") && healthValue.required().getFirst().available(),"health_trigger_provides_change_value");
        var healthEntity=feedback(chain(SrpsAbilityNodes.OTHER,SrpsAbilityNodes.HEAL),0,SrpsTriggers.HEALTH_CHANGE);
        check(healthEntity.required().get(1).label().equals("srps.parameter.entities") && healthEntity.provided().getFirst().available(),"health_trigger_provides_event_entity");
        var positioned=chain(SrpsAbilityNodes.SELF,SrpsAbilityNodes.ENTITY_POSITION,SrpsAbilityNodes.RANGE,SrpsAbilityNodes.ENTITY_TYPE_FILTER,SrpsAbilityNodes.HEAL);
        var position=positioned.nodes().get(1);
        var selfPosition=((EntityPositionNode)position.kind().definition()).configure(position,true);
        check(feedback(positioned,1,SrpsTriggers.HIT).required().stream().anyMatch(p -> p.label().equals("srps.parameter.entities") && p.available()),
            "target_first_position_uses_upstream_entities");
        check(AbilityParameterFeedback.evaluate(positioned,"n0",SrpsTriggers.HIT,selfPosition,true).required().stream().noneMatch(p -> p.label().equals("srps.parameter.entities")),
            "self_position_has_no_target_input");
        check(!positioned.compile(1).isEmpty(),"position_enables_selecting_a_new_range_around_an_existing_target");
        check(feedback(positioned,1,SrpsTriggers.HIT).provided().getFirst().available(),"position_is_used_by_downstream_range");
        check(feedback(positioned,2,SrpsTriggers.HIT).required().stream().anyMatch(p -> p.label().equals("srps.parameter.position") && p.available() && p.optional()),"range_accepts_optional_upstream_position");
        for(var blockTrigger:List.of(SrpsTriggers.BLOCK_INTERACT,SrpsTriggers.BLOCK_BREAK,SrpsTriggers.BLOCK_PLACE)) {
            var range=feedback(chain(SrpsAbilityNodes.RANGE,SrpsAbilityNodes.HEAL),0,blockTrigger);
            check(range.required().stream().anyMatch(p -> p.label().equals("srps.parameter.position") && p.available()),"block_triggers_provide_range_position");
            for(var path:PathType.values())check(blockTrigger.available(path),"block_triggers_are_common");
            check(blockTrigger.groupChoices().size()==3 && blockTrigger.icon().equals(SrpsTriggers.BLOCK_INTERACT.icon()),"block_triggers_share_one_icon_and_three_options");
        }
        check(!feedback(chain(SrpsAbilityNodes.ENTITY_TYPE_FILTER,SrpsAbilityNodes.HEAL),0,SrpsTriggers.HIT).required().get(1).available(),"type_filter_requires_targets");
        var environment=chain(SrpsAbilityNodes.RANGE,SrpsAbilityNodes.FILTER,SrpsAbilityNodes.HARM);
        var filterInputs=feedback(environment,1,SrpsTriggers.MOVE).required();
        check(filterInputs.equals(AbilityParameterFeedback.parameters(true,"srps.parameter.entities"))
            && feedback(environment,1,SrpsTriggers.MOVE).provided().getFirst().available(),"environment_filter_uses_selected_targets");
        check(feedback(environment,1,SrpsTriggers.HIT).provided().getFirst().available(),"environment_filter_accepts_hit");

        check(new AbilityParameterFeedback.Parameter("srps.parameter.number",true,true).status().equals("valid"),"present_optional_input_is_green");
        check(new AbilityParameterFeedback.Parameter("srps.parameter.number",false,false).status().equals("missing"),"missing_required_input_is_red");
        check(new AbilityParameterFeedback.Parameter("srps.parameter.number",false,true).status().equals("optional"),"missing_optional_input_is_gray");
        var empty=PathAbilityDesign.Graph.EMPTY;
        for(var kind:List.of(SrpsAbilityNodes.SNEAKING,SrpsAbilityNodes.SPRINTING,SrpsAbilityNodes.JUMPING)) {
            var judgment=feedback(chain(kind,SrpsAbilityNodes.HEAL),0,SrpsTriggers.MOVE);
            check(judgment.required().getFirst().available() && judgment.provided().getFirst().available(),"judgments_consume_and_provide_flow");
            check(judgment.provided().getFirst().label().equals("srps.parameter.flow"),"judgments_do_not_invent_numeric_output");
            check(feedback(chain(SrpsAbilityNodes.CONSTANT,kind,SrpsAbilityNodes.HEAL),0,SrpsTriggers.HIT).provided().getFirst().available(),"judgments_preserve_upstream_numbers");
        }
        for(var trigger:List.of(SrpsTriggers.HIT,SrpsTriggers.HURT,SrpsTriggers.MOVE,SrpsTriggers.HEALTH_CHANGE)) {
            var constant=feedback(chain(SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.HEAL),0,trigger);
            check(constant.required().getFirst().label().equals("srps.parameter.flow") && constant.required().getFirst().available(),"constant_only_requires_a_trigger");
            check(constant.provided().getFirst().available(),"constant_provides_a_number_for_every_trigger");
        }
        var value=new PathAbilityDesign.Node("value",SrpsAbilityNodes.EVENT_VALUE,0,0);
        check(!AbilityParameterFeedback.evaluate(empty,null,SrpsTriggers.HIT,value,true).required().getFirst().available(),"disconnected_input_is_missing");
        check(!AbilityParameterFeedback.evaluate(empty,"root.0",SrpsTriggers.MOVE,value,true).required().getFirst().available(),"movement_cannot_supply_damage");
        check(AbilityParameterFeedback.evaluate(empty,"root.0",SrpsTriggers.HIT,value,true).required().getFirst().available(),"damage_trigger_supplies_event_value");
        check(AbilityParameterFeedback.evaluate(empty,"root.0",SrpsTriggers.HIT,value,true).provided().getFirst().status().equals("optional"),"uninstalled_output_is_gray_even_with_legal_input");
        var graph=chain(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.SELF);
        var heal=new PathAbilityDesign.Node("result",SrpsAbilityNodes.HEAL,0,0);
        var ready=AbilityParameterFeedback.evaluate(graph,"n2",SrpsTriggers.HIT,heal,true);
        check(ready.required().stream().allMatch(AbilityParameterFeedback.Parameter::available),"valid_upstream_inputs_are_green");
        check(ready.provided().stream().allMatch(p -> p.status().equals("optional") && !p.optional()),"unused_output_is_gray_without_an_optional_label");
        check(!AbilityParameterFeedback.evaluate(graph,"n2",SrpsTriggers.HIT,heal,false).required().getLast().available(),"empty_energy_is_red");
        var harm=new PathAbilityDesign.Node("result",SrpsAbilityNodes.HARM,0,0);
        check(!AbilityParameterFeedback.evaluate(graph,"n2",SrpsTriggers.HIT,harm,true).required().get(1).available(),"self_is_not_a_legal_harm_target");
        var raw=AbilityParameterFeedback.evaluate(chain(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.SELF),"n1",SrpsTriggers.HIT,heal,true);
        check(raw.required().getFirst().available(),"raw_number_overrides_the_action_default");
        var defaults=AbilityParameterFeedback.evaluate(empty,"root.0",SrpsTriggers.HIT,heal,true);
        check(defaults.required().getFirst().optional() && defaults.required().get(1).optional(),"number_and_target_can_use_initial_parameters");
        check(defaults.required().stream().allMatch(p -> p.available() || p.optional()),"missing_optional_parameters_do_not_block_an_action");
        var afterAction=AbilityParameterFeedback.evaluate(chain(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL),"n3",SrpsTriggers.HIT,heal,true);
        check(afterAction.required().getFirst().available() && afterAction.required().get(1).available(),"actions_replace_the_number_and_retain_upstream_targets");
        var transferChain=chain(SrpsAbilityNodes.RANGE,SrpsAbilityNodes.HEAL,SrpsAbilityNodes.EROSION_TRANSFER);
        check(transferChain.compile(1).size()==2,"range_heal_and_erosion_transfer_compile_as_connected_actions");
        check(feedback(transferChain,2,SrpsTriggers.HIT).required().stream().allMatch(p -> p.available() || p.optional()),"transfer_sees_range_targets_through_healing");
        for(var kind:List.of(SrpsAbilityNodes.HEAL,SrpsAbilityNodes.HARM,SrpsAbilityNodes.MOTION,SrpsAbilityNodes.SUPPORT)) {
            var action=new PathAbilityDesign.Node("action",kind,0,0);
            var flow=new PathNodeFlow();
            flow.target=SrpsAbilityNodes.RANGE;flow.direction=true;flow.position=true;flow.block=true;flow.positionalDirection=true;flow.stores=1;
            kind.definition().advance(action,flow);
            check(flow.target==SrpsAbilityNodes.RANGE && flow.direction && flow.position && flow.block && flow.positionalDirection,"every_built_in_action_preserves_unrelated_upstream_parameters");
            check(flow.value && flow.stores==0 && kind.definition().overwrites(action,"srps.parameter.number") && kind.definition().overwrites(action,"srps.parameter.result_number")
                && !kind.definition().overwrites(action,"srps.parameter.entities"),"only_actual_output_replaces_the_numeric_slot_and_consumed_charge");
            var implicit=new PathNodeFlow();implicit.direction=true;
            kind.definition().advance(action,implicit);check(implicit.target==null,"local_action_fallback_does_not_invent_an_upstream_target");
        }
        var inheritedSelf=chain(SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL,SrpsAbilityNodes.HARM);
        check(feedback(inheritedSelf,2,SrpsTriggers.HIT).required().stream().anyMatch(p -> p.label().equals("srps.parameter.entities") && !p.available()),"retained_self_target_still_rejects_self_harm");
        var motion=new PathAbilityDesign.Node("result",SrpsAbilityNodes.MOTION,0,0);
        check(!AbilityParameterFeedback.evaluate(graph,"n2",SrpsTriggers.HIT,motion,true).required().get(1).available(),"motion_needs_explicit_direction");
        var direction=new PathAbilityDesign.Node("direction",SrpsAbilityNodes.DIRECTION,0,0);
        var positionDirection=direction.withPreset(6);
        var missingPosition=AbilityParameterFeedback.evaluate(empty,"root.0",SrpsTriggers.HIT,positionDirection,true);
        check(missingPosition.required().stream().anyMatch(p -> p.label().equals("srps.parameter.position") && !p.available() && !p.optional()),"position_direction_has_a_mandatory_position_input");
        var blockPosition=AbilityParameterFeedback.evaluate(empty,"root.0",SrpsTriggers.BLOCK_INTERACT,positionDirection,true);
        check(blockPosition.required().stream().allMatch(AbilityParameterFeedback.Parameter::available),"position_direction_accepts_trigger_position");
        var radialNodes=List.of(new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0),positionDirection,
            direction.withPreset(2).relocated("horizontal",0,0),direction.withPreset(5).relocated("reverse",0,0),motion);
        var radialEdges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<radialNodes.size();i++)radialEdges.add(new PathAbilityDesign.Edge(i==0?"root.0":radialNodes.get(i-1).id(),radialNodes.get(i).id()));
        var radial=new PathAbilityDesign.Graph(radialNodes,radialEdges);
        for(int i=0;i<4;i++)check(feedback(radial,i,SrpsTriggers.HIT).provided().getFirst().available(),"position_and_direction_transforms_show_actual_downstream_consumption");
        for(int i=0;i<4;i++)check(feedback(radial,i,SrpsTriggers.HIT).provided().getFirst().stacked()==(i==3),"only_reverse_shows_the_stacking_arrow");
        var directPosition=new PathAbilityDesign.Graph(List.of(positionDirection,motion),List.of(
            new PathAbilityDesign.Edge("root.0",positionDirection.id()),new PathAbilityDesign.Edge(positionDirection.id(),motion.id())));
        var positionRule=new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT,List.of());
        check(AbilityParameterFeedback.triggerParameters(directPosition,"root.0",positionRule,true).stream().anyMatch(p -> p.label().equals("srps.parameter.position") && p.available()),"trigger_position_is_consumed_by_target_direction");
        var oldReverseNodes=List.of(direction.withPreset(1),direction.withPreset(5).relocated("reverse",0,0),motion);
        var oldReverse=new PathAbilityDesign.Graph(oldReverseNodes,List.of(new PathAbilityDesign.Edge("root.0","direction"),
            new PathAbilityDesign.Edge("direction","reverse"),new PathAbilityDesign.Edge("reverse","result")));
        check(feedback(oldReverse,0,SrpsTriggers.HIT).provided().getFirst().available(),"reverse_consumes_upstream_fixed_direction_without_a_movement_trigger");
        check(feedback(oldReverse,1,SrpsTriggers.HIT).required().stream().allMatch(AbilityParameterFeedback.Parameter::available),"reverse_requires_the_available_upstream_direction");
        var reversePreview=AbilityParameterFeedback.evaluate(empty,null,SrpsTriggers.MOVE,direction.withPreset(5),true);
        check(reversePreview.provided().getFirst().stacked() && !reversePreview.provided().getFirst().available(),"stacking_marker_describes_registration_even_for_an_unused_palette_preview");
        check(!AbilityParameterFeedback.evaluate(empty,null,SrpsTriggers.MOVE,direction,true).provided().getFirst().stacked(),"changing_back_to_replacement_removes_stacking_marker");
        var moveRule=new PathAbilityRule(SrpsTriggers.MOVE,List.of());
        check(AbilityParameterFeedback.triggerParameters(oldReverse,"root.0",moveRule,true).stream().noneMatch(p -> p.label().equals("srps.srps_triggers.text_9") && p.available()),"stacked_reverse_no_longer_reads_trigger_motion");
        check(!AbilityParameterFeedback.evaluate(empty,"root.0",SrpsTriggers.HIT,direction,true).required().getFirst().available(),"movement_direction_needs_movement_trigger");
        check(AbilityParameterFeedback.evaluate(empty,"root.0",SrpsTriggers.HIT,direction.withPreset(1),true).required().getFirst().available(),"look_direction_accepts_damage_trigger");
        var invalid=AbilityParameterFeedback.evaluate(chain(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO),"n1",SrpsTriggers.MOVE,heal,true);
        check(!invalid.required().getFirst().available(),"invalid_upstream_source_cannot_supply_a_number");
        var flowOnly=feedback(chain(SrpsAbilityNodes.HEAL,SrpsAbilityNodes.COUNT),0,SrpsTriggers.MOVE);
        check(flowOnly.provided().getFirst().available() && flowOnly.provided().get(1).status().equals("optional"),"flow_use_does_not_mark_the_action_number_as_used");
        check(feedback(chain(SrpsAbilityNodes.READ,SrpsAbilityNodes.COUNT,SrpsAbilityNodes.HEAL),0,SrpsTriggers.MOVE).provided().getFirst().available(),"number_use_passes_through_a_non_consuming_node");
        check(feedback(chain(SrpsAbilityNodes.HEAL,SrpsAbilityNodes.COUNT,SrpsAbilityNodes.HEAL),0,SrpsTriggers.MOVE).provided().stream().allMatch(AbilityParameterFeedback.Parameter::available),"later_action_uses_both_flow_and_actual_number");
        check(feedback(chain(SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL),0,SrpsTriggers.MOVE).provided().getFirst().available(),"healing_consumes_explicit_target");
        check(!feedback(chain(SrpsAbilityNodes.SELF,SrpsAbilityNodes.HARM),0,SrpsTriggers.MOVE).provided().getFirst().available(),"invalid_downstream_target_stays_gray");
        check(!feedback(chain(SrpsAbilityNodes.READ,SrpsAbilityNodes.HARM),0,SrpsTriggers.MOVE).provided().getFirst().available(),"missing_default_opponent_cannot_consume_output");
        var overwritten=chain(SrpsAbilityNodes.DIRECTION,SrpsAbilityNodes.DIRECTION,SrpsAbilityNodes.SELF,SrpsAbilityNodes.MOTION);
        check(!feedback(overwritten,0,SrpsTriggers.MOVE).provided().getFirst().available(),"overwritten_direction_is_not_used");
        check(feedback(overwritten,1,SrpsTriggers.MOVE).provided().getFirst().available(),"replacement_direction_is_used_by_motion");
        check(!feedback(chain(SrpsAbilityNodes.READ),0,SrpsTriggers.MOVE).provided().getFirst().available(),"installed_output_without_downstream_use_is_gray");
        var branching=chain(SrpsAbilityNodes.READ,SrpsAbilityNodes.COUNT,SrpsAbilityNodes.HEAL);
        branching=new PathAbilityDesign.Graph(branching.nodes(),List.of(new PathAbilityDesign.Edge("root.0","n0"),new PathAbilityDesign.Edge("n0","n1"),new PathAbilityDesign.Edge("n0","n2")));
        check(feedback(branching,0,SrpsTriggers.MOVE).provided().getFirst().available(),"any_consuming_branch_makes_the_provided_number_green");
        check(!feedback(chain(SrpsAbilityNodes.READ,SrpsAbilityNodes.HEAL),0,SrpsTriggers.HIT).provided().getFirst().available(),"invalid_provider_cannot_show_used_output");
        check(!AbilityParameterFeedback.providedParameters(false,"srps.parameter.flow").getFirst().optional(),"unused_condition_output_is_not_labeled_optional");
        check(!AbilityParameterFeedback.usesTrigger(empty,"root.0",SrpsTriggers.MOVE),"condition_with_no_downstream_use_is_gray");
        check(AbilityParameterFeedback.usesTrigger(chain(SrpsAbilityNodes.HEAL),"root.0",SrpsTriggers.MOVE),"condition_supplies_trigger_to_a_connected_action");
        var blockRule=new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT,List.of());
        var unused=AbilityParameterFeedback.triggerParameters(empty,"root.0",blockRule,true);
        check(unused.stream().allMatch(p -> p.status().equals("optional") && p.provided() && !p.optional()),"unused_trigger_outputs_are_gray_without_optional_suffix");
        var usedPosition=AbilityParameterFeedback.triggerParameters(chain(SrpsAbilityNodes.RANGE,SrpsAbilityNodes.HEAL),"root.0",blockRule,true);
        check(usedPosition.get(0).available() && usedPosition.get(1).available() && !usedPosition.get(2).available(),"trigger_and_position_are_used_but_raw_block_is_not");
        var overwrittenPosition=AbilityParameterFeedback.triggerParameters(chain(SrpsAbilityNodes.ENTITY_POSITION,SrpsAbilityNodes.RANGE,SrpsAbilityNodes.HEAL),"root.0",blockRule,true);
        check(!overwrittenPosition.get(1).available(),"replaced_trigger_position_remains_gray");
        check(AbilityParameterFeedback.triggerParameters(chain(SrpsAbilityNodes.RANGE,SrpsAbilityNodes.HEAL),"root.0",blockRule,false).stream().noneMatch(AbilityParameterFeedback.Parameter::available),"unapplied_source_preview_stays_gray");
        var hitRule=new PathAbilityRule(SrpsTriggers.HIT,List.of());
        var damageRead=AbilityParameterFeedback.triggerParameters(chain(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL),"root.0",hitRule,true);
        check(damageRead.get(1).available() && !damageRead.get(2).available(),"reading_event_value_does_not_light_event_entity");
        var defaultTarget=AbilityParameterFeedback.triggerParameters(chain(SrpsAbilityNodes.HARM),"root.0",hitRule,true);
        check(defaultTarget.get(1).available() && defaultTarget.get(2).available(),"direct_action_receives_offered_number_and_target");
        var invalidTriggerOutput=AbilityParameterFeedback.triggerParameters(chain(SrpsAbilityNodes.MOTION),"root.0",hitRule,true);
        check(invalidTriggerOutput.stream().noneMatch(AbilityParameterFeedback.Parameter::available),"invalid_downstream_input_does_not_light_trigger_outputs");
    }
    private static void pathParameters() {
        var graph=chain(SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.HEAL);
        var node=graph.nodes().getLast();
        for(var trigger:Trigger.availableTypes()) {
            if(!trigger.available(SrpsPaths.ABUNDANCE)) {
                check(trigger.pathParameters(SrpsPaths.ABUNDANCE).isEmpty(),"foreign_exclusive_triggers_cannot_provide_erosion");
                continue;
            }
            check(trigger.pathParameters(SrpsPaths.ABUNDANCE).equals(List.of(SrpsPaths.EROSION)),"every_abundance_trigger_provides_erosion");
            check(trigger.pathParameters(SrpsPaths.TRAILBLAZE).isEmpty(),"path_parameters_do_not_leak_to_trailblaze");
            var rule=new PathAbilityRule(trigger,List.of());
            var output=AbilityParameterFeedback.triggerParameters(graph,"root.0",rule,true,SrpsPaths.ABUNDANCE);
            check(output.getLast().label().equals("srps.parameter.erosion") && output.getLast().provided() && !output.getLast().optional() && output.getLast().available(),"connected_nodes_always_require_the_provided_erosion_parameter");
            var unused=AbilityParameterFeedback.triggerParameters(PathAbilityDesign.Graph.EMPTY,"root.0",rule,true,SrpsPaths.ABUNDANCE).getLast();
            check(unused.provided() && !unused.optional() && !unused.available(),"unused_fixed_output_stays_gray_without_an_optional_suffix");
        }
        check(SrpsTriggers.NONE.pathParameters(SrpsPaths.ABUNDANCE).isEmpty(),"empty_source_provides_no_path_parameters");
        for(var kind:Kind.availableTypes()) {
            var candidate=new PathAbilityDesign.Node("candidate",kind,0,0);
            var required=AbilityParameterFeedback.evaluate(PathAbilityDesign.Graph.EMPTY,null,SrpsTriggers.NONE,candidate,true,SrpsPaths.ABUNDANCE).required();
            var erosion=required.stream().filter(p -> p.label().equals(SrpsPaths.EROSION.label())).toList();
            if(kind==SrpsAbilityNodes.AMBER_CLUSTER)check(erosion.isEmpty(),"cluster_keeps_its_legacy_hidden_ambient_parameter");
            else check(erosion.equals(List.of(new AbilityParameterFeedback.Parameter(SrpsPaths.EROSION.label(),true,false))),"path_input_is_active_in_node_previews");
        }
        var ready=AbilityParameterFeedback.evaluate(graph,"n0",SrpsTriggers.HEALTH_CHANGE,node,true,SrpsPaths.ABUNDANCE);
        check(ready.required().getLast().available() && !ready.required().getLast().optional(),"mandatory_path_parameter_reaches_downstream_nodes_without_replacing_numbers");
        var condition=AbilityParameterFeedback.pathRequirements(SrpsPaths.ABUNDANCE,new PathAbilityDesign.Node("condition",SrpsAbilityNodes.JUMPING,0,0),false).getFirst();
        check(condition.available() && !condition.optional(),"interface_conditions_share_mandatory_path_inputs");
        var legacy=AbilityParameterFeedback.evaluate(graph,"n0",SrpsTriggers.HEALTH_CHANGE,node,true);
        check(ready.provided().equals(legacy.provided()) && ready.required().subList(0,legacy.required().size()).equals(legacy.required()),"path_input_does_not_change_existing_parameter_feedback");
        var commonGraph=chain(SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.RATIO);var constant=commonGraph.nodes().getFirst();
        check(AbilityParameterFeedback.evaluate(commonGraph,"root.0",SrpsTriggers.MOVE,constant,true,SrpsPaths.TRAILBLAZE)
            .equals(AbilityParameterFeedback.evaluate(commonGraph,"root.0",SrpsTriggers.MOVE,constant,true)),"legal_common_nodes_without_parameters_preserve_feedback_exactly");
        var disconnected=new PathAbilityDesign.Graph(graph.nodes(),List.of(new PathAbilityDesign.Edge("n0",node.id())));
        var unlinked=AbilityParameterFeedback.evaluate(disconnected,"n0",SrpsTriggers.HIT,node,true,SrpsPaths.ABUNDANCE);
        check(unlinked.required().getLast().available() && !unlinked.required().getFirst().available(),"unlinked_nodes_show_the_path_parameter_but_lack_flow");
        var incompatible=AbilityParameterFeedback.evaluate(graph,"n0",SrpsTriggers.MOVE,node,true,SrpsPaths.ABUNDANCE);
        check(incompatible.required().getLast().available() && !incompatible.required().getFirst().available(),"incompatible_source_keeps_path_input_active_and_flow_missing");
        check(AbilityParameterFeedback.triggerParameters(graph,"root.0",new PathAbilityRule(SrpsTriggers.MOVE,List.of()),true,SrpsPaths.ABUNDANCE)
            .stream().noneMatch(AbilityParameterFeedback.Parameter::available),"incompatible_trigger_outputs_stay_unused");
        var foreignRequirements=AbilityParameterFeedback.pathRequirements(SrpsPaths.ABUNDANCE,new PathAbilityDesign.Node("foreign",SrpsAbilityNodes.MOTION,0,0),true);
        check(foreignRequirements.size()==1 && foreignRequirements.getFirst().label().equals("srps.parameter.erosion")
            && foreignRequirements.getFirst().available(),"available_foreign_nodes_receive_selected_path_parameters");
    }
    private static void imaginaryEnergyParameters() {
        var hit=SrpsTriggers.IMAGINARY_ENERGY_HIT;
        var rule=new PathAbilityRule(hit,List.of());
        var teleport=chain(SrpsAbilityNodes.TELEPORT);
        var inputs=feedback(teleport,0,hit).required();
        var teleportOutputs=AbilityParameterFeedback.triggerParameters(teleport,"root.0",rule,true);
        check(inputs.stream().allMatch(AbilityParameterFeedback.Parameter::available) && teleportOutputs.get(1).available()
            && teleportOutputs.get(2).available() && !teleportOutputs.get(3).available(),"teleport_receives_only_offered_position_and_entity");
        var explicit=chain(SrpsAbilityNodes.SELF,SrpsAbilityNodes.TELEPORT);
        check(!AbilityParameterFeedback.triggerParameters(explicit,"root.0",rule,true).get(2).available()
            && feedback(explicit,0,hit).provided().getFirst().available(),"explicit_self_overrides_hit_entity");
        var crystal=chain(SrpsAbilityNodes.AMBER_CREATE);
        check(AbilityParameterFeedback.triggerParameters(crystal,"root.0",rule,true).stream().allMatch(AbilityParameterFeedback.Parameter::available),
            "crystallize_receives_position_entity_and_remaining_energy");
        var move=new PathAbilityRule(SrpsTriggers.MOVE,List.of());
        var blast=chain(SrpsAbilityNodes.EXPLOSION);
        check(AbilityParameterFeedback.triggerParameters(blast,"root.0",move,true).getLast().available()
            && feedback(blast,0,SrpsTriggers.MOVE).required().getLast().available(),"blast_receives_movement_direction");
        var phase=chain(SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.COUNT,SrpsAbilityNodes.IGNORE_COLLISION);
        var used=AbilityParameterFeedback.triggerParameters(phase,"root.0",rule,true);
        check(used.get(2).available() && !used.get(3).available(),"number_override_crosses_pass_through_without_shadowing_target");
        var energy=new AbilityParameterFeedback.Parameter("srps.parameter.energy",true,false);
        var cluster=chain(SrpsAbilityNodes.AMBER_CLUSTER);
        var box=chain(SrpsAbilityNodes.AMBER_CREATE,SrpsAbilityNodes.BOX_SELECT);
        check(feedback(cluster,0,hit).required().equals(List.of(energy)),"cluster_only_requires_imaginary_energy");
        check(!SrpsAbilityNodes.AMBER_CREATE.definition().imaginaryEnergyExclusive(),"crystallize_keeps_ordinary_triggers");
        for(var graph:List.of(cluster,box)) {
            int index=graph.nodes().size()-1;
            var definition=graph.nodes().get(index).kind().definition();
            definition.validateOrigin(hit);
            try {definition.validateOrigin(SrpsTriggers.BLOCK_INTERACT);throw new AssertionError("ordinary_trigger_cannot_supply_energy");}
            catch(IllegalArgumentException expected) {}
            check(Collections.frequency(feedback(graph,index,hit).required(),energy)==1,"exclusive_node_has_one_energy_requirement");
            check(feedback(graph,index,SrpsTriggers.BLOCK_INTERACT).required().stream().anyMatch(p -> p.label().equals(energy.label()) && !p.available()),"ordinary_trigger_shows_missing_energy");
            var outputs=AbilityParameterFeedback.triggerParameters(graph,"root.0",new PathAbilityRule(hit,List.of()),true);
            check(outputs.stream().anyMatch(p -> p.label().equals(energy.label()) && p.available()),"exclusive_node_uses_trigger_energy");
        }
    }
    private static AbilityParameterFeedback.Parameters feedback(PathAbilityDesign.Graph graph,int index,Trigger<?> trigger) {
        var node=graph.nodes().get(index);
        var source=graph.edges().stream().filter(edge -> edge.to().equals(node.id())).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
        return AbilityParameterFeedback.evaluate(graph,source,trigger,node,true);
    }
    private static PathAbilityDesign.Graph chain(Kind... kinds) {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.length;i++) {
            nodes.add(new PathAbilityDesign.Node("n"+i,kinds[i],0,0));
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"n"+(i-1),"n"+i));
        }
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
