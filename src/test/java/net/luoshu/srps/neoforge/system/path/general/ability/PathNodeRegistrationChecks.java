package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.registry.*;
import com.google.gson.*;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.nio.file.*;
import java.util.stream.Collectors;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.content.*;
import net.luoshu.srps.neoforge.system.path.preservation.*;
import net.luoshu.srps.neoforge.ui.ability.AbilityGraphBudget;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class PathNodeRegistrationChecks {
    private record Allocation(double first,double second) {
        private static final Codec<Double> FRACTION=Codec.doubleRange(0,1).validate(value -> Double.isFinite(value)
            ?DataResult.success(value):DataResult.error(() -> "Non-finite fraction"));
        private static final Codec<Allocation> CODEC=RecordCodecBuilder.create(i -> i.group(
            FRACTION.fieldOf("first").forGetter(Allocation::first),FRACTION.fieldOf("second").forGetter(Allocation::second)
        ).apply(i,Allocation::new));
    }

    private static void mediaChecks() {
        for (var kind : List.of(SrpsAbilityNodes.KEY_HELD, SrpsAbilityNodes.PLAY_MUSIC, SrpsAbilityNodes.PLACE_PARTICLE)) {
            var node = PathAbilityDesign.Node.module("media", kind, 0, 0);
            var plan = PathNodeUnlocks.plan(kind);
            check(plan.owner() == null && plan.branches().size() == 1, "common_media_unlock");
            for (var control : kind.definition().controls(node)) {
                if (control instanceof PathGraphNode.Adjustment a) {
                    var current = node;
                    rejects(() -> a.update().apply(current,a.max()+1));
                    rejects(() -> a.update().apply(current,a.min()-1));
                    node = a.update().apply(current,a.max());
                } else if (control instanceof PathGraphNode.KeyBinding key) {
                    node = key.update().apply(node,82);
                    check(key.value().applyAsInt(node)==82,"key_rebound");
                    var keyboard = node;
                    rejects(() -> key.update().apply(keyboard,8));
                    node = key.update().apply(node,0);
                    check(key.value().applyAsInt(node)==0,"left_mouse_button_rebound");
                } else if (control instanceof PathGraphNode.ResourceChoice choice) {
                    var value = new PathGraphNode.ResourceValue(ResourceLocation.parse("custom:effect"),
                        choice.kind() == PathGraphNode.ResourceKind.PARTICLE ? "{\"color\":1}" : "");
                    node = choice.update().apply(node,value);
                    check(choice.value().apply(node).equals(value),"resource_selection_persisted");
                }
            }
            var graph = new PathAbilityDesign.Graph(List.of(node,node.relocated("copy",12,12)),List.of());
            for (var path : PathType.values()) for (var copy : graph.nodes())
                check(PathAbilityCircuits.nodeCost(graph,path,copy)==0,"media_deployment_is_free");
            var encoded = PathAbilityDesign.Graph.CODEC.encodeStart(JsonOps.INSTANCE,graph).getOrThrow();
            check(PathAbilityDesign.Graph.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().equals(graph),"configured_media_roundtrip");
            if (kind.judgment()) {
                var condition = new PathAbilityRule.Condition(node);
                var saved = PathAbilityRule.Condition.CODEC.encodeStart(NbtOps.INSTANCE,condition).getOrThrow();
                check(PathAbilityRule.Condition.CODEC.parse(NbtOps.INSTANCE,saved).getOrThrow().equals(condition),"bound_key_condition_roundtrip");
            }
        }
    }

    private static void randomChecks() {
        var random=RandomSource.create(741);
        var parameter=SrpsPaths.RANDOM_NUMBER;
        for(var path:PathType.values())for(var trigger:PathAbilityRule.Trigger.availableTypes()) {
            check(trigger.pathParameters(path).contains(parameter)==(path==SrpsPaths.ELATION && trigger.available(path)),
                "random_number_only_from_active_elation_sources");
        }
        var constant=PathNodeUnlocks.plan(SrpsAbilityNodes.CONSTANT).initial();
        var baseOnly=Set.of(PathNodeUnlocks.plan(constant.kind()).branches().getFirst().id());
        var rolled=new HashSet<Double>();
        for(int i=0;i<64;i++)rolled.add(constant.kind().definition().randomizeNumbers(constant,random).setting());
        check(rolled.equals(Set.of(1.,2.,3.,4.,5.)) && constant.setting()==1
            && !PathNodeUnlocks.available(baseOnly,constant.withPreset(4)),"base_constant_rolls_every_tier_without_unlocking_it");
        var range=new PathAbilityDesign.Node("radius",SrpsAbilityNodes.RANGE,0,0)
            .withRange(new PathAbilityDesign.RangeSettings(3,true,false));
        var radius=range.kind().definition().randomizeNumbers(range,random).range();
        check(radius.eventCenter() && !radius.excludeSelf() && radius.radius()>=.01 && radius.radius()<=8
            && Math.abs(radius.radius()*100-Math.rint(radius.radius()*100))<1e-8,"random_radius_respects_step_and_modes");
        var music=new PathAbilityDesign.Node("music",SrpsAbilityNodes.PLAY_MUSIC,0,0);
        var song=(PlayMusicNode)music.kind().definition();
        var choices=new HashSet<Integer>();var pitches=new HashSet<Integer>();
        for(int i=0;i<32;i++) {
            var settings=song.parameters(song.randomizeNumbers(music,random));
            check(settings.sound().equals(song.parameters(music).sound()) && settings.volume()>=0 && settings.volume()<=100
                && settings.pitch()>=50 && settings.pitch()<=200,"random_media_settings_keep_selected_sound");
            choices.add(settings.volume());pitches.add(settings.pitch());
        }
        check(choices.size()>1 && pitches.size()>1,"multiple_numeric_settings_vary");
        for(var kind:List.of(SrpsAbilityNodes.RANDOM_INTEGER,SrpsAbilityNodes.RANDOM_DECIMAL)) {
            var definition=(RandomNode)kind.definition();
            var number=new PathAbilityDesign.Node("random",kind,0,0);
            var direction=definition.configure(number,true);
            check(number.configuration().exclusivePath()==(kind==SrpsAbilityNodes.RANDOM_INTEGER?SrpsPaths.ELATION:null),"random_owner");
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,direction).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().equals(direction),"random_mode_roundtrip");
            var flow=new PathNodeFlow();flow.positionalDirection=true;
            definition.advance(direction,flow);
            check(flow.direction && !flow.positionalDirection && !flow.value,"random_direction_flow");
            definition.advance(number,flow);
            check(flow.value && flow.direction,"random_number_preserves_direction_flow");
            var input=PathAbilityExecution.Frame.empty().withValue(7.0).withCharge("stored")
                .withMotionDirection(PathDirectionParameter.toward(new Vec3(1,2,3)));
            boolean minimum=false,maximum=false,up=false,down=false;
            for(int i=0;i<4096;i++) {
                var sampled=definition.sample(random,number,input);
                double value=sampled.value();
                check(kind==SrpsAbilityNodes.RANDOM_INTEGER?value>=1 && value<=5 && value==Math.rint(value):value>=0 && value<1,"random_number_bounds");
                minimum|=value==1;maximum|=value==5;
                check(sampled.charge()==null && sampled.motionDirection().equals(input.motionDirection()),"random_number_preserves_direction");
                var oriented=definition.sample(random,direction,input);
                check(Math.abs(oriented.direction().lengthSqr()-1)<1e-12 && !oriented.motionDirection().positional(),"random_unit_direction");
                check(oriented.value()==7 && oriented.charge().equals("stored"),"random_direction_preserves_number");
                up|=oriented.direction().y>0;down|=oriented.direction().y<0;
            }
            check(up && down && (kind!=SrpsAbilityNodes.RANDOM_INTEGER || minimum && maximum),"random_full_range");
        }
    }

    private static void amberChecks() {
        check(SrpsPaths.PRESERVATION.definition().enabled() && SrpsPaths.PRESERVATION.definition().abilities(),"preservation_open");
        int previous=0;
        for(int level=0;level<=100;level++) {
            int capacity=AmberCrystals.capacity(level);
            check(capacity>=previous && capacity>=1 && capacity<=98,"amber_growth_monotonic_bounded");previous=capacity;
        }
        var shape=new PathShapeParameter(PathShapeParameter.Form.SHELL,Direction.NORTH);
        var shell=shape.offsets(98);
        var positions=List.of(BlockPos.ZERO,new BlockPos(1,0,0));
        var blocks=new PathBlockParameter(positions,Optional.empty());
        var frame=PathAbilityExecution.Frame.empty().withBlock(blocks).withValue(2.0).withCharge("batch").withFilters(3);
        check(frame.block().positions().equals(positions),"block_batch_survives_parameter_updates");
        check(frame.withBlock(new PathBlockParameter(BlockPos.ZERO)).block().positions().size()==1 && frame.block().positions().size()==2,"single_block_assignment_replaces_batch_without_mutating_siblings");
        var create=new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0);
        var flow=new PathNodeFlow();create.kind().definition().advance(create,flow);
        check(flow.block && flow.position,"crystallize_outputs_blocks_and_position");
        for(int tier=1;tier<=10;tier++)check(AmberCrystalNode.count(98,tier)==(98*tier+9)/10,"crystallize_tier_quantity");
        check(shell.size()==98 && shell.stream().distinct().count()==98,"amber_shell_unique_full_capacity");
        check(shell.stream().allMatch(p -> p.distSqr(BlockPos.ZERO)>=6.25 && p.distSqr(BlockPos.ZERO)<12.25),"sphere_surface_uses_euclidean_radius");
        var sphereSet=new HashSet<>(shell);
        check(!sphereSet.contains(new BlockPos(3,3,3)) && !sphereSet.contains(BlockPos.ZERO),"sphere_excludes_cube_corners_and_center");
        for(var p:shell)check(sphereSet.contains(new BlockPos(-p.getX(),p.getY(),p.getZ()))
            && sphereSet.contains(new BlockPos(p.getY(),p.getZ(),p.getX())),"sphere_reflection_and_axis_symmetry");
        for(int layer=1;layer<=10;layer++)check(Collections.disjoint(shape.offsets(98,layer-1),shape.offsets(98,layer)),"sphere_waves_do_not_leave_old_surface_cells");
        var definition=(AmberCrystalNode)create.kind().definition();
        check(!definition.usesResultCooldown(SrpsTriggers.HIT) && !definition.usesResultCooldown(SrpsTriggers.IMAGINARY_ENERGY_HIT),
            "crystallize_has_no_result_cooldown");
        var state=new PathAbilityDesign.Node("state",SrpsAbilityNodes.AMBER_STATE,0,0);
        var duplicate=new PathAbilityDesign.Node("duplicate",SrpsAbilityNodes.AMBER_STATE,0,0);
        var costGrowth=new PathAbilityDesign.Node("cost_growth",SrpsAbilityNodes.AMBER_GROWTH,0,0);
        var edges=List.of(new PathAbilityDesign.Edge("root.0",create.id()),new PathAbilityDesign.Edge(create.id(),costGrowth.id()),
            new PathAbilityDesign.Edge(costGrowth.id(),state.id()),new PathAbilityDesign.Edge(state.id(),duplicate.id()));
        double previousCost=0;
        for(int level=20;level<=100;level++) {
            var graph=new PathAbilityDesign.Graph(List.of(create,costGrowth,state,duplicate),edges);
            double cost=PathAbilityCircuits.nodeCost(graph,SrpsPaths.PRESERVATION,state,level);
            check(cost>=previousCost,"state_level_curve_monotonic");
            double previousTierCost=0;
            for(int tier=1;tier<=10;tier++) {
                var configured=create.withActionTier(tier);
                var candidate=new PathAbilityDesign.Graph(List.of(configured,costGrowth,state,duplicate),edges);
                double tierCost=PathAbilityCircuits.nodeCost(candidate,SrpsPaths.PRESERVATION,state,level);
                check(tierCost>=previousTierCost,"state_lower_crystal_quantity_reduces_cost");previousTierCost=tierCost;
                check(PathAbilityCircuits.nodeCost(candidate,SrpsPaths.PRESERVATION,configured,level)==configured.cost(SrpsPaths.PRESERVATION),"crystal_cost_independent_of_level");
                if(level==80) {
                    double stateFee=state.cost(SrpsPaths.ELATION)+24;
                    check(PathAbilityCircuits.nodeCost(candidate,SrpsPaths.ELATION,state,level)==stateFee,"elation_uses_middle_upstream_crystal_tier");
                    double duplicateFee=Math.round(stateFee*1.5*100)/100.0;
                    check(PathAbilityCircuits.nodeCost(candidate,SrpsPaths.ELATION,duplicate,level)==duplicateFee,"elation_keeps_duplicate_surcharge");
                }
            }
            double extra=state.kind().definition().graphExtraCost(graph,state,level);
            double duplicateCost=PathAbilityCircuits.nodeCost(graph,SrpsPaths.PRESERVATION,duplicate,level);
            check(duplicateCost==Math.round((state.cost(SrpsPaths.PRESERVATION)+extra)*1.5*100)/100.0,"state_duplicate_includes_level_surcharge");
            double total=PathAbilityCircuits.descendantsCost(graph,SrpsPaths.PRESERVATION,"root.0",level);
            check(Math.abs(total-create.cost(SrpsPaths.PRESERVATION)-costGrowth.cost(SrpsPaths.PRESERVATION)-cost-duplicateCost)<1e-9,"state_interface_sums_dynamic_costs");
            var budget=new AbilityGraphBudget(graph,SrpsPaths.PRESERVATION,root -> 30,level);
            check(Math.abs(budget.remaining("root.0")-(30-total))<1e-9,"state_ui_budget_matches_execution_cost");
            previousCost=cost;
        }
        var lowGraph=new PathAbilityDesign.Graph(List.of(create.withActionTier(1),costGrowth,state,duplicate),edges);
        check(PathAbilityCircuits.nodeCost(lowGraph,SrpsPaths.PRESERVATION,state,20)==3.9
            && PathAbilityCircuits.nodeCost(lowGraph,SrpsPaths.PRESERVATION,state,80)==8.7,"state_low_quantity_remains_affordable");
        var fullGraph=new PathAbilityDesign.Graph(List.of(create.withActionTier(10),costGrowth,state,duplicate),edges);
        check(PathAbilityCircuits.nodeCost(fullGraph,SrpsPaths.PRESERVATION,state,80)==51.9,"state_full_quantity_high_level_cost");
        check(PathAbilityCircuits.nodeCost(PathAbilityDesign.Graph.EMPTY,SrpsPaths.PRESERVATION,state,80)==3.9,"state_without_crystal_preserves_cost");
        var nearestGraph=new PathAbilityDesign.Graph(List.of(create.withActionTier(10),create.relocated("near",0,0).withActionTier(1),state),
            List.of(new PathAbilityDesign.Edge(create.id(),"near"),new PathAbilityDesign.Edge("near",state.id())));
        check(PathAbilityCircuits.nodeCost(nearestGraph,SrpsPaths.PRESERVATION,state,80)==8.7,"state_uses_nearest_upstream_crystal");
        var detached=new PathAbilityDesign.Graph(fullGraph.nodes(),List.of(new PathAbilityDesign.Edge("root.0",state.id())));
        check(PathAbilityCircuits.nodeCost(detached,SrpsPaths.PRESERVATION,state,80)==3.9,"unrelated_crystal_does_not_raise_state_cost");
        var stateDefinition=(AmberStateNode)state.kind().definition();
        var dissolve=stateDefinition.configure(state,AmberStateNode.Mode.DISSOLVE);
        check(PathAbilityCircuits.nodeCost(lowGraph,SrpsPaths.PRESERVATION,dissolve,80)==8.7,"state_modes_share_dynamic_cost");
        check(definition.type().inputs().stream().anyMatch(port -> port.type()==PathNodeType.ValueType.ENTITIES && port.optional())
            && definition.consumes(create,"srps.parameter.entities"),"crystallize_accepts_optional_entity_input");
        check(definition.requirements(create,new PathNodeFlow(),SrpsTriggers.BLOCK_INTERACT,true,false).stream().anyMatch(requirement -> requirement.label().equals("srps.parameter.entities") && requirement.optional() && !requirement.available()),"crystallize_entity_input_defaults_when_missing");
        for(var vector:List.of(new Vec3(0,1,0),new Vec3(0,-1,0),
            new Vec3(1,0,0),new Vec3(-1,0,0),
            new Vec3(0,0,1),new Vec3(0,0,-1),
            new Vec3(.3,.8,-.5),new Vec3(-.9,.2,.7))) {
            for(var form:PathShapeParameter.Form.values()) {
                var oriented=new PathShapeParameter(form,vector);
                var saved=AmberCrystalGrowth.algorithm(UUID.randomUUID(),oriented,98,2,BlockPos.ZERO);
                var restored=AmberCrystalGrowth.shape(saved);
                for(int layer:new int[]{0,2,10}) {
                    var offsets=oriented.offsets(98,layer);
                    check(offsets.size()==new PathShapeParameter(form,Direction.NORTH).offsets(98,layer).size()
                        && offsets.stream().distinct().count()==offsets.size(),"direction_preserves_quantity_without_overlapping_cells");
                    check(offsets.equals(restored.offsets(98,layer)),"growth_reload_preserves_arbitrary_direction");
                    check(offsets.equals(new PathShapeParameter(form,vector.scale(8)).offsets(98,layer)),"direction_magnitude_does_not_change_shape");
                    if(form==PathShapeParameter.Form.WALL)for(var offset:offsets)
                        check(Math.abs(Vec3.atLowerCornerOf(offset).dot(oriented.direction()))<=.500001,"wall_raster_stays_within_half_cell_of_plane");
                }
            }
        }
        check(new PathShapeParameter(PathShapeParameter.Form.WALL,new Vec3(0,1,0)).offsets(98,2).stream().allMatch(p -> p.getY()==0),"up_direction_creates_horizontal_platform");
        for(var form:PathShapeParameter.Form.values()) {
            var configured=definition.withShape(create,form);
            check(definition.consumes(configured,"srps.parameter.direction")== (form!=PathShapeParameter.Form.SHELL),"only_directional_shapes_consume_direction");
            check(definition.requirements(configured,new PathNodeFlow(),SrpsTriggers.HIT,true,false).stream().anyMatch(r -> r.label().equals("srps.parameter.direction"))
                ==(form!=PathShapeParameter.Form.SHELL),"sphere_hides_unused_direction_requirement");
        }
        var growthDefinition=SrpsAbilityNodes.AMBER_GROWTH.definition();
        check(!growthDefinition.provided(new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0)).contains("srps.parameter.growth")
            && growthDefinition.type().outputs().stream().noneMatch(port -> port.type()==PathNodeType.ValueType.GROWTH),"unused_growth_output_is_not_advertised");
        for(var form:PathShapeParameter.Form.values()) {
            var configured=definition.withShape(create.withActionTier(7),form).withActionTier(8);
            check(definition.parameters(configured).shape()==form && definition.parameters(configured).tier()==8,"shape_survives_tier_change");
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().equals(configured),"all_shapes_nbt_roundtrip");
            var graph=new PathAbilityDesign.Graph(List.of(configured),List.of(new PathAbilityDesign.Edge("root.0","create")));
            var design=PathAbilityDesign.EMPTY.with(SrpsPaths.PRESERVATION,graph);var buffer=Unpooled.buffer();
            try {
                PathAbilityDesign.STREAM_CODEC.encode(buffer,design);
                check(PathAbilityDesign.STREAM_CODEC.decode(buffer).equals(design),"all_shapes_network_roundtrip");
            } finally {buffer.release();}
            var algorithm=AmberCrystalGrowth.algorithm(UUID.randomUUID(),new PathShapeParameter(form,Direction.EAST),98,2,BlockPos.ZERO);
            check(AmberCrystalGrowth.shape(algorithm).equals(new PathShapeParameter(form,Direction.EAST)),"growth_preserves_shape_and_facing");
            if(form==PathShapeParameter.Form.WALL || form==PathShapeParameter.Form.SHELL) {
                algorithm.remove("shape");
                check(AmberCrystalGrowth.shape(algorithm).form()==form,"legacy_growth_shape_is_preserved");
                continue;
            }
            var solid=new PathShapeParameter(form,Direction.NORTH);
            for(int count=1;count<=99;count++) {
                int amount=count==99?4096:count;var offsets=solid.offsets(amount);
                var connected=new HashSet<BlockPos>();
                for(var pos:offsets) {
                    check(connected.isEmpty()?pos.equals(BlockPos.ZERO):Arrays.stream(Direction.values()).anyMatch(direction -> connected.contains(pos.relative(direction))),"solid_prefix_is_face_connected");
                    check(connected.add(pos),"solid_offsets_unique");
                }
                check(offsets.size()==amount && offsets.equals(solid.offsets(amount)),"solid_exact_quantity_and_determinism");
            }
            int size=98;
            for(int layer=1;layer<=10;layer++) {
                var offsets=solid.offsets(98,layer);
                check(offsets.size()>size && offsets.stream().distinct().count()==offsets.size(),"solid_growth_expands_without_duplicates");size=offsets.size();
                int top=offsets.stream().mapToInt(BlockPos::getY).max().orElseThrow();
                long base=offsets.stream().filter(p -> p.getY()==0).count();
                long tip=offsets.stream().filter(p -> p.getY()==top).count();
                check(form==PathShapeParameter.Form.COLUMN?base==tip && base>1:base==1 && tip==1,"column_flat_ends_crystal_tips_tree_trunk");
            }
        }
        var malformedShape=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,create).getOrThrow().getAsJsonObject();
        malformedShape.addProperty("shape","unknown");
        check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,malformedShape).error().isPresent(),"unknown_crystal_shape_rejected");
        check(((PathGraphNode.Choice)definition.controls(create).getFirst()).options().size()==5,"five_crystal_shape_options");
        var shapeConfigured=definition.withShape(create.withActionTier(7),true);
        var decoded=PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,shapeConfigured).getOrThrow()).getOrThrow();
        check(definition.parameters(decoded).shell() && definition.parameters(decoded).tier()==7,"inline_shape_and_tier_roundtrip");
        var shellGraph=new PathAbilityDesign.Graph(List.of(shapeConfigured),List.of(new PathAbilityDesign.Edge("root.0","create")));
        var shellNbt=PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,shellGraph).getOrThrow();
        check(PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,shellNbt).getOrThrow().equals(shellGraph),"shell_graph_survives_menu_nbt_sync");
        var shellDesign=PathAbilityDesign.EMPTY.with(SrpsPaths.PRESERVATION,shellGraph);
        var shellBuffer=Unpooled.buffer();
        try {
            PathAbilityDesign.STREAM_CODEC.encode(shellBuffer,shellDesign);
            check(PathAbilityDesign.STREAM_CODEC.decode(shellBuffer).equals(shellDesign),"shell_design_survives_attachment_network_sync");
        } finally {shellBuffer.release();}
        check(definition.controls(create).size()==2,"crystallize_exposes_shape_choice_and_quantity_tier");
        var oldGraph=JsonParser.parseString("{\"nodes\":[{\"id\":\"shape\",\"kind\":\"crystal_shape\",\"x\":0,\"y\":0,\"shell\":true},{\"id\":\"create\",\"kind\":\"amber_create\",\"x\":1,\"y\":0,\"tier\":7}],\"edges\":[{\"from\":\"root.0\",\"to\":\"shape\"},{\"from\":\"shape\",\"to\":\"create\"}]}");
        var migrated=PathAbilityDesign.Graph.CODEC.parse(JsonOps.INSTANCE,oldGraph).getOrThrow();
        check(PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE,oldGraph)).getOrThrow().equals(migrated),"legacy_shape_migrates_from_saved_nbt");
        check(migrated.nodes().size()==1 && definition.parameters(migrated.nodes().getFirst()).shell()
            && definition.parameters(migrated.nodes().getFirst()).tier()==7 && migrated.edges().equals(List.of(new PathAbilityDesign.Edge("root.0","create"))),"legacy_shape_graph_migrates_into_crystallize");
        var malformedLegacy=oldGraph.deepCopy().getAsJsonObject();malformedLegacy.getAsJsonArray("nodes").get(0).getAsJsonObject().add("id",new JsonObject());
        check(PathAbilityDesign.Graph.CODEC.parse(JsonOps.INSTANCE,malformedLegacy).error().isPresent(),"malformed_legacy_graph_is_rejected_without_coercion");
        check(new PathShapeParameter(PathShapeParameter.Form.WALL,Direction.NORTH).offsets(1,2).size()==25,"wall_algorithm_expands_in_plane");
        var expandedShell=shape.offsets(1,2);
        check(expandedShell.size()==62 && expandedShell.stream().noneMatch(p -> p.equals(BlockPos.ZERO)),"shell_algorithm_preserves_empty_interior");
        var amberState=new PathAbilityDesign.Node("state",SrpsAbilityNodes.AMBER_STATE,0,0);
        var coating=new PathAbilityDesign.Node("coat",SrpsAbilityNodes.AMBER_COATING,0,0);
        var coatDefinition=coating.kind().definition();
        var coatInputs=coatDefinition.requirements(coating,new PathNodeFlow(),SrpsTriggers.HIT,true,false);
        check(coatInputs.stream().filter(PathGraphNode.Requirement::optional).map(PathGraphNode.Requirement::label).toList()
            .equals(List.of("srps.parameter.entities","srps.parameter.block","srps.parameter.number")), "coating_accepts_targets_blocks_and_duration_bonus");
        var tiers=coatDefinition.paletteVariants(coating);
        check(tiers.size()==8 && tiers.getLast().setting()==3 && coating.configuration().exclusivePath()==SrpsPaths.PRESERVATION,
            "eight_preservation_coating_tiers_up_to_triple_bonus");
        for(var variant:tiers) {
            var saved=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,variant).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,saved).getOrThrow().equals(variant),"coating_tier_nbt_roundtrip");
        }
        check(amberState.configuration().exclusivePath()==SrpsPaths.PRESERVATION,"amber_state_is_preservation_exclusive");
        var stateRequirements=amberState.kind().definition().requirements(amberState,new PathNodeFlow(),SrpsTriggers.HIT,true,false);
        check(stateRequirements.stream().filter(requirement -> requirement.label().equals("srps.parameter.block") || requirement.label().equals("srps.parameter.position")).count()==2
            && stateRequirements.stream().filter(requirement -> !requirement.label().equals("srps.parameter.flow")).allMatch(PathGraphNode.Requirement::optional),"amber_state_reuses_two_optional_parameters");
        amberState.kind().definition().validateSource(amberState,new PathNodeFlow(),SrpsTriggers.HIT);
        check(amberState.kind().definition().paletteVariants(amberState).size()==2,"amber_state_has_two_modes");
        for(var variant:amberState.kind().definition().paletteVariants(amberState)) {
            var data=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,variant).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,data).getOrThrow().equals(variant),"amber_state_mode_codec_roundtrip");
        }
        var growth=new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0);
        check(growth.kind().definition().tier(growth).current()==3 && growth.kind().definition().paletteVariants(growth).size()==5,"growth_defaults_to_three_with_five_variants");
        var legacyGrowth=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,growth).getOrThrow().getAsJsonObject();
        legacyGrowth.addProperty("tier",10);
        check(growth.kind().definition().tier(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,legacyGrowth).getOrThrow()).current()==5,"legacy_growth_ten_migrates_to_five");
        rejects(() -> growth.kind().definition().advance(growth,new PathNodeFlow()));
        growth.kind().definition().advance(growth,flow);
        check(flow.crystals && flow.growth && flow.copy().crystals && flow.copy().growth,"growth_flow_preserves_crystals");
        var ids=List.of(UUID.randomUUID());
        var growingFrame=frame.withDeadline(100).withCrystals(ids).withGrowth(ids).withTargets(List.of()).withDirection(Vec3.ZERO)
            .withValue(4.0).withCharge("growth").withFilters(1).withBlock(blocks).withPosition(null)
            .provideParameters(SrpsPaths.PRESERVATION.definition().parameters());
        check(growingFrame.crystals().equals(ids) && growingFrame.growth().equals(ids) && frame.crystals().isEmpty(),"crystal_references_survive_frame_updates_without_mutating_input");
        check(growingFrame.deadline()==100 && growingFrame.withDeadline(200).deadline()==100 && frame.deadline()==Long.MAX_VALUE,"growth_deadline_survives_parameters_without_extending_or_mutating_siblings");
        for(int waves=1;waves<=5;waves++) {
            var configured=growth.withActionTier(waves);
            check(((AmberGrowthNode)configured.kind().definition()).parameters(configured).waves()==waves,"tier_preserves_growth_wave_count");
        }
        rejects(() -> growth.withActionTier(6));
        check(growth.kind().definition().type().inputs().stream().noneMatch(port -> port.type()==PathNodeType.ValueType.NUMBER)
            && !growth.kind().definition().consumes(growth,"srps.parameter.number")
            && !growth.kind().definition().consumes(growth,"srps.parameter.result_number"),"growth_has_no_quantity_input_or_consumption");
        check(growth.kind().definition().type().inputs().stream().noneMatch(port -> port.type()==PathNodeType.ValueType.VECTOR)
            && !growth.kind().definition().consumes(growth,"srps.parameter.direction"),"six_face_growth_has_no_direction_input");
        for(var kind:List.of(SrpsAbilityNodes.AMBER_CREATE,SrpsAbilityNodes.AMBER_GROWTH)) {
            var node=new PathAbilityDesign.Node("amber",kind,0,0);
            check(node.configuration().exclusivePath()==SrpsPaths.PRESERVATION,"amber_exclusive");
            check(node.affinity(SrpsPaths.PRESERVATION)==PathNodeAffinities.Status.POOR,"amber_blocks_have_poor_preservation_affinity");
            node.configuration().validateAvailable(SrpsPaths.PRESERVATION);
            node.configuration().validateAvailable(SrpsPaths.ERUDITION);
            node.configuration().validateAvailable(SrpsPaths.TRAILBLAZE);
            kind.definition().validateParameters(node,SrpsPaths.PRESERVATION.definition().parameters());
            kind.definition().validateParameters(node,List.of());
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().equals(node),"amber_codec_roundtrip");
        }
    }

    private static void explosionChecks() {
        var node=new PathAbilityDesign.Node("explosion",SrpsAbilityNodes.EXPLOSION,0,0);
        var definition=(ExplosionNode)node.kind().definition();
        check(definition.type().inputs().size()==2 && definition.type().inputs().stream().allMatch(PathNodeType.Port::optional),"explosion_optional_inputs");
        check(definition.paletteVariants(node).size()==5,"explosion_five_tiers");
        check(definition.requirements(node,new PathNodeFlow(),SrpsTriggers.HIT,true,false).stream()
            .filter(r -> !r.label().equals("srps.parameter.flow")).allMatch(r -> r.optional() && !r.available()),"explosion_defaults_without_inputs");
        for(var mode:ExplosionNode.Mode.values())for(int tier=1;tier<=5;tier++) {
            var configured=definition.configure(node,new ExplosionNode.Settings(mode,tier));
            check(configured.configuration().exclusivePath()==SrpsPaths.ELATION && configured.affinity(SrpsPaths.ELATION)==PathNodeAffinities.Status.GOOD
                && configured.affinity(SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.CONFLICT,"explosion_exclusive_all_modes_and_tiers");
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().equals(configured),"explosion_settings_round_trip");
            check(definition.parameters(configured.withActionTier(5)).mode()==mode,"explosion_tier_preserves_mode");
            check(definition.parameters(configured).strength()==new int[]{1,4,8,16,32}[tier-1],"explosion_tier_strength");
            check(configured.cost()==new int[]{5,8,11,14,17}[tier-1],"explosion_tier_cost");
            check(configured.cost(SrpsPaths.ELATION)==11,"elation_explosion_cost_uses_tier_three");
            encoded.getAsJsonObject().addProperty("tier",6);
            var legacy=PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow();
            check(definition.parameters(legacy).tier()==5 && definition.parameters(legacy).mode()==mode,"explosion_legacy_sixth_tier_maps_to_fifth");
            encoded.getAsJsonObject().addProperty("tier",7);
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).error().isPresent(),"explosion_rejects_invalid_tier_decode");
        }
        rejects(() -> definition.withActionTier(node,0));
        rejects(() -> definition.withActionTier(node,7));
        var encoded=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow();
        encoded.getAsJsonObject().addProperty("mode","unknown");
        check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).error().isPresent(),"explosion_rejects_unknown_mode");
        check(definition.usesTriggerParameter(node,new PathNodeFlow(),SrpsTriggers.BLOCK_INTERACT,SrpsTriggers.BLOCK_INTERACT.outputs().stream()
            .filter(p -> p.type()==PathNodeType.ValueType.POSITION).findFirst().orElseThrow()),"explosion_consumes_event_position");
    }

    private PathNodeRegistrationChecks() {}

    private static void resizeChecks() {
        var node = new PathAbilityDesign.Node("resize", SrpsAbilityNodes.RESIZE, 0, 0);
        var definition = (ResizeNode)node.kind().definition();
        var plan = PathNodeUnlocks.plan(node.kind());
        check(plan.owner() == SrpsPaths.ELATION && plan.branches().size() == 10, "resize_unlocks");
        rejects(() -> definition.advance(node, new PathNodeFlow()));
        var flow = new PathNodeFlow(SrpsTriggers.HIT, SrpsPaths.ELATION);
        var requirements = definition.requirements(node, flow, SrpsTriggers.HIT, true, false);
        check(requirements.get(1).available() && !requirements.get(1).optional()
            && !requirements.get(2).available() && requirements.get(2).optional(), "resize_trigger_entity_without_duration");
        flow.value = true;
        check(definition.requirements(node, flow, SrpsTriggers.HIT, true, false).get(2).available(), "resize_explicit_duration");
        flow.advance(node);
        check(flow.target == node.kind(), "resize_provides_targets");
        for (boolean shrink : List.of(false, true)) for (int tier = 1; tier <= 10; tier++) {
            var configured = definition.configure(node, new ResizeNode.Settings(shrink, 1)).withActionTier(tier);
            var encoded = PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE, configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow().equals(configured), "resize_round_trip");
            check(Math.abs(definition.setting(configured) - Math.pow(shrink ? .85 : 1.15, tier)) < 1e-8, "resize_factor");
            check(configured.cost() == Math.round(200 * Math.pow(1.3, tier - 1)) / 100.0, "resize_cost");
            check(configured.cost(SrpsPaths.ELATION) == 5.71, "elation_resize_cost_uses_tier_five");
            check(plan.branches().get(tier - 1).price() == Math.round(20 * Math.pow(1.35, tier - 1)), "resize_points");
        }
        rejects(() -> node.withActionTier(0));
        rejects(() -> node.withActionTier(11));
    }

    public static void run() {
        mediaChecks();
        ParticlePlacementChecks.run();
        randomChecks();
        amberChecks();
        explosionChecks();
        resizeChecks();
        var elation=SrpsPaths.ELATION;
        check(elation.enabled() && elation.definition().abilities(),"elation_open");
        for(var kind:PathAbilityDesign.Kind.availableTypes()) {
            var node=new PathAbilityDesign.Node("elation_check",kind,0,0);
            if(node.configuration().exclusivePath()==null)check(node.affinity(elation)==(kind==SrpsAbilityNodes.RANDOM_DECIMAL
                ?PathNodeAffinities.Status.GOOD:PathNodeAffinities.Status.POOR),"elation_common_affinity_distinguishes_randomness");
        }
        var illusion=new PathAbilityDesign.Node("elation_transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0);
        check(illusion.configuration().exclusivePath()==elation && illusion.affinity(elation)==PathNodeAffinities.Status.GOOD,"transfigure_elation_exclusive");
        check(illusion.affinity(SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.CONFLICT,"foreign_transfigure_conflicts");
        check(elation.definition().palette().orElseThrow().equals(new PathDefinition.Palette(0x54232C,0xC4392D,0xFFB27B)),"elation_palette");
        var death=SrpsTriggers.ENTITY_DEATH;
        check(death.exclusivePath()==elation && death.available(elation) && !death.available(SrpsPaths.TRAILBLAZE),"death_trigger_ownership");
        check(death.hasEventEntity() && death.hasEventValue() && death.instantiate().accepts(1)
            && !death.instantiate().accepts(0) && !death.instantiate().accepts(Double.NaN),"death_trigger_contract");
        var deathRule=new PathAbilityRule(death,List.of());
        check(PathAbilityRule.CODEC.parse(JsonOps.INSTANCE,PathAbilityRule.CODEC.encodeStart(JsonOps.INSTANCE,deathRule).getOrThrow()).getOrThrow().equals(deathRule),"death_trigger_round_trip");
        waitChecks();
        var mark=new PathAbilityDesign.Node("mark",SrpsAbilityNodes.APPLY_HUNT_MARK,0,0);
        int[] markCosts={1,2,4,6,8};
        for(int tier=1;tier<=markCosts.length;tier++) {
            check(mark.withActionTier(tier).cost(SrpsPaths.HUNT)==markCosts[tier-1],"apply_hunt_mark_tier_cost");
        }
        check(mark.kind().configurable(),"apply_hunt_mark_opens_tier_selection");
        var detonate=new PathAbilityDesign.Node("detonate",SrpsAbilityNodes.DETONATE_HUNT_MARK,0,0);
        check(!detonate.kind().configurable() && detonate.cost(SrpsPaths.HUNT)==1,"detonate_hunt_mark_direct_placement");
        var collision=new PathAbilityDesign.Node("collision",SrpsAbilityNodes.COLLISION,0,0);
        var definition=(net.luoshu.srps.neoforge.system.path.content.CollisionNode)collision.kind().definition();
        for(int limit=1;limit<=5;limit++) {
            var configured=definition.configure(collision,limit);
            check(configured.cost(SrpsPaths.TRAILBLAZE)==limit,"collision_cost_per_hit");
            var saved=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow().equals(configured),"collision_limit_roundtrip");
        }
        rejects(() -> definition.configure(collision,0));
        rejects(() -> definition.configure(collision,6));
        var legacyFilter=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,
            new PathAbilityDesign.Node("filter",SrpsAbilityNodes.FILTER,12,24)).getOrThrow().getAsJsonObject();
        for(int mode=0;mode<=4;mode++) {
            legacyFilter.addProperty("preset",mode);
            var migrated=PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,legacyFilter).getOrThrow();
            check(migrated.id().equals("filter") && migrated.x()==12 && migrated.y()==24 && (mode==0
                ? migrated.kind()==SrpsAbilityNodes.COLLISION && migrated.setting()==1
                : migrated.kind()==SrpsAbilityNodes.FILTER && migrated.preset()==mode-1),"legacy_filter_modes_retain_identity");
        }
        graphLimitChecks();
        blockChecks();
        blockRangeChecks();
        var healthRule=new PathAbilityRule(SrpsTriggers.HEALTH_CHANGE,List.of());
        healthRule.validateAvailable(SrpsPaths.ABUNDANCE);
        healthRule.validateAvailable(SrpsPaths.ERUDITION);
        for(var path:PathType.values())if(path!=SrpsPaths.ABUNDANCE && path!=SrpsPaths.ERUDITION)rejects(() -> healthRule.validateAvailable(path));
        check(PathAbilityRule.CODEC.parse(JsonOps.INSTANCE,PathAbilityRule.CODEC.encodeStart(JsonOps.INSTANCE,healthRule).getOrThrow()).getOrThrow().equals(healthRule),"health_direction_roundtrip");
        var negative=new PathAbilityRule(SrpsTriggers.HEALTH_CHANGE.instantiate(PathAbilityRule.ChangeDirection.NEGATIVE),List.of());
        rejects(() -> negative.validateAvailable(SrpsPaths.ABUNDANCE));
        check(PathAbilityRule.ChangeDirection.NEGATIVE.matches(-2) && !PathAbilityRule.ChangeDirection.NEGATIVE.matches(2),"direction_contract_supports_negative_changes_separately_from_availability");
        for(double delta:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY})
            check(!healthRule.source().accepts(delta),"positive_lock_rejects_nonpositive_or_nonfinite_changes");
        check(healthRule.source().accepts(.25),"positive_lock_accepts_actual_fractional_health_increase");

        for(var owner:PathType.values()) {
            var owned=new PathNodeType<>(ResourceLocation.parse("test:owned"),PathNodeType.Role.RESULT,PathType.CODEC,
                SrpsPaths.TRAILBLAZE,List.of(),List.of(),owner);
            var ownershipRegistry=new PathNodeRegistry();ownershipRegistry.register(owned);ownershipRegistry.freeze();
            for(var parameter:PathType.values()) {
                var instance=owned.instantiate(parameter);
                var encoded=ownershipRegistry.codec().encodeStart(JsonOps.INSTANCE,instance).getOrThrow();
                var decoded=ownershipRegistry.codec().parse(JsonOps.INSTANCE,encoded).getOrThrow();
                check(decoded.exclusivePath()==owner,"every_parameter_preserves_its_type_s_registered_ownership");
                for(var candidate:PathType.values()) {
                    if(candidate.acceptsNodesFrom(owner))decoded.validateAvailable(candidate);
                    else rejects(() -> decoded.validateAvailable(candidate));
                }
            }
        }
        var input=new PathNodeType.Port("amount",PathNodeType.ValueType.NUMBER,false);
        var outputs=new ArrayList<>(List.of(new PathNodeType.Port("first",PathNodeType.ValueType.NUMBER,false),
            new PathNodeType.Port("second",PathNodeType.ValueType.NUMBER,false)));
        var allocator=new PathNodeType<>(ResourceLocation.parse("test:allocate"),PathNodeType.Role.REGISTRAR,
            Allocation.CODEC,new Allocation(.5,.5),List.of(input),outputs);
        outputs.clear();
        check(allocator.outputs().size()==2,"type_must_own_its_port_list");
        check(allocator.accepts("amount",allocator,"first"),"numeric_ports_connect_by_name_and_type");
        check(!allocator.accepts("missing",allocator,"first"),"missing_port_rejected");
        var result=new PathNodeType<>(ResourceLocation.parse("test:result"),PathNodeType.Role.RESULT,Codec.BOOL,true,
            List.of(new PathNodeType.Port("enabled",PathNodeType.ValueType.BOOLEAN,false)),List.of(),SrpsPaths.TRAILBLAZE);
        check(allocator.instantiate().exclusivePath()==null,"unconfigured_types_are_common");
        check(result.instantiate().exclusivePath()==SrpsPaths.TRAILBLAZE,"registration_declares_ownership_without_kind");
        result.instantiate().validateAvailable(SrpsPaths.TRAILBLAZE);
        result.instantiate().validateAvailable(SrpsPaths.HUNT);
        check(result.instantiate(false).exclusivePath()==SrpsPaths.TRAILBLAZE,"all_branches_share_type_ownership");
        result.instantiate(false).validateAvailable(SrpsPaths.HUNT);
        check(!result.accepts("enabled",allocator,"second"),"number_does_not_implicitly_become_boolean");
        rejects(() -> new PathNodeType<>(ResourceLocation.parse("test:invalid"),PathNodeType.Role.REGISTRAR,
            Allocation.CODEC,new Allocation(2,0),List.of(),List.of()));
        rejects(() -> new PathNodeType<>(ResourceLocation.parse("test:invalid"),PathNodeType.Role.REGISTRAR,
            Allocation.CODEC,new Allocation(.5,.5),List.of(input,input),List.of()));
        rejects(() -> allocator.instantiate(new Allocation(Double.NaN,.5)));
        rejects(() -> allocator.instantiate(new Allocation(Double.POSITIVE_INFINITY,.5)));
        rejects(() -> allocator.instantiate(new Allocation(-.1,.5)));
        var registry=new PathNodeRegistry();registry.register(allocator);registry.register(result);
        rejects(() -> registry.register(allocator));
        var earlyCodec=registry.codec();
        var unqualified=registry.register(new PathNodeType<>(ResourceLocation.parse("minecraft:unqualified"),PathNodeType.Role.RESULT,Codec.BOOL,true,List.of(),List.of()));
        check(earlyCodec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"unqualified\"}")).getOrThrow().equals(unqualified.instantiate()),"node_codec_retains_resourcelocation_namespace_semantics_and_observes_later_registration");
        registry.freeze();registry.freeze();rejects(() -> registry.register(result));
        var codec=registry.codec();
        var exclusive=result.instantiate();
        var restored=codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,exclusive).getOrThrow()).getOrThrow();
        check(restored.exclusivePath()==SrpsPaths.TRAILBLAZE,"decoded_instance_uses_registered_ownership");
        restored.validateAvailable(SrpsPaths.HUNT);
        var configured=allocator.instantiate(new Allocation(.25,.75));
        check(codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,configured).getOrThrow()).getOrThrow().equals(configured),"custom_type_round_trip_without_kind_enum");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"test:allocate\"}")).getOrThrow().equals(allocator.instantiate()),"default_parameters_lower_entry_cost");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"test:missing\"}")).error().isPresent(),"unknown_type_cannot_fall_back");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"test:allocate\",\"parameters\":{\"first\":2,\"second\":0}}")).error().isPresent(),"malformed_explicit_parameters_cannot_fall_back");
        var imposter=new PathNodeType<>(allocator.id(),PathNodeType.Role.REGISTRAR,Allocation.CODEC,allocator.defaults(),allocator.inputs(),allocator.outputs());
        check(codec.encodeStart(JsonOps.INSTANCE,imposter.instantiate()).error().isPresent(),"same_id_does_not_authorize_a_foreign_definition");
        rejects(() -> new PathAbilityDesign.Node("node",SrpsAbilityNodes.RATIO,0,0,configured));
        graphChecks();
        judgmentChecks();
        System.out.println("node_registration_checks_passed_typed_ports_defaults_bounds_frozen_registry_json_nbt_network_and_current_graph_validation");
    }

    private static void waitChecks() {
        var kind=SrpsAbilityNodes.WAIT_TRIGGER;
        var definition=(WaitTriggerNode)kind.definition();
        var node=new PathAbilityDesign.Node("wait",kind,0,0);
        check(node.setting()==1,"wait_defaults_to_one_second");
        for(int seconds=1;seconds<=5;seconds++) {
            var configured=definition.configure(node,seconds);
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().equals(configured),"wait_duration_roundtrip");
        }
        rejects(() -> definition.configure(node,0));rejects(() -> definition.configure(node,6));
        check(definition.provided(node).equals(List.of("srps.parameter.flow")),"wait_provides_trigger");
        var state=new PathAbilityCircuitState();int[] calls={0};
        state.defer(SrpsPaths.TRAILBLAZE,0,100,() -> {
            check(!state.sourceReady(SrpsPaths.TRAILBLAZE,0,100),"source_blocked_before_continuation_executes");
            calls[0]++;
            state.defer(SrpsPaths.TRAILBLAZE,0,120,() -> calls[0]++);
        });
        state.resume(99);check(calls[0]==0,"wait_never_resumes_early");
        state.resume(100);check(calls[0]==1,"wait_resumes_once_at_deadline");
        check(!state.sourceReady(SrpsPaths.TRAILBLAZE,0,119) && state.sourceReady(SrpsPaths.TRAILBLAZE,0,120),"source_cooldown_lasts_exactly_twenty_ticks");
        check(state.sourceReady(SrpsPaths.TRAILBLAZE,1,100) && state.sourceReady(SrpsPaths.ABUNDANCE,0,100),"cooldown_isolates_source_and_path");
        state.resume(119);check(calls[0]==1,"chained_wait_preserves_its_own_deadline");
        state.resume(120);check(calls[0]==2 && !state.sourceReady(SrpsPaths.TRAILBLAZE,0,139),"chained_wait_extends_cooldown");
        state.defer(SrpsPaths.TRAILBLAZE,0,140,() -> calls[0]++);
        state.defer(SrpsPaths.ABUNDANCE,0,140,() -> calls[0]++);
        state.clearPath(SrpsPaths.TRAILBLAZE);state.resume(140);
        check(calls[0]==3,"path_cleanup_cancels_only_its_pending_work");
        for(int i=0;i<128;i++)check(state.defer(SrpsPaths.TRAILBLAZE,0,200,() -> calls[0]++),"bounded_queue_accepts_capacity");
        check(!state.defer(SrpsPaths.TRAILBLAZE,0,200,() -> calls[0]++),"bounded_queue_rejects_overflow");
        state.clear();state.resume(200);check(calls[0]==3,"runtime_reset_cancels_all_pending_work");
    }

    private static void blockChecks() {
        var transfigure=new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0);
        var transfigureDefinition=transfigure.kind().definition();
        rejects(() -> transfigureDefinition.validateSource(transfigure,new PathNodeFlow(),SrpsTriggers.HIT));
        transfigureDefinition.validateSource(transfigure,new PathNodeFlow(),SrpsTriggers.BLOCK_INTERACT);
        var suppliedBlock=new PathNodeFlow();suppliedBlock.block=true;
        transfigureDefinition.validateSource(transfigure,suppliedBlock,SrpsTriggers.HIT);
        transfigureDefinition.advance(transfigure,suppliedBlock);
        check(suppliedBlock.target==SrpsAbilityNodes.TRANSFIGURE,"transfigure_provides_its_entity_to_downstream_actions");
        check(transfigureDefinition.requirements(transfigure,new PathNodeFlow(),SrpsTriggers.BLOCK_INTERACT,true,true).stream()
            .anyMatch(p -> p.label().equals("srps.parameter.number") && p.optional()),"duration_is_optional");
        check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,transfigure).getOrThrow()).getOrThrow().equals(transfigure),"transfigure_nbt_roundtrip");
        check(TransfiguredBlocks.durationTicks(1)==20
            && TransfiguredBlocks.durationTicks(.01)==1,"seconds_convert_to_ticks_without_truncating_positive_durations");
        for(double invalid:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY,Double.MAX_VALUE})
            check(TransfiguredBlocks.durationTicks(invalid)==0,"invalid_durations_cannot_mutate_blocks");
        var blockDefinition=(EntityBlockNode)SrpsAbilityNodes.ENTITY_BLOCK.definition();
        var blockNode=new PathAbilityDesign.Node("entity_block",SrpsAbilityNodes.ENTITY_BLOCK,0,0);
        var defaultBlockFlow=new PathNodeFlow();blockDefinition.advance(blockNode,defaultBlockFlow);
        check(defaultBlockFlow.target==SrpsAbilityNodes.SELF && defaultBlockFlow.position && defaultBlockFlow.block,"entity_block_defaults_to_self_and_provides_both_values");
        check(blockDefinition.type().inputs().getFirst().optional() && blockDefinition.requirements(blockNode,new PathNodeFlow(),SrpsTriggers.HIT,true,true).get(1).optional(),"entity_block_input_and_feedback_are_optional");
        var blockFlow=new PathNodeFlow();blockFlow.target=SrpsAbilityNodes.SELF;blockDefinition.advance(blockNode,blockFlow);
        check(blockFlow.position && blockFlow.block,"entity_block_provides_both_values");
        for(var mode:EntityBlockNode.Mode.values()) {
            var configured=blockDefinition.configure(blockNode,mode);
            var json=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow().equals(configured),"entity_block_side_roundtrip");
            var snapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(List.of(configured),List.of()),Collections.nCopies(5,PathAbilityRule.DEFAULT));
            check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"entity_block_side_share_roundtrip");
        }
        var exact=new PathPositionParameter(new Vec3(-1.25,64.75,3.5),Optional.empty());
        rejects(() -> new PathPositionParameter(new Vec3(Double.NaN,0,0),Optional.empty()));
        var exactFrame=PathAbilityExecution.Frame.empty().withPosition(exact).withValue(2.0).withFilters(1);
        check(exactFrame.position()==exact,"precise_position_survives_other_field_updates");
        var positionDefinition=(EntityPositionNode)SrpsAbilityNodes.ENTITY_POSITION.definition();
        var filterDefinition=(EntityTypeFilterNode)SrpsAbilityNodes.ENTITY_TYPE_FILTER.definition();
        var precisePlan=PathNodeUnlocks.plan(SrpsAbilityNodes.PRECISE_SELECTION);
        var precise=(PreciseSelectionNode)precisePlan.kind().definition();
        check(precisePlan.owner()==SrpsPaths.ERUDITION && precisePlan.level()==20,"precise_selection_erudition_unlock");
        var choices=(PathGraphNode.Choice)precise.controls(precisePlan.initial()).getFirst();
        check(choices.options().size()==9,"precise_selection_modes");
        for (int i=0;i<choices.options().size();i++) {
            var configured=((PathGraphNode.Option)choices.options().get(i)).update().apply(precisePlan.initial());
            var saved=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,configured).getOrThrow();
            check(precise.parameters(configured)==i && PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,saved).getOrThrow().equals(configured),"precise_selection_mode_roundtrip");
        }
        var arrowFilter=((PathGraphNode.Option)choices.options().get(1)).update().apply(precisePlan.initial());
        check(precise.parameters(precisePlan.initial())==0 && precise.parameters(arrowFilter)==1,"precise_selection_switch");
        rejects(() -> precise.configure(arrowFilter,choices.options().size()));
        rejects(() -> precise.advance(arrowFilter,new PathNodeFlow()));
        for(var configured:List.of(positionDefinition.configure(new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0),true),
            arrowFilter,
            filterDefinition.configure(new PathAbilityDesign.Node("filter",SrpsAbilityNodes.ENTITY_TYPE_FILTER,0,0),2))) {
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,configured).getOrThrow()).getOrThrow().equals(configured),"new_node_options_survive_nbt");
            var snapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(List.of(configured),List.of()),Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.BLOCK_BREAK,List.of())));
            check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"new_nodes_and_block_triggers_survive_sharing");
        }
        rejects(() -> filterDefinition.configure(new PathAbilityDesign.Node("filter",SrpsAbilityNodes.ENTITY_TYPE_FILTER,0,0),3));
        var pos=new BlockPos.MutableBlockPos(-3,64,9);
        var block=new PathBlockParameter(pos);
        pos.set(1,2,3);
        check(block.pos().equals(new BlockPos(-3,64,9)) && block.owner().isEmpty(),"block_position_is_a_snapshot_with_optional_ownership");
        var frame=PathAbilityExecution.Frame.empty().withValue(2.0);
        var branch=frame.withBlock(block);
        check(branch.position().pos().equals(Vec3.atCenterOf(block.pos())),"block_provides_center_position");
        check(frame.block()==null && branch.block()==block && branch.value().equals(frame.value()),"assigning_a_block_isolates_branches_and_preserves_other_parameters");
        var constant=new PathAbilityDesign.Node("block_constant",SrpsAbilityNodes.CONSTANT,0,0);
        var ratio=new PathAbilityDesign.Node("block_ratio",SrpsAbilityNodes.RATIO,0,0);
        var output=ratio.execute(null,constant.execute(null,branch));
        check(output.block()==block && output.value()!=null,"block_survives_multiple_existing_nodes");
        check(branch.withBlock(null).block()==null && branch.block()==block,"clearing_a_block_does_not_change_sibling_frames");
        var targets=new ArrayList<Entity>();
        var updated=branch.withTargets(targets).withDirection(new Vec3(0,1,0)).withCharge("stored").withFilters(7).withValue(5.0);
        check(updated.block()==block && updated.value()==5.0 && updated.direction().y==1 && updated.charge().equals("stored") && updated.filters()==7,
            "field_updates_preserve_block_and_previous_updates");
        check(branch.value()==2.0 && branch.direction().equals(Vec3.ZERO) && branch.charge()==null && branch.filters()==0,
            "field_updates_never_mutate_the_source_branch");
        targets.add(null);
        check(updated.targets().isEmpty(),"frame_snapshots_caller_owned_target_lists");
        try {updated.targets().add(null);throw new AssertionError("mutable_frame_targets");}
        catch(UnsupportedOperationException expected) {}
        check(updated.withValue(null).value()==null && updated.withCharge(null).charge()==null,"nullable_parameters_can_be_explicitly_cleared");
        var flow=new PathNodeFlow();flow.block=true;
        var copied=flow.copy();copied.block=false;
        check(flow.block && !copied.block,"block_availability_is_copied_independently_for_each_branch");
        var type=new PathNodeType<>(ResourceLocation.parse("test:block"),PathNodeType.Role.REGISTRAR,Codec.BOOL,true,
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.BLOCK,false)),
            List.of(new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false),new PathNodeType.Port("direction",PathNodeType.ValueType.VECTOR,false)));
        check(type.accepts("position",type,"block") && !type.accepts("position",type,"direction"),"block_ports_do_not_accept_direction_vectors");
    }

    private static void blockRangeChecks() {
        var definition=(BlockRangeNode)SrpsAbilityNodes.BLOCK_RANGE.definition();
        var node=new PathAbilityDesign.Node("block_range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        check(node.setting()==3 && node.cost()==3,"block_range_defaults_to_three_blocks_and_three_cost");
        for(double radius:new double[]{.01,1,3,7.5,8}) {
            var configured=definition.configure(node,radius);
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().equals(configured),"block_range_radius_survives_nbt");
            var snapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(List.of(configured),List.of()),Collections.nCopies(5,PathAbilityRule.DEFAULT));
            check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"block_range_radius_survives_sharing");
        }
        for(double invalid:new double[]{0,-1,8.01,Double.NaN,Double.POSITIVE_INFINITY}) {
            rejects(() -> definition.configure(node,invalid));
            var json=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow().getAsJsonObject();json.addProperty("radius",invalid);
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,json).error().isPresent(),"invalid_saved_block_radius_rejected");
        }
        check(definition.configure(node,.01).cost()==1.5 && definition.configure(node,8.0).cost()==8,"block_range_uses_bounded_parameter_cost");
        var flow=new PathNodeFlow();
        rejects(() -> definition.validateSource(node,flow,SrpsTriggers.HIT));
        definition.validateSource(node,flow,SrpsTriggers.BLOCK_INTERACT);
        check(definition.requirements(node,flow,SrpsTriggers.BLOCK_INTERACT,true,true).get(1).available(),"block_event_supplies_required_position");
        check(!definition.requirements(node,flow,SrpsTriggers.HIT,true,true).get(1).available(),"missing_position_is_visible");
        flow.position=true;definition.validateSource(node,flow,SrpsTriggers.HIT);definition.advance(node,flow);
        check(flow.block && flow.position && !definition.overwrites(node,"srps.parameter.position") && definition.overwrites(node,"srps.parameter.block") && definition.consumes(node,"srps.parameter.position"),"block_range_reads_and_preserves_center_while_replacing_blocks");
        SrpsAbilityNodes.TRANSFIGURE.definition().validateSource(new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0),flow,SrpsTriggers.HIT);
        var center=new BlockPos(-3,64,9);
        var input=PathAbilityExecution.Frame.empty().withBlock(new PathBlockParameter(center)).withValue(2.0).withFilters(7).withCharge("stored");
        var frames=new ArrayList<PathAbilityExecution.Frame>();
        BlockRangeNode.select(input,8,pos -> true).forEach(frames::add);
        var positions=frames.stream().map(frame -> frame.block().pos()).collect(Collectors.toSet());
        check(frames.size()==2109 && positions.size()==2109,"maximum_radius_outputs_the_entire_sphere_without_duplicate_mutable_positions");
        check(positions.contains(center.offset(8,0,0)) && !positions.contains(center.offset(8,1,0)),"sphere_includes_boundary_and_excludes_outside_corners");
        var direction=new PathAbilityDesign.Node("toward_center",SrpsAbilityNodes.DIRECTION,0,0).withPreset(6);
        for(var frame:frames) {
            check(frame.position()==input.position(),"every_output_retains_the_same_range_center_and_owner");
            var origin=Vec3.atCenterOf(frame.block().pos());
            check(direction.execute(null,frame).motionDirection().resolve(origin).equals(input.position().pos().subtract(origin)),"downstream_direction_points_from_each_block_toward_the_range_center");
            check(frame.value()==2 && frame.filters()==7 && frame.charge().equals("stored") && frame.block().owner().isEmpty(),"output_preserves_upstream_context");
        }
        check(input.block().pos().equals(center),"selection_does_not_mutate_the_source_frame");
        var filtered=new ArrayList<PathAbilityExecution.Frame>();
        BlockRangeNode.select(input,1,pos -> !pos.equals(center)).forEach(filtered::add);
        check(filtered.size()==6,"unavailable_blocks_are_skipped_without_dropping_neighbors");
        check(!BlockRangeNode.select(PathAbilityExecution.Frame.empty(),8,pos -> true).iterator().hasNext(),"missing_position_produces_no_blocks");
        var precise=input.withPosition(new PathPositionParameter(new Vec3(-2,64.5,9.5),Optional.empty()));
        var fractional=new ArrayList<PathAbilityExecution.Frame>();
        BlockRangeNode.select(precise,.5,pos -> true).forEach(fractional::add);
        check(fractional.size()==2,"selection_respects_precise_input_position_and_fractional_radius");
        check(fractional.stream().allMatch(frame -> frame.position()==precise.position()),"fractional_input_center_survives_every_iteration_without_snapping_to_blocks");
        var buffer=Unpooled.buffer();
        try {
            var codec=ByteBufCodecs.fromCodec(PathAbilityDesign.Node.CODEC);var configured=definition.configure(node,7.5);
            codec.encode(buffer,configured);check(codec.decode(buffer).equals(configured) && !buffer.isReadable(),"block_range_network_roundtrip");
        } finally {buffer.release();}
    }

    private static void judgmentChecks() {
        for(var kind:PathAbilityRule.Condition.availableTypes())for(int preset=0;preset<kind.presets().size();preset++) {
            var condition=new PathAbilityRule.Condition(kind,preset);var node=condition.node();
            check(kind.definition().type().role()==PathNodeType.Role.MODIFIER,"judgments_use_the_shared_registered_modifier_type");
            check(condition.matches(true)==(preset==0) && condition.matches(false)==(preset!=0),"positive_and_negative_state_judgments");
            check(PathAbilityRule.Condition.CODEC.parse(JsonOps.INSTANCE,PathAbilityRule.Condition.CODEC.encodeStart(JsonOps.INSTANCE,condition).getOrThrow()).getOrThrow().equals(condition),"judgment_parameters_round_trip");
            check(node.cost(SrpsPaths.TRAILBLAZE)==1,"graph_judgments_have_one_fee_at_either_parameter");
            var graph=new PathAbilityDesign.Graph(List.of(node,new PathAbilityDesign.Node("heal",SrpsAbilityNodes.HEAL,0,0)),
                List.of(new PathAbilityDesign.Edge("root.0",node.id()),new PathAbilityDesign.Edge(node.id(),"heal")));
            check(graph.compile(1).size()==1 && PathAbilityCircuits.descendantsCost(graph,SrpsPaths.TRAILBLAZE,"root.0")==node.cost(SrpsPaths.TRAILBLAZE)+graph.nodes().getLast().cost(SrpsPaths.TRAILBLAZE),"judgments_pass_flow_and_enter_graph_budget");
            var rule=new PathAbilityRule(SrpsTriggers.MOVE,List.of(condition));
            var snapshot=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,rule));
            check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"shared_node_and_condition_parameters_survive_sharing");
        }
        for(String json:List.of("{\"kind\":\"low_health\",\"preset\":0}","{\"kind\":\"heal\",\"preset\":0}","{\"kind\":\"sprinting\",\"preset\":2}","{\"kind\":\"jumping\",\"preset\":-1}"))
            check(PathAbilityRule.Condition.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString(json)).error().isPresent(),"invalid_or_retired_judgment_rejected");
        rejects(() -> new PathAbilityRule.Condition(SrpsAbilityNodes.HEAL));
        rejects(() -> new PathAbilityRule.Condition(SrpsAbilityNodes.JUMPING,2));
    }

    private static void graphChecks() {
        var codec=PathAbilityDesign.Kind.INSTANCE_CODEC;
        check(PathAbilityDesign.Kind.nodeTypes().equals(PathAbilityDesign.Kind.availableTypes().stream()
            .map(kind -> kind.definition().type()).toList()),"registered_kinds_and_types_match_in_order");
        for(var kind:PathAbilityDesign.Kind.values()) {
            if(!(kind.definition() instanceof BuiltinGraphNode)) {
                var node=new PathAbilityDesign.Node("roundtrip",kind,53,-19);
                check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow()).getOrThrow().equals(node),"registered_node_uses_independent_parameters");
                continue;
            }
            var presets=new ArrayList<Integer>();presets.add(0);
            for(int i=1;i<kind.presets().size();i++)presets.add(i);
            if(kind==SrpsAbilityNodes.CONSTANT)for(int i=1;i<PathAbilityDesign.Node.MAX_CONSTANT;i++)presets.add(i);
            if(kind.terminal())for(int i=1;i<(kind==SrpsAbilityNodes.MOTION?2:1)*PathAbilityDesign.Node.MAX_ACTION_TIER;i++)presets.add(i);
            if(!kind.presets().isEmpty() && !kind.discrete())presets.addAll(List.of(1000,1100,kind.maximumPreset()));
            for(int preset:presets) {
                var node=new PathAbilityDesign.Node("roundtrip",kind,53,-19,preset);
                var adapted=node.configuration();
                var restored=new PathAbilityDesign.Node(node.id(),kind,node.x(),node.y(),codec.parse(NbtOps.INSTANCE,codec.encodeStart(NbtOps.INSTANCE,adapted).getOrThrow()).getOrThrow());
                check(restored.kind()==node.kind() && restored.preset()==node.preset() && restored.id().equals(node.id()) && restored.x()==node.x() && restored.y()==node.y(),"active settings and placement: "+kind);
                check(restored.setting()==node.setting() && restored.cost()==node.cost(),"settings_and_cost_preserved");
                var json=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow().getAsJsonObject();
                check(json.get("kind").getAsString().equals(kind.getSerializedName()) && json.keySet().equals(kind==SrpsAbilityNodes.RANGE?Set.of("id","kind","x","y","preset","range"):Set.of("id","kind","x","y","preset")),"save_retains_kind_id");
                check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow().equals(node),"json_round_trip");
            }
            check(kind.terminal()==List.of(SrpsAbilityNodes.HEAL,SrpsAbilityNodes.HARM,SrpsAbilityNodes.MOTION,SrpsAbilityNodes.SUPPORT).contains(kind),"result_classification_preserves_route_emission");
        }
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"srps:heal\",\"parameters\":{\"preset\":10}}")).error().isPresent(),"kind_specific_preset_validation");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"srps:constant\",\"parameters\":{\"preset\":20}}")).error().isPresent(),"constant_above_twenty_is_rejected");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"srps:read\",\"parameters\":{\"preset\":3}}")).error().isPresent(),"constant_is_no_longer_a_read_option");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"srps:affix\"}")).error().isPresent(),"removed_type_rejected");
        check(PathAbilityDesign.Kind.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString("\"base_value\"")).error().isPresent(),"removed_kind_rejected");
        var legacyConstant=JsonParser.parseString("{\"id\":\"old\",\"kind\":\"constant\",\"x\":0,\"y\":0,\"preset\":19}");
        check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,legacyConstant).getOrThrow().setting()==5,"legacy_constant_capped_at_five");
        var customRange=new PathAbilityDesign.Node("range_custom",SrpsAbilityNodes.RANGE,0,0,0).withRange(new PathAbilityDesign.RangeSettings(7.5,true,false));
        var customJson=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,customRange).getOrThrow();
        check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,customJson).getOrThrow().equals(customRange),"range_settings_roundtrip");
        var oversizedRange=customJson.deepCopy().getAsJsonObject();oversizedRange.getAsJsonObject("range").addProperty("radius",32.5);
        var limitedRange=PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,oversizedRange).getOrThrow();
        check(limitedRange.range().equals(new PathAbilityDesign.RangeSettings(8,true,false)),"saved_oversized_radius_is_capped_while_preserving_options");
        var customType=customRange.configuration();
        check(new PathAbilityDesign.Node("range_custom",SrpsAbilityNodes.RANGE,0,0,codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,customType).getOrThrow()).getOrThrow()).equals(customRange),"range_registration_roundtrip");
        var customSnapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(List.of(customRange),List.of()),Collections.nCopies(5,PathAbilityRule.DEFAULT));
        check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,customSnapshot)).equals(customSnapshot),"range_share_roundtrip");
        var buffer=Unpooled.buffer();
        try {
            var stream=ByteBufCodecs.fromCodec(codec);var node=PathAbilityDesign.Node.module("n",SrpsAbilityNodes.RATIO,0,0).withPreset(1250).configuration();
            stream.encode(buffer,node);check(stream.decode(buffer).equals(node) && !buffer.isReadable(),"registered_network_round_trip");
        } finally {buffer.release();}
        rejects(() -> PathAbilityDesign.Kind.valueOf("event_value"));
        var retired=JsonParser.parseString("""
            {"nodes":[{"id":"retired","kind":"event_value","x":0,"y":0},{"id":"scale","kind":"ratio","x":1,"y":2,"preset":0}],
             "edges":[{"from":"root.0","to":"retired"},{"from":"retired","to":"scale"}]}
            """);
        var migrated=PathAbilityDesign.Graph.CODEC.parse(JsonOps.INSTANCE,retired).getOrThrow();
        check(migrated.nodes().size()==1 && migrated.nodes().getFirst().kind()==SrpsAbilityNodes.RATIO && migrated.edges().isEmpty(),
            "retired_reader_is_removed_without_connecting_a_different_number");
        for(var kind:List.of(SrpsAbilityNodes.DAMAGE_RATIO,SrpsAbilityNodes.REPRISAL,SrpsAbilityNodes.ASSIMILATE)) {
            var instance=new PathAbilityDesign.Node("exclusive",kind,0,0);
            rejects(() -> kind.definition().validateParameters(instance,List.of()));
            kind.definition().validateParameters(instance,List.of(SrpsPaths.RAVAGE));
        }
        var kinds=List.of(SrpsAbilityNodes.CONSTANT,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL);
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.size();i++) {
            nodes.add(PathAbilityDesign.Node.module("n"+i,kinds.get(i),0,0));
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"n"+(i-1),"n"+i));
        }
        var graph=new PathAbilityDesign.Graph(nodes,edges);
        check(graph.compile(1).size()==2,"result_can_continue_to_downstream_result");
        var snapshot=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,PathAbilityRule.DEFAULT));
        check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"current_share_round_trip");
        try {
            var example=PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,Files.readString(Path.of("docs/for-human/presets/trailblaze-comfort.txt")).trim());
            check(!example.graph().compile(5).isEmpty() && example.graph().nodes().stream().anyMatch(n -> n.kind()==SrpsAbilityNodes.CONSTANT),"bundled_movement_example_uses_the_standalone_constant");
        }catch(IOException error) {throw new AssertionError(error);}
        rejects(() -> new PathAbilityDesign.Graph(List.of(nodes.getFirst()),List.of(new PathAbilityDesign.Edge("n0","n0"))).compile(1));
    }

    private static void graphLimitChecks() {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<73;i++) {
            nodes.add(new PathAbilityDesign.Node("limit."+i,SrpsAbilityNodes.CONSTANT,0,0));
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"limit."+(i-1),"limit."+i));
        }
        var empty=PathAbilityDesign.Graph.EMPTY;
        var doubled=new PathAbilityDesign.Graph(nodes.subList(0,48),edges.subList(0,48));
        int nodeLimit=PathAbilityConfig.nodeLimit();
        int edgeLimit=PathAbilityConfig.edgeLimit();
        check(nodeLimit==48 && edgeLimit==64,"default_graph_limits_double_to_48_nodes_and_64_edges");
        doubled.validateSize(empty,nodeLimit,edgeLimit);
        rejects(() -> new PathAbilityDesign.Graph(nodes.subList(0,49),List.of()).validateSize(empty,nodeLimit,edgeLimit));
        var expanded=new PathAbilityDesign.Graph(nodes.subList(0,72),edges.subList(0,64));
        expanded.validateSize(empty,72,64);
        rejects(() -> new PathAbilityDesign.Graph(nodes.subList(0,72),edges.subList(0,65)).validateSize(empty,72,64));
        var encoded=PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,expanded).getOrThrow();
        var decoded=PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow();
        check(decoded.equals(expanded),"larger_saved_graph_loads_independently_of_current_configured_limit");
        decoded.validateSize(expanded,24,32);
        doubled.validateSize(expanded,24,32);
        rejects(() -> new PathAbilityDesign.Graph(nodes,edges).validateSize(expanded,24,32));
        var codec=ByteBufCodecs.fromCodec(PathAbilityDesign.Graph.CODEC);var buffer=Unpooled.buffer();
        try {codec.encode(buffer,expanded);check(codec.decode(buffer).equals(expanded),"expanded_graph_network_round_trip");}
        finally {buffer.release();}
    }
    private static void check(boolean passed,String message) {if(!passed)throw new AssertionError(message);}
    private static void rejects(Runnable action) {
        try {action.run();}catch(IllegalArgumentException | IllegalStateException expected) {return;}
        throw new AssertionError("expected_registration_failure");
    }
}
