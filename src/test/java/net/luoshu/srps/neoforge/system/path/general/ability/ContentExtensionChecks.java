package net.luoshu.srps.neoforge.system.path.general.ability;

import com.google.gson.JsonParser;
import com.mojang.serialization.*;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.luoshu.srps.neoforge.client.ui.PathThemes;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.*;
import net.luoshu.srps.neoforge.system.path.general.data.*;
import net.luoshu.srps.neoforge.system.path.general.progression.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback;
import net.minecraft.core.BlockPos;

public final class ContentExtensionChecks {
    private static final PathDefinition.Parameter FLAG=new PathDefinition.Parameter(ResourceLocation.parse("extension:flag"),"srps.content_extension_checks.text_51");
    private static final PathDefinition.Parameter FLAG_INPUT=new PathDefinition.Parameter(FLAG.id(),"srps.content_extension_checks.text_40");
    private record Amount(int value) {
        static final MapCodec<Amount> FIELDS=Codec.intRange(1,9).fieldOf("amount").xmap(Amount::new,Amount::value);
    }
    private static class ExampleNode extends PathGraphNode<Amount> {
        ExampleNode(String id,PathType owner,PathNodeType.Role role) {
            super(new PathNodeType<>(ResourceLocation.parse(id),role,Amount.FIELDS.codec(),new Amount(2),
                List.of(new PathNodeType.Port("in",PathNodeType.ValueType.FLOW,false)),
                List.of(new PathNodeType.Port("next",PathNodeType.ValueType.FLOW,false)),owner),
                Amount.FIELDS,"srps.content_extension_checks.text_50","srps.content_extension_checks.text_49",role==PathNodeType.Role.RESULT?Category.ACTION:Category.JUDGMENT);
        }
        @Override public List<PathDefinition.Parameter> requiredPathParameters(PathAbilityDesign.Node node) {
            return List.of(FLAG_INPUT);
        }
        @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.value=true;}
        @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.number");}
        @Override public boolean stacks(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.number");}
        @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
            return input.withValue((input.value()==null?0:input.value())+parameters(node).value());
        }
        @Override public boolean judgment() {return type().role()==PathNodeType.Role.MODIFIER;}
        @Override public boolean matches(Player player,PathAbilityDesign.Node node) {return parameters(node).value()>3;}
        @Override public boolean matches(Player player,PathAbilityDesign.Node node,List<PathDefinition.Parameter> parameters) {
            return parameters.stream().anyMatch(parameter -> parameter.id().equals(FLAG.id())) && matches(player,node);
        }
        @Override public double cost(PathAbilityDesign.Node node) {return parameters(node).value();}
        @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.format("srps.content_extension_checks.text_17",parameters(node).value());}
        @Override public List<Control> controls(PathAbilityDesign.Node node) {
            return List.of(new NumberControl("example-amount",1,9,1,n -> parameters(n).value(),
                (n,value) -> configure(n,new Amount(Math.round(value))),new float[]{1,9},new String[]{"1","9"}));
        }
    }
    public static void run() {
        var icon=ResourceLocation.parse("extension:textures/path_logo/example.png");
        var parameters=new ArrayList<>(List.of(FLAG));
        var path=PathType.register("extension:example",new PathDefinition("srps.content_extension_checks.text_47",icon,true,true,List.of(90,0,0,0,0),true,
            Texts.lines("srps.content_extension_checks.text_46"),Texts.lines("srps.content_extension_checks.text_45"),List.of(new PathDefinition.Milestone(20,"srps.content_extension_checks.text_44","srps.content_extension_checks.text_43")),bus -> {},
            Optional.of(new PathDefinition.Palette(0x123456,0x789ABC,0xDEF012)),PathNodeAffinities.Status.GOOD,parameters));
        parameters.clear();
        check(path.definition().parameters().equals(List.of(FLAG)),"path_parameter_declarations_are_defensive_snapshots");
        for(var second:List.of(FLAG_INPUT,
                new PathDefinition.Parameter(ResourceLocation.parse("extension:unused"),"srps.content_extension_checks.text_48"))) {
            rejects(() -> PathType.register("extension:bad",new PathDefinition("srps.content_extension_checks.text_41",icon,true,true,List.of(90,0,0,0,0),true,
                List.of(),List.of(),List.of(),bus -> {},Optional.empty(),PathNodeAffinities.Status.GOOD,List.of(FLAG,second))));
        }
        rejects(() -> PathType.byId("extension:bad"));
        check(path.resourceId().equals(ResourceLocation.parse("extension:example")),"menu_resources_retain_namespace");
        check(path.elementId().equals("extension-3a-example") && !path.elementId().equals(ContentRegistry.elementId("extension-3a-example")),"ui_identities_escape_namespace_without_collision");
        check(PathType.enabledValues().contains(path) && PathAbilitySources.supported(path),"registered_path_is_available");
        check(path.definition().icon().equals(icon) && PathThemes.forPath(path).first()==0x123456,"independent_icon_and_palette");
        check(PathThemes.forPath(SrpsPaths.ABUNDANCE).equals(new PathDefinition.Palette(0x7B7B01,0xCBC004,0xFFEEA9)),"abundance_uses_its_configured_palette");
        check(PathAbilitySources.supported(SrpsPaths.DESTRUCTION),"destruction_open");
        check(SrpsPaths.NIHILITY.definition().palette().isEmpty(),"missing_colors_stay_reserved");
        check(PathGrowth.total(path,100).health()==180,"growth_derives_from_newly_registered_path");
        var state=PathUnlocks.apply(PathState.EMPTY.withProgress(path,new PathProgress(625,20)));
        check(state.selection().unlocked().contains(path),"generic_unlock_discovers_new_path");
        var trigger=PathAbilityRule.Trigger.register(new PathAbilityRule.Trigger<>("extension:change","srps.content_extension_checks.text_31",path,
            List.of(new PathAbilityRule.Trigger.Parameter("event_value","srps.content_extension_checks.text_30",PathNodeType.ValueType.NUMBER)),"srps.content_extension_checks.text_29",List.of(),
            Codec.intRange(-1,1),-1,p -> p!=0,(p,value) -> Double.isFinite(value) && p*value>0));
        var baseRule=new PathAbilityRule(trigger.instantiate(-1),List.of());baseRule.validateAvailable(path);
        check(baseRule.source().accepts(-2) && !baseRule.source().accepts(2),"typed_trigger_dispatch_predicate");
        rejects(() -> baseRule.validateAvailable(SrpsPaths.TRAILBLAZE));
        rejects(() -> new PathAbilityRule(trigger.instantiate(0),List.of()).validateAvailable(path));
        var definition=new ExampleNode("extension:amount",path,PathNodeType.Role.RESULT);
        var kind=PathAbilityDesign.Kind.register(definition);
        var conditionKind=PathAbilityDesign.Kind.register(new ExampleNode("extension:gate",path,PathNodeType.Role.MODIFIER));
        var node=definition.configure(new PathAbilityDesign.Node("example",kind,40,50),new Amount(7));
        check(AbilityParameterFeedback.pathRequirements(path,node,false).equals(List.of(new AbilityParameterFeedback.Parameter(FLAG.label(),true,false))),
            "the_same_parameter_id_has_one_active_row_even_with_a_different_requirement_label");
        var conditionDefinition=(ExampleNode)conditionKind.definition();
        var condition=new PathAbilityRule.Condition(conditionDefinition.configure(new PathAbilityDesign.Node("gate",conditionKind,0,0),new Amount(6)));
        var rule=baseRule.withCondition(condition);rule.validateAvailable(path);
        baseRule.validateAvailable(SrpsPaths.ERUDITION);node.configuration().validateAvailable(SrpsPaths.ERUDITION);
        rejects(() -> rule.validateAvailable(SrpsPaths.ERUDITION));
        check(node.affinity(SrpsPaths.ERUDITION)==PathNodeAffinities.Status.POOR && condition.node().affinity(SrpsPaths.ERUDITION)==PathNodeAffinities.Status.POOR,
            "erudition_foreign_exclusive_nodes_remain_poor_despite_category_affinity");
        check(rule.matches(null) && PathAbilityRule.Condition.availableTypes().contains(conditionKind),"typed_judgments_use_the_shared_catalog");
        check(rule.matches(null,path) && !rule.matches(null,SrpsPaths.ABUNDANCE),"interface_judgments_receive_only_the_legal_source_path_parameters");
        var graph=new PathAbilityDesign.Graph(List.of(node),List.of(new PathAbilityDesign.Edge("root.0",node.id())));
        var sourceParameters=AbilityParameterFeedback.triggerParameters(graph,"root.0",baseRule,true,path);
        var flagOutput=new AbilityParameterFeedback.Parameter(FLAG.label(),true,false,true);
        check(sourceParameters.contains(flagOutput),"extension_nodes_use_explicitly_required_path_parameters");
        var conditionParameters=AbilityParameterFeedback.triggerParameters(PathAbilityDesign.Graph.EMPTY,"root.0",rule,true,path);
        check(conditionParameters.contains(flagOutput),"interface_conditions_use_the_registered_path_parameter");
        check(AbilityParameterFeedback.triggerParameters(graph,"root.0",baseRule,false,path).stream()
            .noneMatch(AbilityParameterFeedback.Parameter::available),"uninstalled_extension_source_remains_gray");
        check(SrpsTriggers.HIT.pathParameters(path).equals(path.definition().parameters()) && trigger.pathParameters(SrpsPaths.ABUNDANCE).isEmpty(),"generic_sources_inherit_current_path_and_exclusive_sources_cannot_cross_paths");
        check(graph.compile(1).getFirst().output().equals(node) && PathAbilityCircuits.descendantsCost(graph,path,"root.0")==7,"registered_output_compiles_and_contributes_its_cost");
        check(definition.consumes(node,new PathNodeFlow(),"srps.parameter.number"),"extension_stacking_declaration_consumes_upstream_without_changing_consumers");
        check(AbilityParameterFeedback.evaluate(graph,"root.0",trigger,node,true).provided().getFirst().stacked(),
            "extension_stacking_declaration_reaches_shared_tooltip_feedback_without_a_node_specific_branch");
        check(PathAbilityCircuits.descendantsCost(graph,"root.0")==7,"generic_graph_cost_needs_no_selected_path");
        node.configuration().validateAvailable(path);node.configuration().validateAvailable(SrpsPaths.ABUNDANCE);
        var control=(PathGraphNode.NumberControl)definition.controls(node).getFirst();
        var edited=control.update().apply(node,5f);
        check(definition.parameters(edited).value()==5 && definition.parameterText(edited).equals(Texts.resolve("srps.content_extension_checks.text_16")),"parameter_ui_consumes_definition_callbacks");
        check(node.relocated("copy",10,20).configuration().equals(node.configuration()),"layout_and_copy_retain_typed_parameters");
        var block=new PathBlockParameter(new BlockPos(4,65,-2));
        var input=PathAbilityExecution.Frame.empty().withValue(3.0).withBlock(block).withDirection(new Vec3(1,0,0)).withCharge("stored").withFilters(3);
        var output=node.execute(null,input);
        check(output.value()==10 && output.targets().isEmpty(),"shared_runtime_dispatch_executes_new_node");
        check(output.block()==block && output.direction().equals(input.direction()) && output.charge().equals("stored") && output.filters()==3,
            "extension_updates_its_own_value_without_knowing_other_frame_parameters");
        check(input.value()==3.0,"extension_leaves_sibling_input_unchanged");
        roundtrip(PathAbilityDesign.Graph.CODEC,graph);roundtrip(PathAbilityRule.CODEC,rule);roundtrip(PathState.CODEC,state);
        check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"id\":\"bad\",\"kind\":\"extension:amount\",\"x\":0,\"y\":0,\"amount\":99}")).error().isPresent(),"invalid_custom_parameters_fail_decoding");
        rejects(() -> definition.configure(node,new Amount(99)));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,rule);
        var snapshot=new PathAbilityPresets.Snapshot(graph,rules);
        check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"sharing_preserves_custom_content");
        var buffer=Unpooled.buffer();
        try {
            var sources=PathAbilitySourceConfig.EMPTY.with(path,rules);
            PathAbilitySourceConfig.STREAM_CODEC.encode(buffer,sources);
            check(PathAbilitySourceConfig.STREAM_CODEC.decode(buffer).equals(sources),"custom_trigger_and_condition_sync");
            PathState.STREAM_CODEC.encode(buffer,state);check(PathState.STREAM_CODEC.decode(buffer).equals(state),"custom_path_sync");
            PathAbilityDesign.STREAM_CODEC.encode(buffer,new PathAbilityDesign(Map.of(path,graph)));
            check(PathAbilityDesign.STREAM_CODEC.decode(buffer).paths().get(path).equals(graph) && !buffer.isReadable(),"custom_graph_sync");
        } finally {buffer.release();}
        int count=PathAbilityDesign.Kind.values().length;
        rejects(() -> PathAbilityDesign.Kind.register("extension:alias",definition));
        check(PathAbilityDesign.Kind.values().length==count,"duplicate_type_failure_is_atomic");
        var typeCount=PathAbilityDesign.Kind.nodeTypes().size();
        var conflicting=new ExampleNode("extension:unused_type",path,PathNodeType.Role.RESULT);
        rejects(() -> PathAbilityDesign.Kind.register(kind.getSerializedName(),conflicting));
        rejects(() -> PathAbilityDesign.Kind.typeById(conflicting.type().id()));
        check(PathAbilityDesign.Kind.nodeTypes().size()==typeCount,"duplicate_kind_leaves_type_catalog_unchanged");
        rejects(() -> PathType.register("extension:example",path.definition()));
        rejects(() -> PathType.register("srps:trailblaze",path.definition()));
        rejects(() -> PathAbilityRule.Trigger.register(trigger));
        rejects(() -> PathType.byId("extension:missing"));
        PathType.REGISTRY.freeze();PathAbilityRule.Trigger.REGISTRY.freeze();PathAbilityDesign.Kind.freeze();
        rejects(() -> PathType.register("extension:late",path.definition()));
        rejects(() -> PathAbilityDesign.Kind.register(new ExampleNode("extension:late",path,PathNodeType.Role.RESULT)));
        check(PathAbilityDesign.Kind.typeById(definition.type().id())==definition.type(),"frozen_catalog_preserves_type_identity");
        check(new PathAbilityRule(SrpsTriggers.HEALTH_CHANGE,List.of()).source().accepts(1),"existing_source_survives_registry_freeze");
        System.out.println("extension_checks_passed_new_path_typed_trigger_judgment_and_node_without_consumer_edits_compile_controls_dispatch_save_network_and_sharing");
    }
    private static <T> void roundtrip(Codec<T> codec,T value) {
        check(codec.parse(NbtOps.INSTANCE,codec.encodeStart(NbtOps.INSTANCE,value).getOrThrow()).getOrThrow().equals(value),"nbt_roundtrip");
    }
    private static void rejects(Runnable action) {
        try {action.run();} catch(IllegalArgumentException | IllegalStateException expected) {return;}
        throw new AssertionError("invalid_registration_or_parameters_accepted");
    }
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
