package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.system.path.preservation.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.system.path.content.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@GameTestHolder("srps_preservation")
@PrefixGameTestTemplate(false)
public final class PreservationGameTests {
    @GameTest(template="growth", timeoutTicks=150, batch="amber_coating")
    public static void amberCoatingNumberExtendsAllTargets(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(10, 12, 10));
        var caster = player(h, "CoatDuration", pos.north(3));
        var stone = Blocks.STONE.defaultBlockState();
        level.setBlockAndUpdate(pos, stone);
        float hardness = stone.getDestroySpeed(level, pos);
        var nodes = List.of(new PathAbilityDesign.Node("two", SrpsAbilityNodes.CONSTANT, 0, 0, 1),
            new PathAbilityDesign.Node("self", SrpsAbilityNodes.SELF, 1, 0),
            new PathAbilityDesign.Node("coat", SrpsAbilityNodes.AMBER_COATING, 2, 0).withActionTier(5));
        var edges = List.of(new PathAbilityDesign.Edge("root.0", "two"), new PathAbilityDesign.Edge("two", "self"),
            new PathAbilityDesign.Edge("self", "coat"));
        var rules = new ArrayList<>(Collections.nCopies(5, PathAbilityRule.DEFAULT));
        rules.set(0, new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT, List.of()));
        PathAbilityCircuits.applyPreset(caster, SrpsPaths.PRESERVATION, new PathAbilityDesign.Graph(nodes, edges), rules);
        PathAbilityExecution.triggerBlock(caster, SrpsTriggers.BLOCK_INTERACT, pos);
        h.runAfterDelay(139, () -> h.assertTrue(AmberCoating.locked(caster) && stone.getDestroySpeed(level, pos) > hardness,
            "constant_two_extends_entity_and_block_until_seven_seconds"));
        h.runAfterDelay(141, () -> {
            h.assertTrue(!AmberCoating.locked(caster) && stone.getDestroySpeed(level, pos) == hardness, "both_targets_expire_at_seven_seconds");
            caster.discard();
            h.succeed();
        });
    }
    @GameTest(template="growth", timeoutTicks=130, batch="amber_coating")
    public static void amberCoatingTargetsThresholdAndExpiry(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(10, 12, 10));
        var caster = player(h, "Coat", pos.north(3));
        var target = h.spawn(EntityType.ZOMBIE, new BlockPos(12, 12, 10));
        target.setNoAi(true);
        target.setNoGravity(true);
        var defense = target.getAttribute(SrpsAttributes.DEFENSE);
        defense.setBaseValue(100);
        var speed = target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        double initialSpeed = speed.getValue();
        var node = new PathAbilityDesign.Node("coat", SrpsAbilityNodes.AMBER_COATING, 0, 0).withActionTier(4);
        var rules = new ArrayList<>(Collections.nCopies(5, PathAbilityRule.DEFAULT));
        rules.set(0, new PathAbilityRule(SrpsTriggers.HIT, List.of()));
        PathAbilityCircuits.applyPreset(caster, SrpsPaths.PRESERVATION, new PathAbilityDesign.Graph(
            List.of(node), List.of(new PathAbilityDesign.Edge("root.0", "coat"))), rules);
        PathAbilityExecution.trigger(caster, SrpsTriggers.HIT, target, 1);
        h.assertTrue(defense.getValue() == 250 && speed.getValue() > 0 && speed.getValue() < initialSpeed,
            "fourth_tier_slows_event_target_with_150_percent_defense");
        target.setDeltaMovement(1, 1, 0);
        h.assertTrue(target.getDeltaMovement().x == 1, "fourth_tier_allows_motion");
        var stone = Blocks.STONE.defaultBlockState();
        level.setBlockAndUpdate(pos, stone);
        level.setBlockAndUpdate(pos.east(), stone);
        float hardness = stone.getDestroySpeed(level, pos);
        var blocks = new PathBlockParameter(List.of(pos, pos.east()), Optional.empty());
        AmberCoating.apply(caster, List.of(target, caster, target), blocks, 5);
        h.assertTrue(target.getDeltaMovement().equals(Vec3.ZERO) && AmberCoating.locked(caster),
            "fifth_tier_clears_existing_momentum_for_group");
        Vec3 before = target.position();
        target.move(MoverType.SELF, new Vec3(1, 1, 1));
        h.assertTrue(target.position().equals(before), "no_horizontal_or_upward_displacement");
        target.setDeltaMovement(2, -.25, 3);
        h.assertTrue(target.getDeltaMovement().equals(new Vec3(0, -.25, 0)), "preserves_only_falling_velocity");
        target.move(MoverType.SELF, new Vec3(1, -.25, 1));
        h.assertTrue(target.position().equals(before.add(0, -.25, 0)), "downward_displacement_survives_group_lock");
        AmberCoating.apply(caster, List.of(target), blocks, 8);
        h.assertTrue(defense.getValue() == 400 && stone.getDestroySpeed(level, pos) == 4 * hardness
            && stone.getDestroySpeed(level, pos.east()) == 4 * hardness, "tier_eight_scales_both_inputs_without_stacking");
        level.removeBlock(pos.east(), false);
        level.setBlockAndUpdate(pos.east(), stone);
        h.assertTrue(stone.getDestroySpeed(level, pos.east()) == hardness, "replacement_does_not_inherit_coating");
        h.runAfterDelay(102, () -> {
            h.assertTrue(defense.getValue() == 100 && speed.getValue() == initialSpeed
                && !AmberCoating.locked(caster) && stone.getDestroySpeed(level, pos) == hardness, "coating_expires_for_all_targets");
            caster.discard();
            h.succeed();
        });
    }
    @GameTest(template="growth", timeoutTicks=40, batch="amber_directional_growth")
    public static void directionalGrowthKeepsSeedAndSpreadsOnSelectedAxes(GameTestHelper h) {
        var level = h.getLevel();
        var vertical = h.absolutePos(new BlockPos(10, 15, 10));
        var horizontal = h.absolutePos(new BlockPos(18, 15, 10));
        var player = player(h, "AmberDirectionalGrowth", vertical.north(5));
        var shape = new PathShapeParameter(PathShapeParameter.Form.WALL, Direction.NORTH);
        var verticalSeed = AmberCrystals.create(player, vertical.getCenter(), shape, 1).getFirst();
        var horizontalSeed = AmberCrystals.create(player, horizontal.getCenter(), shape, 1).getFirst();
        h.assertTrue(AmberCrystals.startGrowth(player, List.of(verticalSeed.id), 2, AmberCrystalGrowth.Mode.VERTICAL).size() == 1,
            "vertical_growth_scheduled");
        h.assertTrue(AmberCrystals.startGrowth(player, List.of(horizontalSeed.id), 2, AmberCrystalGrowth.Mode.HORIZONTAL).size() == 1,
            "horizontal_growth_scheduled");
        h.runAfterDelay(10, () -> {
            var actual = new HashSet<BlockPos>();
            for (var crystal : crystals(h, vertical, player.getUUID())) actual.add(crystal.getBlockPos());
            var expected = new HashSet<BlockPos>();
            for (int y = -2; y <= 2; y++) expected.add(vertical.above(y));
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                if (Math.abs(x) + Math.abs(z) <= 2) expected.add(horizontal.offset(x, 0, z));
            }
            h.assertTrue(actual.equals(expected), "each_mode_spreads_two_waves_on_selected_axes");
            h.assertTrue(level.getBlockEntity(vertical) == verticalSeed && level.getBlockEntity(horizontal) == horizontalSeed,
                "directional_growth_preserves_original_crystals");
            actual.forEach(pos -> level.removeBlock(pos, false));
            player.discard();
            h.succeed();
        });
    }

    @GameTest(template="growth",batch="amber_entity_origin")
    public static void crystalOriginUsesInputEntities(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));
        for(int mode=0;mode<6;mode++) {
            var player=player(h,"AmberEntityOrigin"+mode,center);player.setYRot(0);player.setXRot(-30);
            PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
            var west=h.spawn(EntityType.COW,new BlockPos(8,14,10));
            var east=h.spawn(EntityType.COW,new BlockPos(12,14,10));
            west.setPos(center.west(2).getCenter());east.setPos(center.east(2).getCenter());
            west.setNoAi(true);east.setNoAi(true);west.setYRot(90);west.setXRot(30);east.setYRot(-90);east.setXRot(-45);
            var nodes=new ArrayList<PathAbilityDesign.Node>();
            if(mode>0 && mode<4)nodes.add(new PathAbilityDesign.Node("target",SrpsAbilityNodes.OTHER,0,0));
            if(mode>=4)nodes.add(new PathAbilityDesign.Node("range",SrpsAbilityNodes.RANGE,0,0).withRange(new PathAbilityDesign.RangeSettings(3,false,true)));
            if(mode==2) {
                var block=new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_BLOCK,0,0);
                nodes.add(((EntityBlockNode)block.kind().definition()).configure(block,EntityBlockNode.Mode.FRONT));
            }
            if(mode==3 || mode==5)nodes.add(new PathAbilityDesign.Node("direction",SrpsAbilityNodes.DIRECTION,0,0,mode==3?3:1));
            nodes.add(new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0));
            var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
            var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
            PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(nodes,edges),rules);
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,west,1);
            var created=crystals(h,center,player.getUUID());
            var expected=mode==0?List.of(center.south(3)):mode==2?List.of(center.west(3)):mode>=4?List.of(center.west(5),center.east(5)):List.of(center.west(5));
            h.assertTrue(created.size()==expected.size() && created.stream().allMatch(crystal -> expected.contains(crystal.getBlockPos())),"crystal_origin_uses_entity_or_explicit_position_"+mode);
            for(var crystal:created) {
                var source=mode==0?player:crystal.getBlockPos().equals(center.east(5))?east:west;
                var vector=mode==3?new Vec3(0,1,0):mode==5?source.getLookAngle():source.getLookAngle().multiply(1,0,1);
                var expectedShape=new PathShapeParameter(PathShapeParameter.Form.WALL,vector);
                var actualShape=AmberCrystalGrowth.shape(crystal.algorithm);
                h.assertTrue(actualShape.form()==expectedShape.form() && actualShape.direction().distanceTo(expectedShape.direction())<1e-12,"crystal_orientation_uses_entity_or_explicit_direction_"+mode);
                h.assertTrue(crystal.expires==h.getLevel().getGameTime()+60,"entity_input_preserves_default_duration");
            }
            created.forEach(crystal -> h.getLevel().removeBlock(crystal.getBlockPos(),false));
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,west,1);
            h.assertTrue(crystals(h,center,player.getUUID()).isEmpty(),"entity_input_preserves_recast_cooldown");
            west.discard();east.discard();player.discard();
        }
        h.succeed();
    }
    @GameTest(template="growth",timeoutTicks=60,batch="amber_chain_mining")
    public static void breakingAmberStartsBoundedChainDissolution(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberChainMining",center.north(2));var level=h.getLevel();
        var node=new PathAbilityDesign.Node("dissolve",SrpsAbilityNodes.AMBER_STATE,0,0);
        node=((AmberStateNode)node.kind().definition()).configure(node,AmberStateNode.Mode.DISSOLVE);
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.BLOCK_BREAK,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(List.of(node),List.of(new PathAbilityDesign.Edge("root.0","dissolve"))),rules);
        var positions=new ArrayList<BlockPos>();for(int x=-33;x<=32;x++)positions.add(center.offset(x,0,0));
        for(var pos:positions) {
            level.getChunkAt(pos);level.setBlock(pos,SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3);
            var crystal=(AmberCrystalBlockEntity)level.getBlockEntity(pos);crystal.retained=true;crystal.expires=Long.MAX_VALUE;crystal.setChanged();
        }
        var isolated=center.north(5);level.setBlock(isolated,SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3);
        var separate=(AmberCrystalBlockEntity)level.getBlockEntity(isolated);separate.retained=true;separate.expires=Long.MAX_VALUE;
        h.assertTrue(player.gameMode.destroyBlock(center),"actual_mining_triggers_dissolve");
        h.assertTrue(level.getBlockState(center).isAir(),"seed_is_gone_before_queued_work");
        h.runAfterDelay(20,() -> {
            for(int x=-32;x<32;x++)h.assertTrue(level.getBlockState(center.offset(x,0,0)).isAir(),"chain_clears_full_64_block_span:"+x);
            h.assertTrue(level.getBlockState(center.west(33)).is(SrpsBlocks.AMBER_CRYSTAL.get()) && level.getBlockState(center.east(32)).is(SrpsBlocks.AMBER_CRYSTAL.get()),"chain_does_not_restart_or_escape_64_bound");
            h.assertTrue(level.getBlockState(isolated).is(SrpsBlocks.AMBER_CRYSTAL.get()),"chain_does_not_scan_disconnected_area");
            positions.forEach(pos -> level.removeBlock(pos,false));level.removeBlock(isolated,false);player.discard();h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=45,batch="amber_state_persist")
    public static void amberPersistenceSurvivesGrowthExpiryAndReload(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberPersist",center.north(6));
        PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
        var nodes=List.of(new PathAbilityDesign.Node("duration",SrpsAbilityNodes.CONSTANT,0,0,0),
            new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0),
            new PathAbilityDesign.Node("state",SrpsAbilityNodes.AMBER_STATE,0,0),
            new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(2));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(nodes,edges),rules);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var initial=crystals(h,center,player.getUUID());h.assertTrue(initial.size()==1 && initial.getFirst().retained,"persist_node_executes_in_graph");
        var seed=initial.getFirst();
        var saved=BlockEntity.loadStatic(seed.getBlockPos(),seed.getBlockState(),seed.saveWithFullMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());
        h.assertTrue(saved instanceof AmberCrystalBlockEntity copy && copy.retained,"persist_flag_survives_reload");
        h.runAfterDelay(25,() -> {
            var all=crystals(h,center,player.getUUID());
            h.assertTrue(all.size()==25 && all.stream().allMatch(c -> c.retained && c.expires==Long.MAX_VALUE && c.algorithm.isEmpty()),"grown_amber_remains_after_original_expiry");
            player.discard();
        });
        h.runAfterDelay(30,() -> {
            var all=crystals(h,center,player.getUUID());h.assertTrue(all.size()==25,"persisted_blocks_survive_owner_leave");
            all.forEach(c -> h.getLevel().removeBlock(c.getBlockPos(),false));h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=30,batch="amber_state_entity")
    public static void persistedTransfiguredAmberReturnsToBlocks(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberPersistEntity",center.north(6));
        AmberCrystals.create(player,center.getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,Direction.NORTH),1,.2);
        var entity=TransfiguredBlocks.create(player,center,10);entity.setNoGravity(true);
        h.assertTrue(AmberStates.apply(player,PathAbilityExecution.Frame.empty().withBlock(new PathBlockParameter(center)).withTargets(List.of(entity)),false),"persist_accepts_transfigured_targets");
        var blockedPos=center.east(6);
        AmberCrystals.create(player,blockedPos.getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,Direction.NORTH),1,.2);
        var blocked=TransfiguredBlocks.create(player,blockedPos,10);blocked.setNoGravity(true);
        AmberStates.apply(player,PathAbilityExecution.Frame.empty().withTargets(List.of(blocked)),false);
        var obstacles=new ArrayList<BlockPos>();obstacles.add(blockedPos);
        for(var direction:Direction.values())obstacles.add(blockedPos.relative(direction));
        obstacles.forEach(pos -> h.getLevel().setBlock(pos,Blocks.STONE.defaultBlockState(),3));
        h.runAfterDelay(10,() -> {
            h.assertTrue(!entity.isAlive() && h.getLevel().getBlockEntity(center) instanceof AmberCrystalBlockEntity c && c.retained && c.expires==Long.MAX_VALUE,"expired_entity_restores_permanent_amber");
            h.assertTrue(blocked.isAlive(),"blocked_persistent_entity_is_not_discarded");
            h.getLevel().removeBlock(blockedPos,false);
        });
        h.runAfterDelay(27,() -> {
            h.assertTrue(!blocked.isAlive() && h.getLevel().getBlockEntity(blockedPos) instanceof AmberCrystalBlockEntity c && c.retained,"persistent_entity_retries_restoration");
            obstacles.forEach(pos -> h.getLevel().removeBlock(pos,false));h.getLevel().removeBlock(center,false);player.discard();h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=30,batch="amber_state_dissolve")
    public static void dissolutionIncludesCornerConnectedAmber(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberDissolve",center.north(6));var level=h.getLevel();
        var shape=new PathShapeParameter(PathShapeParameter.Form.WALL,Direction.NORTH);
        var positions=List.of(center,center.east(),center.east().above(),center.east(2),center.west().above(),center.north(3));
        for(var pos:positions)h.assertTrue(AmberCrystals.create(player,pos.getCenter(),shape,1,10).size()==1,"dissolve_fixture");
        AmberCrystals.startGrowth(player,List.of(((AmberCrystalBlockEntity)level.getBlockEntity(center)).id),5);
        var carried=TransfiguredBlocks.create(player,center.east(2),10);carried.setNoGravity(true);
        level.setBlock(center.below(),Blocks.STONE.defaultBlockState(),3);
        var frame=PathAbilityExecution.Frame.empty().withPosition(new PathPositionParameter(center.getCenter(),Optional.of(player)));
        h.assertTrue(AmberStates.apply(player,frame,true),"dissolve_accepts_position");
        h.runAfterDelay(4,() -> {
            h.assertTrue(level.getBlockState(center).isAir() && level.getBlockState(center.east()).isAir() && level.getBlockState(center.east().above()).isAir() && !carried.isAlive(),"dissolve_reaches_connected_blocks_and_entity");
            h.assertTrue(level.getBlockState(center.west().above()).isAir() && level.getBlockState(center.north(3)).is(SrpsBlocks.AMBER_CRYSTAL.get()),"dissolve_includes_diagonal_but_leaves_disconnected_amber");
            h.assertTrue(level.getBlockState(center.below()).is(Blocks.STONE),"dissolve_preserves_other_blocks");
            h.assertTrue(crystals(h,center,player.getUUID()).size()==1,"dissolved_growth_does_not_regenerate");
            h.assertTrue(!AmberStates.apply(player,frame,true),"non_amber_target_does_not_start_flood");
            positions.forEach(pos -> level.removeBlock(pos,false));level.removeBlock(center.below(),false);player.discard();h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=1220)
    public static void crystalNodeCooldownLastsSixtySecondsAtLevelTwenty(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberCooldown",center);
        PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
        var node=new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0);
        var graph=new PathAbilityDesign.Graph(List.of(node),List.of(new PathAbilityDesign.Edge("root.0","create")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,graph,rules);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var initial=crystals(h,center,player.getUUID());h.assertTrue(initial.size()==1,"cooldown_initial_cast");
        initial.forEach(value -> h.getLevel().removeBlock(value.getBlockPos(),false));
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(crystals(h,center,player.getUUID()).isEmpty(),"cooldown_blocks_same_tick_recast");
        h.runAfterDelay(1199,() -> {
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
            h.assertTrue(crystals(h,center,player.getUUID()).isEmpty(),"cooldown_blocks_tick_1199");
        });
        h.runAfterDelay(1200,() -> {
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
            h.assertTrue(crystals(h,center,player.getUUID()).size()==1,"cooldown_allows_tick_1200");
            player.discard();h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=40)
    public static void independentShapesSkipObstaclesWithoutSharedCapacity(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberPartial",center);var level=h.getLevel();
        player.setPos(center.above(8).getCenter());
        var occupied=AmberCrystals.create(player,center.offset(0,0,-4).getCenter(),new PathShapeParameter(PathShapeParameter.Form.SHELL,Direction.NORTH),97);
        h.assertTrue(occupied.size()==97,"partial_test_leaves_one_free_slot");
        var origin=center.offset(0,0,8);
        for(var form:PathShapeParameter.Form.values()) {
            var shape=new PathShapeParameter(form,new Vec3(.3,1,.2));
            var candidates=shape.offsets(98);var blocked=origin.offset(candidates.getFirst());
            level.setBlock(origin,Blocks.STONE.defaultBlockState(),3);level.setBlock(blocked,Blocks.STONE.defaultBlockState(),3);
            var created=AmberCrystals.create(player,origin.getCenter(),shape,98);
            h.assertTrue(created.size()>1,"independent_shape_ignores_existing_batch:"+form.getSerializedName());
            var crystal=created.getFirst();
            h.assertTrue(candidates.contains(crystal.getBlockPos().subtract(origin)) && crystal.algorithm.getInt("seed_count")==98,"partial_shape_preserves_requested_algorithm");
            h.assertTrue(level.getBlockState(origin).is(Blocks.STONE) && level.getBlockState(blocked).is(Blocks.STONE),"partial_shape_preserves_obstacles");
            h.assertTrue(AmberCrystals.create(player,origin.getCenter(),shape,98).isEmpty(),"occupied_shape_does_not_replace_existing_blocks");
            created.forEach(value -> level.removeBlock(value.getBlockPos(),false));level.removeBlock(origin,false);level.removeBlock(blocked,false);
        }
        occupied.forEach(crystal -> level.removeBlock(crystal.getBlockPos(),false));
        for(var form:PathShapeParameter.Form.values()) {
            var created=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(form,Direction.NORTH),2);
            h.assertTrue(created.size()==2,"small_request_does_not_require_complete_shape:"+form.getSerializedName());
            created.forEach(crystal -> level.removeBlock(crystal.getBlockPos(),false));
        }
        player.discard();h.succeed();
    }
    @GameTest(template="growth",timeoutTicks=40)
    public static void upwardDirectionCreatesAndGrowsHorizontalPlatform(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberDirection",center);
        PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
        var nodes=List.of(new PathAbilityDesign.Node("up",SrpsAbilityNodes.DIRECTION,0,0,3),
            new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0),
            new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(2));
        var edges=new ArrayList<PathAbilityDesign.Edge>();String previous="root.0";
        for(var node:nodes) {edges.add(new PathAbilityDesign.Edge(previous,node.id()));previous=node.id();}
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(nodes,edges),rules);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var seeds=crystals(h,center,player.getUUID());h.assertTrue(seeds.size()==1,"direction_graph_created_seed");
        var origin=seeds.getFirst().getBlockPos();
        h.runAfterDelay(20,() -> {
            var all=crystals(h,center,player.getUUID());
            h.assertTrue(all.size()==25 && all.stream().allMatch(c -> c.getBlockPos().getY()==origin.getY()),"direction_survives_two_growth_waves");
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)h.assertTrue(h.getLevel().getBlockEntity(origin.offset(x,0,z)) instanceof AmberCrystalBlockEntity,"complete_horizontal_platform");
            player.discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=100)
    public static void realBlocksMiningExplosionAndExpiry(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(6,12,6));var player=player(h,"AmberCheck",center);
        player.setPos(center.getX()+.5,center.getY(),center.getZ()+.5);
        var position=new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0);
        var create=new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(10);
        create=((AmberCrystalNode)create.kind().definition()).withShape(create,true);
        var graph=new PathAbilityDesign.Graph(List.of(position,create),List.of(new PathAbilityDesign.Edge("root.0","position"),new PathAbilityDesign.Edge("position","create")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,graph,rules);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var positions=new PathShapeParameter(PathShapeParameter.Form.SHELL,Direction.NORTH).offsets(98).stream().map(offset -> center.offset(offset)).toList();
        h.assertTrue(positions.stream().allMatch(pos -> level.getBlockState(pos).is(SrpsBlocks.AMBER_CRYSTAL.get())),"graph_places_98_real_blocks");
        h.assertTrue(AmberCrystals.create(player,center.offset(0,0,6).getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,Direction.NORTH),1).size()==1,"independent_batch_capacity");
        var state=level.getBlockState(positions.getFirst());h.assertTrue(state.getDestroySpeed(level,positions.getFirst())==1.5F,"finite_mining_hardness");
        h.assertTrue(!state.getCollisionShape(level,positions.getFirst()).isEmpty(),"full_block_collision");
        var origin=player.position();player.move(MoverType.SELF,new Vec3(4,0,0));
        h.assertTrue(player.getX()-origin.x<2.3,"real_wall_blocks_movement");player.setPos(origin);
        var mined=positions.getFirst();h.assertTrue(player.gameMode.destroyBlock(mined),"survival_player_can_mine_crystal");h.assertTrue(level.getBlockState(mined).isAir(),"mined_block_removed");
        var isolated=center.offset(16,0,0);var spawned=AmberCrystals.create(player,isolated.getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,Direction.NORTH),1);h.assertTrue(spawned.size()==1,"mining_releases_capacity");
        level.explode(null,isolated.getX()+.5,isolated.getY()+.5,isolated.getZ()+.5,4,Level.ExplosionInteraction.TNT);
        h.assertTrue(level.getBlockState(isolated).isAir(),"explosion_destroys_crystal");
        var replaced=positions.get(1);level.setBlock(replaced,Blocks.STONE.defaultBlockState(),3);
        var saved=(AmberCrystalBlockEntity)level.getBlockEntity(positions.get(2));long expiry=saved.expires;
        var tag=saved.saveWithFullMetadata(level.registryAccess());
        var restored=BlockEntity.loadStatic(saved.getBlockPos(),saved.getBlockState(),tag,level.registryAccess());
        h.assertTrue(restored instanceof AmberCrystalBlockEntity copy && copy.expires==expiry && copy.id.equals(saved.id),"reload_preserves_deadline_and_identity");
        h.runAfterDelay(40,() -> h.assertTrue(level.getBlockState(positions.get(2)).is(SrpsBlocks.AMBER_CRYSTAL.get()),"exists_before_deadline"));
        h.runAfterDelay(61,() -> {
            h.assertTrue(positions.stream().noneMatch(pos -> level.getBlockState(pos).is(SrpsBlocks.AMBER_CRYSTAL.get())),"blocks_expire_after_three_seconds");
            h.assertTrue(level.getBlockState(replaced).is(Blocks.STONE),"cleanup_preserves_replacement_block");
            level.removeBlock(replaced,false);player.discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=100)
    public static void shapeAndWholeBlockBatchReachExistingTransfigure(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(6,12,6));var player=player(h,"AmberBatch",center);
        var nodes=List.of(new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(1),
            new PathAbilityDesign.Node("duration",SrpsAbilityNodes.CONSTANT,0,0,4),
            new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0));
        var graph=new PathAbilityDesign.Graph(nodes,List.of(new PathAbilityDesign.Edge("root.0","create"),new PathAbilityDesign.Edge("create","duration"),new PathAbilityDesign.Edge("duration","transfigure")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,graph,rules);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var transformed=level.getEntitiesOfClass(TransfiguredBlockEntity.class,player.getBoundingBox().inflate(20),entity -> entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()) && entity.blockData!=null && entity.blockData.hasUUID("owner") && entity.blockData.getUUID("owner").equals(player.getUUID()));
        h.assertTrue(transformed.size()==10,"tier_one_full_batch_reaches_existing_transfigure:"+transformed.size());
        for(var entity:transformed) {
            entity.setNoGravity(true);
            h.assertTrue(level.getBlockState(entity.blockPosition()).isAir(),"every_input_block_transfigured");
            h.assertTrue(entity.blockData.getLong("expires")==level.getGameTime()+60,"transfigure_keeps_original_expiry");
        }
        h.runAfterDelay(40,() -> h.assertTrue(transformed.stream().allMatch(Entity::isAlive),"batch_alive_before_original_deadline"));
        h.runAfterDelay(61,() -> {
            for(var entity:transformed)if(entity.isAlive())entity.tick();
            h.assertTrue(transformed.stream().noneMatch(Entity::isAlive),"long_transfigure_duration_cannot_extend_crystal_lifetime");
            player.discard();h.succeed();
        });
    }


    private static FakePlayer player(GameTestHelper h,String name,BlockPos center) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),name));player.setPos(center.getCenter());player.setNoGravity(true);h.getLevel().addNewPlayer(player);
        player.setData(SrpsPathData.NODE_UNLOCKS,PathNodeUnlocks.plans().stream().flatMap(plan -> plan.branches().stream())
            .map(PathNodeUnlocks.Branch::id).collect(java.util.stream.Collectors.toUnmodifiableSet()));
        PathRewards.unlock(player,SrpsPaths.PRESERVATION);PathData.setLevel(player,SrpsPaths.PRESERVATION,100);MainPathManager.select(player,SrpsPaths.PRESERVATION);return player;
    }
    private static List<AmberCrystalBlockEntity> crystals(GameTestHelper h,BlockPos center,UUID owner) {
        var result=new ArrayList<AmberCrystalBlockEntity>();
        for(var pos:BlockPos.betweenClosed(center.offset(-12,-8,-12),center.offset(20,12,20)))
            if(h.getLevel().getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal && owner.equals(crystal.owner))result.add(crystal);
        return result;
    }
    private static List<TransfiguredBlockEntity> entities(GameTestHelper h,BlockPos center,UUID owner) {
        return h.getLevel().getEntitiesOfClass(TransfiguredBlockEntity.class,new AABB(center).inflate(32),
            e -> e.blockData!=null && e.blockData.hasUUID("owner") && e.blockData.getUUID("owner").equals(owner));
    }
    @GameTest(template="growth",timeoutTicks=150)
    public static void inlineShapeDurationAndWholeWallReplacement(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberInlineGraph",center);
        PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
        var nodes=List.of(new PathAbilityDesign.Node("duration",SrpsAbilityNodes.CONSTANT,0,0,4),
            new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(1),
            new PathAbilityDesign.Node("unused_number",SrpsAbilityNodes.CONSTANT,0,0,1),
            new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(2));
        var edges=new ArrayList<PathAbilityDesign.Edge>();String previous="root.0";
        for(var node:nodes) {edges.add(new PathAbilityDesign.Edge(previous,node.id()));previous=node.id();}
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(nodes,edges),rules);
        long expires=level.getGameTime()+100;PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var originals=crystals(h,center,player.getUUID());
        h.assertTrue(originals.size()==1 && originals.getFirst().expires==expires,"inline_shape_needs_no_shape_node_and_duration_is_five_seconds");
        var origin=originals.getFirst().getBlockPos();
        h.runAfterDelay(20,() -> {
            var all=crystals(h,center,player.getUUID());
            h.assertTrue(all.size()==25,"two_waves_expand_wall_to_five_by_five:"+all.size());
            h.assertTrue(originals.stream().allMatch(AmberCrystalBlockEntity::isRemoved),"old_wall_block_is_destroyed_even_at_reused_position");
            h.assertTrue(all.stream().allMatch(c -> c.expires==expires && c.algorithm.getInt("layer")==2 && c.growth.getInt("waves")==0 && !c.growth.getBoolean("pending")),"wall_algorithm_expiry_and_wave_limit_preserved");
            for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)h.assertTrue(level.getBlockEntity(origin.offset(x,y,0)) instanceof AmberCrystalBlockEntity,"expanded_wall_stays_in_plane");
            h.assertTrue(level.getBlockState(origin.north()).isAir() && level.getBlockState(origin.south()).isAir(),"wall_does_not_blindly_grow_on_six_faces");
            h.assertTrue(all.stream().noneMatch(c -> c.id.equals(originals.getFirst().id)),"old_identity_not_retained");
        });
        h.runAfterDelay(65,() -> h.assertTrue(crystals(h,center,player.getUUID()).size()==25,"custom_lifetime_survives_shape_replacement"));
        h.runAfterDelay(102,() -> {h.assertTrue(crystals(h,center,player.getUUID()).isEmpty(),"replacement_does_not_reset_crystal_expiry");player.discard();h.succeed();});
    }
    @GameTest(template="growth",timeoutTicks=130)
    public static void movingShapesInheritAlgorithmStateAndReplaceOldEntities(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(8,14,8));var player=player(h,"AmberMovingShapes",center);
        var originals=new ArrayList<TransfiguredBlockEntity>();
        for(int i=0;i<2;i++) {
            var shape=new PathShapeParameter(i==0?PathShapeParameter.Form.WALL:PathShapeParameter.Form.SHELL,Direction.NORTH);
            var crystal=AmberCrystals.create(player,center.offset(i*10,0,6).getCenter(),shape,1,5).getFirst();
            if(i==0)h.assertTrue(AmberCrystals.startGrowth(player,List.of(crystal.id),2).size()==1,"growth_before_transfigure");
            var parent=TransfiguredBlocks.create(player,crystal.getBlockPos(),8);originals.add(parent);
            if(i==1)h.assertTrue(AmberCrystals.startGrowth(player,List.of(crystal.id),2).size()==1,"growth_after_transfigure");
            PhasingEntities.apply(player,List.of(parent),2);
            parent.setNoGravity(true);parent.setDeltaMovement(new Vec3(.08,.01,-.04));parent.setInvulnerable(true);parent.setSilent(true);parent.setTicksFrozen(37);
            var nested=new CompoundTag();nested.putInt("value",17);parent.getPersistentData().put("growth_test",nested);parent.blockData.put("growth_test",nested.copy());parent.addTag("growth_test");
        }
        h.runAfterDelay(24,() -> {
            var all=entities(h,center,player.getUUID());
            h.assertTrue(all.size()==87,"wall_and_shell_expand_by_their_own_algorithms:"+all.size());
            h.assertTrue(originals.stream().noneMatch(Entity::isAlive),"all_old_entities_destroyed");
            h.assertTrue(all.stream().allMatch(e -> e.blockData.getCompound("algorithm").getInt("layer")==2 && e.blockData.getCompound("growth").getInt("waves")==0),"two_complete_replacement_waves");
            for(var e:all) {
                h.assertTrue(e.isNoGravity() && e.isInvulnerable() && e.isSilent() && e.getTicksFrozen()==37 && e.getTags().contains("growth_test"),"entity_state_survives_replacement");
                h.assertTrue(e.getDeltaMovement().lengthSqr()>0 && Math.abs(e.getDeltaMovement().x/e.getDeltaMovement().z+2)<1.0E-6,"velocity_inherited");
                h.assertTrue(e.getPersistentData().getCompound("growth_test").getInt("value")==17 && e.blockData.getCompound("growth_test").getInt("value")==17,"complete_nested_data_inherited");
                h.assertTrue(PhasingEntities.active(e),"runtime_phasing_inherited_before_old_entity_removal");
                var algorithm=e.blockData.getCompound("algorithm");var offset=BlockPos.of(algorithm.getLong("offset"));
                h.assertTrue(algorithm.getBoolean("shell")?offset.distSqr(BlockPos.ZERO)>=2.25 && offset.distSqr(BlockPos.ZERO)<6.25:offset.getZ()==0,"shape_offsets_remain_wall_or_hollow_shell");
            }
            all.getFirst().blockData.getCompound("growth_test").putInt("value",99);
            h.assertTrue(all.stream().skip(1).allMatch(e -> e.blockData.getCompound("growth_test").getInt("value")==17),"new_individual_data_is_independent");
        });
        h.runAfterDelay(45,() -> h.assertTrue(entities(h,center,player.getUUID()).stream().noneMatch(PhasingEntities::active),"replacement_does_not_extend_phasing"));
        h.runAfterDelay(102,() -> {h.assertTrue(entities(h,center,player.getUUID()).isEmpty(),"moving_shapes_keep_original_expiry");player.discard();h.succeed();});
    }
    @GameTest(template="growth",timeoutTicks=80)
    public static void partialShellReplacementResumesAfterReload(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberReloadShape",center);
        var origin=center.offset(0,0,8);var shape=new PathShapeParameter(PathShapeParameter.Form.SHELL,Direction.NORTH);
        var old=AmberCrystals.create(player,origin.getCenter(),shape,98,5);
        h.assertTrue(old.size()==98,"initial_hollow_shell");
        h.assertTrue(AmberCrystals.startGrowth(player,old.stream().map(c -> c.id).toList(),1).size()==98,"whole_batch_growth_scheduled");
        h.runAfterDelay(2,() -> {
            var pending=crystals(h,center,player.getUUID()).stream().filter(c -> c.growth.getBoolean("pending")).toList();
            h.assertTrue(!pending.isEmpty() && pending.size()<210,"large_wave_is_spread_over_ticks");
            var chosen=pending.getFirst();var saved=chosen.saveWithFullMetadata(level.registryAccess());
            var restored=(AmberCrystalBlockEntity)BlockEntity.loadStatic(chosen.getBlockPos(),chosen.getBlockState(),saved,level.registryAccess());
            h.assertTrue(restored.algorithm.equals(chosen.algorithm) && restored.growth.equals(chosen.growth),"save_preserves_algorithm_layer_and_pending_replacement");
            level.removeBlockEntity(chosen.getBlockPos());level.setBlockEntity(restored);AmberCrystals.register(level,restored);
            try {
                var method=AmberCrystalGrowth.class.getDeclaredMethod("unload",Object.class);
                method.setAccessible(true);method.invoke(null,level);
            } catch(ReflectiveOperationException exception) {throw new AssertionError(exception);}
        });
        h.runAfterDelay(30,() -> {
            var all=crystals(h,center,player.getUUID());h.assertTrue(all.size()==210,"reload_finishes_next_shell_without_duplicate_positions:"+all.size());
            h.assertTrue(old.stream().allMatch(AmberCrystalBlockEntity::isRemoved),"old_shell_removed_after_new_shell");
            for(var offset:shape.offsets(98))h.assertTrue(level.getBlockState(origin.offset(offset)).isAir(),"old_shell_positions_are_empty");
            h.assertTrue(all.stream().allMatch(c -> c.algorithm.getInt("layer")==1 && c.growth.getInt("waves")==0 && !c.growth.getBoolean("pending")),"pending_wave_committed_once");
            for(var c:all)level.removeBlock(c.getBlockPos(),false);player.discard();h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=80,batch="follow_motion")
    public static void eachWaveContinuesWithNewBlocksAndEntities(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(8,14,8));
        var players=new ArrayList<FakePlayer>();var seeds=new ArrayList<UUID>();
        for(boolean moving:List.of(false,true)) {
            var player=player(h,moving?"AmberEntityFollow":"AmberBlockFollow",center.offset(moving?16:0,0,0));players.add(player);
            var create=new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(1);
            if(!moving)create=((AmberCrystalNode)create.kind().definition()).withShape(create,true);
            var nodes=new ArrayList<PathAbilityDesign.Node>();nodes.add(create);
            if(moving)nodes.add(new PathAbilityDesign.Node("before",SrpsAbilityNodes.TRANSFIGURE,0,0));
            nodes.add(new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(2));
            nodes.add(new PathAbilityDesign.Node("third",SrpsAbilityNodes.COUNT,0,0,0));
            nodes.add(new PathAbilityDesign.Node("after",SrpsAbilityNodes.TRANSFIGURE,0,0));
            nodes.add(new PathAbilityDesign.Node("direction",SrpsAbilityNodes.DIRECTION,0,0,3));
            nodes.add(new PathAbilityDesign.Node("motion",SrpsAbilityNodes.MOTION,0,0).withActionTier(2));
            var edges=new ArrayList<PathAbilityDesign.Edge>();String from="root.0";
            for(var node:nodes) {edges.add(new PathAbilityDesign.Edge(from,node.id()));from=node.id();}
            var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
            PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(nodes,edges),rules);
            h.assertTrue(!PathAbilityCircuits.activeRoutes(player,SrpsPaths.PRESERVATION).isEmpty(),"follow_graph_is_within_budget");
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
            player.setPos(player.position().add(0,0,-6));
            var initial=entities(h,center,player.getUUID());
            if(moving) {
                h.assertTrue(initial.size()==10,"initial_entity_before_growth");initial.forEach(e -> e.setNoGravity(true));
                seeds.add(initial.getFirst().blockData.getUUID("crystal_id"));
            } else {
                h.assertTrue(initial.isEmpty(),"count_blocks_initial_downstream_transfigure");
                seeds.add(crystals(h,center,player.getUUID()).getFirst().id);
            }
        }
        h.runAfterDelay(8,() -> {
            for(int i=0;i<players.size();i++) {
                var player=players.get(i);var all=entities(h,center,player.getUUID());
                h.assertTrue(all.size()==(i==0?98:56),"third_execution_receives_complete_new_shape:"+i+":"+all.size());
                h.assertTrue(all.stream().allMatch(e -> e.blockData.getCompound("algorithm").getInt("layer")==2),"new_generation_reaches_transfigure");
                var state=player.getData(SrpsPathData.CIRCUIT_STATE);state.activate(SrpsPaths.PRESERVATION);
                h.assertTrue(!state.ready("motion",PathRewards.time(player))
                    && all.stream().anyMatch(e -> e.getDeltaMovement().y>0),"downstream_motion_executed_on_new_generation_before_world_collisions");
                var seed=seeds.get(i);h.assertTrue(all.stream().noneMatch(e -> e.blockData.getUUID("crystal_id").equals(seed)),"downstream_does_not_reuse_seed");
                h.assertTrue(crystals(h,center,player.getUUID()).isEmpty(),"new_block_parameters_transfigure_every_member");
            }
        });
        h.runAfterDelay(65,() -> {for(var player:players) {h.assertTrue(entities(h,center,player.getUUID()).isEmpty() && crystals(h,center,player.getUUID()).isEmpty(),"follow_keeps_original_expiry");player.discard();}h.succeed();});
    }
    @GameTest(template="growth",timeoutTicks=40,batch="follow_edit")
    public static void editingGraphCancelsGrowthContinuation(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberCancelFollow",center);
        PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
        var nodes=List.of(new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(1),
            new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(2),
            new PathAbilityDesign.Node("third",SrpsAbilityNodes.COUNT,0,0,0),new PathAbilityDesign.Node("after",SrpsAbilityNodes.TRANSFIGURE,0,0));
        var edges=new ArrayList<PathAbilityDesign.Edge>();String from="root.0";
        for(var node:nodes) {edges.add(new PathAbilityDesign.Edge(from,node.id()));from=node.id();}
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(nodes,edges),rules);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        PathAbilityCircuits.disconnect(player,SrpsPaths.PRESERVATION,"after");
        h.runAfterDelay(12,() -> {
            h.assertTrue(entities(h,center,player.getUUID()).isEmpty(),"edited_graph_does_not_run_old_descendants");
            var all=crystals(h,center,player.getUUID());h.assertTrue(all.size()==25,"shape_growth_still_completes");
            for(var c:all)h.getLevel().removeBlock(c.getBlockPos(),false);player.discard();h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=80,batch="follow_wait")
    public static void growthContinuationCanWaitBeforeUsingNewBlocks(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberWaitFollow",center);
        PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
        var nodes=List.of(new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(1),
            new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(2),
            new PathAbilityDesign.Node("third",SrpsAbilityNodes.COUNT,0,0,0),new PathAbilityDesign.Node("wait",SrpsAbilityNodes.WAIT_TRIGGER,0,0),
            new PathAbilityDesign.Node("after",SrpsAbilityNodes.TRANSFIGURE,0,0));
        var edges=new ArrayList<PathAbilityDesign.Edge>();String from="root.0";
        for(var node:nodes) {edges.add(new PathAbilityDesign.Edge(from,node.id()));from=node.id();}
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(nodes,edges),rules);
        h.assertTrue(!PathAbilityCircuits.activeRoutes(player,SrpsPaths.PRESERVATION).isEmpty(),"waiting_follow_graph_is_active");
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.runAfterDelay(12,() -> h.assertTrue(crystals(h,center,player.getUUID()).size()==25 && entities(h,center,player.getUUID()).isEmpty(),"new_generation_waits_before_downstream_action"));
        h.runAfterDelay(28,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            var all=entities(h,center,player.getUUID());
            h.assertTrue(all.size()==25 && all.stream().allMatch(e -> e.blockData.getCompound("algorithm").getInt("layer")==2),"retained_new_block_parameters_resume_after_growth_finishes");
        });
        h.runAfterDelay(65,() -> {h.assertTrue(crystals(h,center,player.getUUID()).isEmpty() && entities(h,center,player.getUUID()).isEmpty(),"wait_does_not_extend_crystal_expiry");player.discard();h.succeed();});
    }
    @GameTest(template="growth",timeoutTicks=80,batch="fast_growth")
    public static void longLivedGrowthCompletesWithinTwoSeconds(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(10,15,20));var players=new ArrayList<FakePlayer>();
        for(int i=0;i<2;i++) {
            var origin=center.offset(i*28,0,0);var player=player(h,"AmberFast"+i,origin.north(16));players.add(player);
            for(var at:BlockPos.betweenClosed(origin.offset(-9,-9,-9),origin.offset(9,9,9))) {level.getChunkAt(at);level.setBlock(at,Blocks.AIR.defaultBlockState(),18);}
            var seeds=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(PathShapeParameter.Form.SHELL,Direction.NORTH),98,20);
            h.assertTrue(seeds.size()==98,"fast_growth_full_seed_count:"+i+":"+seeds.size());
            h.assertTrue(AmberCrystals.startGrowth(player,seeds.stream().map(c -> c.id).toList(),10).size()==98,"fast_growth_scheduled");
        }
        long expires=level.getGameTime()+400;
        h.runAfterDelay(40,() -> {
            for(int i=0;i<players.size();i++) {
                var all=crystals(h,center.offset(i*28,0,0),players.get(i).getUUID());
                h.assertTrue(all.size()>200,"fast_growth_full_shell");
                h.assertTrue(all.stream().allMatch(c -> c.algorithm.getInt("layer")==5 && c.growth.getInt("waves")==0 && !c.growth.getBoolean("pending") && c.expires==expires),"growth_completes_by_40_ticks_without_changing_expiry");
            }
        });
        h.runAfterDelay(60,() -> {
            for(int i=0;i<players.size();i++) {
                var all=crystals(h,center.offset(i*28,0,0),players.get(i).getUUID());
                h.assertTrue(!all.isEmpty(),"growth_deadline_does_not_expire_crystals");
                all.forEach(c -> level.removeBlock(c.getBlockPos(),false));players.get(i).discard();
            }
            h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=40,batch="deadline_stress")
    public static void simultaneousGrowthFinishesBeforeExpiry(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(10,15,20));var players=new ArrayList<FakePlayer>();
        for(int i=0;i<2;i++) {
            var origin=center.offset(i*20,0,0);var player=player(h,"AmberDeadline"+i,origin.north(13));players.add(player);
            var seed=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(PathShapeParameter.Form.SHELL,Direction.NORTH),1,1).getFirst();
            h.assertTrue(AmberCrystals.startGrowth(player,List.of(seed.id),10).size()==1,"five_waves_scheduled");
        }
        h.runAfterDelay(19,() -> {
            for(int i=0;i<players.size();i++) {
                var all=crystals(h,center.offset(i*20,0,0),players.get(i).getUUID());
                h.assertTrue(all.size()>200,"large_final_sphere_visible_before_expiry:"+all.size());
                h.assertTrue(all.stream().allMatch(c -> c.expires>level.getGameTime() && c.algorithm.getInt("layer")==5 && c.growth.getInt("waves")==0 && !c.growth.getBoolean("pending")),"both_batches_complete_five_waves_before_deadline");
            }
        });
        h.runAfterDelay(21,() -> {for(int i=0;i<players.size();i++) {h.assertTrue(crystals(h,center.offset(i*20,0,0),players.get(i).getUUID()).isEmpty(),"deadline_not_extended");players.get(i).discard();}h.succeed();});
    }
    @GameTest(template="growth",timeoutTicks=30,batch="follow_deadline")
    public static void growthWaitIsClampedBeforeExpiry(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberWaitDeadline",center);
        var nodes=List.of(new PathAbilityDesign.Node("duration",SrpsAbilityNodes.CONSTANT,0,0,0),
            new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(1),
            new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(2),
            new PathAbilityDesign.Node("third",SrpsAbilityNodes.COUNT,0,0,0),new PathAbilityDesign.Node("wait",SrpsAbilityNodes.WAIT_TRIGGER,0,0),
            new PathAbilityDesign.Node("after",SrpsAbilityNodes.TRANSFIGURE,0,0));
        var edges=new ArrayList<PathAbilityDesign.Edge>();String from="root.0";
        for(var node:nodes) {edges.add(new PathAbilityDesign.Edge(from,node.id()));from=node.id();}
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(nodes,edges),rules);
        h.assertTrue(!PathAbilityCircuits.activeRoutes(player,SrpsPaths.PRESERVATION).isEmpty(),"deadline_graph_active");
        long expiry=h.getLevel().getGameTime()+20;PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.runAfterDelay(19,() -> {
            PathAbilitySources.tick(new PlayerTickEvent.Post(player));
            var all=entities(h,center,player.getUUID());
            h.assertTrue(all.size()==56 && all.stream().allMatch(e -> e.blockData.getLong("expires")==expiry && e.blockData.getCompound("algorithm").getInt("layer")==2),"wait_resumes_new_generation_before_one_second_expiry");
            h.assertTrue(h.getLevel().getGameTime()<expiry,"downstream_effect_runs_before_expiry");
        });
        h.runAfterDelay(21,() -> {h.assertTrue(entities(h,center,player.getUUID()).isEmpty() && crystals(h,center,player.getUUID()).isEmpty(),"wait_cannot_extend_expiry");player.discard();h.succeed();});
    }
    @GameTest(template="growth",timeoutTicks=25)
    public static void growthIgnoresPlayersAndLivingEntities(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var players=new ArrayList<FakePlayer>();var mobs=new ArrayList<ArmorStand>();
        for(boolean moving:List.of(false,true)) {
            var origin=center.offset(moving?12:0,0,6);var player=player(h,moving?"AmberLivingEntity":"AmberLivingBlock",origin.north(6));players.add(player);
            var seed=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,Direction.NORTH),1,1).getFirst();
            if(moving) {var entity=TransfiguredBlocks.create(player,origin,1);entity.setNoGravity(true);}
            player.setPos(origin.east().getCenter());player.setInvulnerable(true);
            var mob=new ArmorStand(h.getLevel(),origin.getX()-.5,origin.getY(),origin.getZ()+.5);mob.setNoGravity(true);mob.setInvulnerable(true);h.getLevel().addFreshEntity(mob);mobs.add(mob);
            h.assertTrue(AmberCrystals.startGrowth(player,List.of(seed.id),1).size()==1,"living_overlap_growth_scheduled");
        }
        h.runAfterDelay(19,() -> {
            h.assertTrue(crystals(h,center,players.get(0).getUUID()).size()==9,"real_growth_does_not_omit_living_occupied_cells");
            h.assertTrue(entities(h,center,players.get(1).getUUID()).size()==9,"entity_growth_does_not_omit_living_occupied_cells");
            h.assertTrue(players.stream().allMatch(Entity::isAlive) && mobs.stream().allMatch(Entity::isAlive),"growth_does_not_remove_living_entities");
            mobs.forEach(Entity::discard);players.forEach(Entity::discard);h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=40)
    public static void shapeReplacementPreservesUnrelatedBlocks(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberShapeObstacle",center);
        var origin=center.offset(0,0,8);var old=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,Direction.NORTH),1,5).getFirst();
        level.setBlock(origin.above(),Blocks.BEDROCK.defaultBlockState(),3);AmberCrystals.startGrowth(player,List.of(old.id),1);
        h.runAfterDelay(12,() -> {
            var all=crystals(h,center,player.getUUID());h.assertTrue(all.size()==8 && old.isRemoved(),"blocked_cell_is_skipped_and_old_wall_replaced");
            h.assertTrue(level.getBlockState(origin.above()).is(Blocks.BEDROCK),"unrelated_block_not_destroyed_during_cleanup");
            for(var c:all)level.removeBlock(c.getBlockPos(),false);level.removeBlock(origin.above(),false);player.discard();h.succeed();
        });
    }
}
