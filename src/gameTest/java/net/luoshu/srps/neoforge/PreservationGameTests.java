package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_preservation")
@PrefixGameTestTemplate(false)
public final class PreservationGameTests {
    @GameTest(template="growth",timeoutTicks=120)
    public static void crystalNodeCooldownLastsExactlyFiveSeconds(GameTestHelper h) {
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
        h.runAfterDelay(99,() -> {
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
            h.assertTrue(crystals(h,center,player.getUUID()).isEmpty(),"cooldown_blocks_tick_99");
        });
        h.runAfterDelay(100,() -> {
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
            h.assertTrue(crystals(h,center,player.getUUID()).size()==1,"cooldown_allows_tick_100");
            player.discard();h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=40)
    public static void independentShapesSkipObstaclesWithoutSharedCapacity(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberPartial",center);var level=h.getLevel();
        player.setPos(center.above(8).getCenter());
        var occupied=AmberCrystals.create(player,center.offset(0,0,-4).getCenter(),new PathShapeParameter(PathShapeParameter.Form.SHELL,net.minecraft.core.Direction.NORTH),97);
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
            var created=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(form,net.minecraft.core.Direction.NORTH),2);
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
        var level=h.getLevel();var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"AmberCheck"));
        var center=h.absolutePos(new BlockPos(6,12,6));player.setPos(center.getX()+.5,center.getY(),center.getZ()+.5);player.setNoGravity(true);level.addNewPlayer(player);
        PathRewards.unlock(player,SrpsPaths.PRESERVATION);PathData.setLevel(player,SrpsPaths.PRESERVATION,100);MainPathManager.select(player,SrpsPaths.PRESERVATION);
        var position=new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0);
        var create=new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(10);
        create=((net.luoshu.srps.neoforge.system.path.content.AmberCrystalNode)create.kind().definition()).withShape(create,true);
        var graph=new PathAbilityDesign.Graph(List.of(position,create),List.of(new PathAbilityDesign.Edge("root.0","position"),new PathAbilityDesign.Edge("position","create")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,graph,rules);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var positions=new PathShapeParameter(PathShapeParameter.Form.SHELL,net.minecraft.core.Direction.NORTH).offsets(98).stream().map(offset -> center.offset(offset)).toList();
        h.assertTrue(positions.stream().allMatch(pos -> level.getBlockState(pos).is(SrpsBlocks.AMBER_CRYSTAL.get())),"graph_places_98_real_blocks");
        h.assertTrue(AmberCrystals.create(player,center.offset(0,0,6).getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,net.minecraft.core.Direction.NORTH),1).size()==1,"independent_batch_capacity");
        var state=level.getBlockState(positions.getFirst());h.assertTrue(state.getDestroySpeed(level,positions.getFirst())==1.5F,"finite_mining_hardness");
        h.assertTrue(!state.getCollisionShape(level,positions.getFirst()).isEmpty(),"full_block_collision");
        var origin=player.position();player.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(4,0,0));
        h.assertTrue(player.getX()-origin.x<2.3,"real_wall_blocks_movement");player.setPos(origin);
        var mined=positions.getFirst();h.assertTrue(player.gameMode.destroyBlock(mined),"survival_player_can_mine_crystal");h.assertTrue(level.getBlockState(mined).isAir(),"mined_block_removed");
        var isolated=center.offset(16,0,0);var spawned=AmberCrystals.create(player,isolated.getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,net.minecraft.core.Direction.NORTH),1);h.assertTrue(spawned.size()==1,"mining_releases_capacity");
        level.explode(null,isolated.getX()+.5,isolated.getY()+.5,isolated.getZ()+.5,4,net.minecraft.world.level.Level.ExplosionInteraction.TNT);
        h.assertTrue(level.getBlockState(isolated).isAir(),"explosion_destroys_crystal");
        var replaced=positions.get(1);level.setBlock(replaced,Blocks.STONE.defaultBlockState(),3);
        var saved=(AmberCrystalBlockEntity)level.getBlockEntity(positions.get(2));long expiry=saved.expires;
        var tag=saved.saveWithFullMetadata(level.registryAccess());
        var restored=net.minecraft.world.level.block.entity.BlockEntity.loadStatic(saved.getBlockPos(),saved.getBlockState(),tag,level.registryAccess());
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
        var level=h.getLevel();var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"AmberBatch"));
        var center=h.absolutePos(new BlockPos(6,12,6));player.setPos(center.getCenter());player.setNoGravity(true);level.addNewPlayer(player);
        PathRewards.unlock(player,SrpsPaths.PRESERVATION);PathData.setLevel(player,SrpsPaths.PRESERVATION,100);MainPathManager.select(player,SrpsPaths.PRESERVATION);
        var nodes=List.of(new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(1),
            new PathAbilityDesign.Node("duration",SrpsAbilityNodes.CONSTANT,0,0,10),
            new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0));
        var graph=new PathAbilityDesign.Graph(nodes,List.of(new PathAbilityDesign.Edge("root.0","create"),new PathAbilityDesign.Edge("create","duration"),new PathAbilityDesign.Edge("duration","transfigure")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,graph,rules);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var transformed=level.getEntitiesOfClass(net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity.class,player.getBoundingBox().inflate(20),entity -> entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()) && entity.blockData!=null && entity.blockData.hasUUID("owner") && entity.blockData.getUUID("owner").equals(player.getUUID()));
        h.assertTrue(transformed.size()==10,"tier_one_full_batch_reaches_existing_transfigure:"+transformed.size());
        for(var entity:transformed) {
            entity.setNoGravity(true);
            h.assertTrue(level.getBlockState(entity.blockPosition()).isAir(),"every_input_block_transfigured");
            h.assertTrue(entity.blockData.getLong("expires")==level.getGameTime()+60,"transfigure_keeps_original_expiry");
        }
        h.runAfterDelay(40,() -> h.assertTrue(transformed.stream().allMatch(net.minecraft.world.entity.Entity::isAlive),"batch_alive_before_original_deadline"));
        h.runAfterDelay(61,() -> {
            for(var entity:transformed)if(entity.isAlive())entity.tick();
            h.assertTrue(transformed.stream().noneMatch(net.minecraft.world.entity.Entity::isAlive),"long_transfigure_duration_cannot_extend_crystal_lifetime");
            player.discard();h.succeed();
        });
    }


    private static FakePlayer player(GameTestHelper h,String name,BlockPos center) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),name));player.setPos(center.getCenter());player.setNoGravity(true);h.getLevel().addNewPlayer(player);
        PathRewards.unlock(player,SrpsPaths.PRESERVATION);PathData.setLevel(player,SrpsPaths.PRESERVATION,100);MainPathManager.select(player,SrpsPaths.PRESERVATION);return player;
    }
    private static List<AmberCrystalBlockEntity> crystals(GameTestHelper h,BlockPos center,UUID owner) {
        var result=new ArrayList<AmberCrystalBlockEntity>();
        for(var pos:BlockPos.betweenClosed(center.offset(-12,-8,-12),center.offset(20,12,20)))
            if(h.getLevel().getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal && owner.equals(crystal.owner))result.add(crystal);
        return result;
    }
    private static List<net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity> entities(GameTestHelper h,BlockPos center,UUID owner) {
        return h.getLevel().getEntitiesOfClass(net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity.class,new net.minecraft.world.phys.AABB(center).inflate(32),
            e -> e.blockData!=null && e.blockData.hasUUID("owner") && e.blockData.getUUID("owner").equals(owner));
    }
    @GameTest(template="growth",timeoutTicks=150)
    public static void inlineShapeDurationAndWholeWallReplacement(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberInlineGraph",center);
        PathData.setLevel(player,SrpsPaths.PRESERVATION,20);
        var nodes=List.of(new PathAbilityDesign.Node("duration",SrpsAbilityNodes.CONSTANT,0,0,5),
            new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(1),
            new PathAbilityDesign.Node("unused_number",SrpsAbilityNodes.CONSTANT,0,0,1),
            new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(2));
        var edges=new ArrayList<PathAbilityDesign.Edge>();String previous="root.0";
        for(var node:nodes) {edges.add(new PathAbilityDesign.Edge(previous,node.id()));previous=node.id();}
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Graph(nodes,edges),rules);
        long expires=level.getGameTime()+120;PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var originals=crystals(h,center,player.getUUID());
        h.assertTrue(originals.size()==1 && originals.getFirst().expires==expires,"inline_shape_needs_no_shape_node_and_duration_is_six_seconds");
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
        h.runAfterDelay(122,() -> {h.assertTrue(crystals(h,center,player.getUUID()).isEmpty(),"replacement_does_not_reset_crystal_expiry");player.discard();h.succeed();});
    }
    @GameTest(template="growth",timeoutTicks=130)
    public static void movingShapesInheritAlgorithmStateAndReplaceOldEntities(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(8,14,8));var player=player(h,"AmberMovingShapes",center);
        var originals=new ArrayList<net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity>();
        for(int i=0;i<2;i++) {
            var shape=new PathShapeParameter(i==0?PathShapeParameter.Form.WALL:PathShapeParameter.Form.SHELL,net.minecraft.core.Direction.NORTH);
            var crystal=AmberCrystals.create(player,center.offset(i*10,0,6).getCenter(),shape,1,5).getFirst();
            if(i==0)h.assertTrue(AmberCrystals.startGrowth(player,List.of(crystal.id),2).size()==1,"growth_before_transfigure");
            var parent=net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks.create(player,crystal.getBlockPos(),8);originals.add(parent);
            if(i==1)h.assertTrue(AmberCrystals.startGrowth(player,List.of(crystal.id),2).size()==1,"growth_after_transfigure");
            net.luoshu.srps.neoforge.system.path.content.PhasingEntities.apply(player,List.of(parent),2);
            parent.setNoGravity(true);parent.setDeltaMovement(new Vec3(.08,.01,-.04));parent.setInvulnerable(true);parent.setSilent(true);parent.setTicksFrozen(37);
            var nested=new net.minecraft.nbt.CompoundTag();nested.putInt("value",17);parent.getPersistentData().put("growth_test",nested);parent.blockData.put("growth_test",nested.copy());parent.addTag("growth_test");
        }
        h.runAfterDelay(24,() -> {
            var all=entities(h,center,player.getUUID());
            h.assertTrue(all.size()==87,"wall_and_shell_expand_by_their_own_algorithms:"+all.size());
            h.assertTrue(originals.stream().noneMatch(net.minecraft.world.entity.Entity::isAlive),"all_old_entities_destroyed");
            h.assertTrue(all.stream().allMatch(e -> e.blockData.getCompound("algorithm").getInt("layer")==2 && e.blockData.getCompound("growth").getInt("waves")==0),"two_complete_replacement_waves");
            for(var e:all) {
                h.assertTrue(e.isNoGravity() && e.isInvulnerable() && e.isSilent() && e.getTicksFrozen()==37 && e.getTags().contains("growth_test"),"entity_state_survives_replacement");
                h.assertTrue(e.getDeltaMovement().lengthSqr()>0 && Math.abs(e.getDeltaMovement().x/e.getDeltaMovement().z+2)<1.0E-6,"velocity_inherited");
                h.assertTrue(e.getPersistentData().getCompound("growth_test").getInt("value")==17 && e.blockData.getCompound("growth_test").getInt("value")==17,"complete_nested_data_inherited");
                h.assertTrue(net.luoshu.srps.neoforge.system.path.content.PhasingEntities.active(e),"runtime_phasing_inherited_before_old_entity_removal");
                var algorithm=e.blockData.getCompound("algorithm");var offset=BlockPos.of(algorithm.getLong("offset"));
                h.assertTrue(algorithm.getBoolean("shell")?offset.distSqr(BlockPos.ZERO)>=2.25 && offset.distSqr(BlockPos.ZERO)<6.25:offset.getZ()==0,"shape_offsets_remain_wall_or_hollow_shell");
            }
            all.getFirst().blockData.getCompound("growth_test").putInt("value",99);
            h.assertTrue(all.stream().skip(1).allMatch(e -> e.blockData.getCompound("growth_test").getInt("value")==17),"new_individual_data_is_independent");
        });
        h.runAfterDelay(45,() -> h.assertTrue(entities(h,center,player.getUUID()).stream().noneMatch(net.luoshu.srps.neoforge.system.path.content.PhasingEntities::active),"replacement_does_not_extend_phasing"));
        h.runAfterDelay(102,() -> {h.assertTrue(entities(h,center,player.getUUID()).isEmpty(),"moving_shapes_keep_original_expiry");player.discard();h.succeed();});
    }
    @GameTest(template="growth",timeoutTicks=80)
    public static void partialShellReplacementResumesAfterReload(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberReloadShape",center);
        var origin=center.offset(0,0,8);var shape=new PathShapeParameter(PathShapeParameter.Form.SHELL,net.minecraft.core.Direction.NORTH);
        var old=AmberCrystals.create(player,origin.getCenter(),shape,98,5);
        h.assertTrue(old.size()==98,"initial_hollow_shell");
        h.assertTrue(AmberCrystals.startGrowth(player,old.stream().map(c -> c.id).toList(),1).size()==98,"whole_batch_growth_scheduled");
        h.runAfterDelay(2,() -> {
            var pending=crystals(h,center,player.getUUID()).stream().filter(c -> c.growth.getBoolean("pending")).toList();
            h.assertTrue(!pending.isEmpty() && pending.size()<210,"large_wave_is_spread_over_ticks");
            var chosen=pending.getFirst();var saved=chosen.saveWithFullMetadata(level.registryAccess());
            var restored=(AmberCrystalBlockEntity)net.minecraft.world.level.block.entity.BlockEntity.loadStatic(chosen.getBlockPos(),chosen.getBlockState(),saved,level.registryAccess());
            h.assertTrue(restored.algorithm.equals(chosen.algorithm) && restored.growth.equals(chosen.growth),"save_preserves_algorithm_layer_and_pending_replacement");
            level.removeBlockEntity(chosen.getBlockPos());level.setBlockEntity(restored);AmberCrystals.register(level,restored);
            try {
                var method=net.luoshu.srps.neoforge.system.path.preservation.AmberCrystalGrowth.class.getDeclaredMethod("unload",Object.class);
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
            if(!moving)create=((net.luoshu.srps.neoforge.system.path.content.AmberCrystalNode)create.kind().definition()).withShape(create,true);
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
                h.assertTrue(!state.ready("motion",net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards.time(player))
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
            PathAbilitySources.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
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
            var seeds=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(PathShapeParameter.Form.SHELL,net.minecraft.core.Direction.NORTH),98,20);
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
            var seed=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(PathShapeParameter.Form.SHELL,net.minecraft.core.Direction.NORTH),1,1).getFirst();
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
            PathAbilitySources.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
            var all=entities(h,center,player.getUUID());
            h.assertTrue(all.size()==56 && all.stream().allMatch(e -> e.blockData.getLong("expires")==expiry && e.blockData.getCompound("algorithm").getInt("layer")==2),"wait_resumes_new_generation_before_one_second_expiry");
            h.assertTrue(h.getLevel().getGameTime()<expiry,"downstream_effect_runs_before_expiry");
        });
        h.runAfterDelay(21,() -> {h.assertTrue(entities(h,center,player.getUUID()).isEmpty() && crystals(h,center,player.getUUID()).isEmpty(),"wait_cannot_extend_expiry");player.discard();h.succeed();});
    }
    @GameTest(template="growth",timeoutTicks=25)
    public static void growthIgnoresPlayersAndLivingEntities(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(10,14,10));var players=new ArrayList<FakePlayer>();var mobs=new ArrayList<net.minecraft.world.entity.decoration.ArmorStand>();
        for(boolean moving:List.of(false,true)) {
            var origin=center.offset(moving?12:0,0,6);var player=player(h,moving?"AmberLivingEntity":"AmberLivingBlock",origin.north(6));players.add(player);
            var seed=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,net.minecraft.core.Direction.NORTH),1,1).getFirst();
            if(moving) {var entity=net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks.create(player,origin,1);entity.setNoGravity(true);}
            player.setPos(origin.east().getCenter());player.setInvulnerable(true);
            var mob=new net.minecraft.world.entity.decoration.ArmorStand(h.getLevel(),origin.getX()-.5,origin.getY(),origin.getZ()+.5);mob.setNoGravity(true);mob.setInvulnerable(true);h.getLevel().addFreshEntity(mob);mobs.add(mob);
            h.assertTrue(AmberCrystals.startGrowth(player,List.of(seed.id),1).size()==1,"living_overlap_growth_scheduled");
        }
        h.runAfterDelay(19,() -> {
            h.assertTrue(crystals(h,center,players.get(0).getUUID()).size()==9,"real_growth_does_not_omit_living_occupied_cells");
            h.assertTrue(entities(h,center,players.get(1).getUUID()).size()==9,"entity_growth_does_not_omit_living_occupied_cells");
            h.assertTrue(players.stream().allMatch(net.minecraft.world.entity.Entity::isAlive) && mobs.stream().allMatch(net.minecraft.world.entity.Entity::isAlive),"growth_does_not_remove_living_entities");
            mobs.forEach(net.minecraft.world.entity.Entity::discard);players.forEach(net.minecraft.world.entity.Entity::discard);h.succeed();
        });
    }
    @GameTest(template="growth",timeoutTicks=40)
    public static void shapeReplacementPreservesUnrelatedBlocks(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(10,14,10));var player=player(h,"AmberShapeObstacle",center);
        var origin=center.offset(0,0,8);var old=AmberCrystals.create(player,origin.getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,net.minecraft.core.Direction.NORTH),1,5).getFirst();
        level.setBlock(origin.above(),Blocks.BEDROCK.defaultBlockState(),3);AmberCrystals.startGrowth(player,List.of(old.id),1);
        h.runAfterDelay(12,() -> {
            var all=crystals(h,center,player.getUUID());h.assertTrue(all.size()==8 && old.isRemoved(),"blocked_cell_is_skipped_and_old_wall_replaced");
            h.assertTrue(level.getBlockState(origin.above()).is(Blocks.BEDROCK),"unrelated_block_not_destroyed_during_cleanup");
            for(var c:all)level.removeBlock(c.getBlockPos(),false);level.removeBlock(origin.above(),false);player.discard();h.succeed();
        });
    }
}
