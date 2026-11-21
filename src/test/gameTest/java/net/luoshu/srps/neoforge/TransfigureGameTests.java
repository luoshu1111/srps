package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.system.path.content.BlockRangeNode;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
import net.luoshu.srps.neoforge.entity.misc.*;
import net.luoshu.srps.neoforge.system.path.preservation.SettledAmber;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;
import net.minecraft.world.Container;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

@GameTestHolder("srps_transfigure")
@PrefixGameTestTemplate(false)
public final class TransfigureGameTests {
    private static ServerPlayer player(GameTestHelper h) {
        var player=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"TransfigureCheck"));
        player.setPos(h.absolutePos(new BlockPos(6,2,6)).getCenter());return player;
    }
    @GameTest(template="empty")
    public static void overdueTerrainRestoresAfterChunkReload(GameTestHelper h) {
        var level=h.getLevel();var owner=player(h);
        var pos=h.absolutePos(new BlockPos(1,5,1));
        level.setBlockAndUpdate(pos,Blocks.GOLD_BLOCK.defaultBlockState());
        var original=TransfiguredBlocks.create(owner,pos,100);
        var tag=new CompoundTag();original.save(tag);original.discard();
        var loaded=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);
        loaded.load(tag);loaded.setNoGravity(true);
        var data=loaded.getPersistentData().getCompound("srps:transfigure");
        h.assertTrue(data.contains("terrainDeadline"),"terrain_deadline_persisted");
        data.putLong("terrainDeadline",level.getGameTime()-1);
        level.addFreshEntity(loaded);
        h.runAfterDelay(2,() -> {
            h.assertTrue(loaded.isRemoved() && level.getBlockState(pos).is(Blocks.GOLD_BLOCK),"overdue_terrain_restores_without_another_lifetime");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void spatialCollisionsMatchVanillaDuringMovementAndSpawns(GameTestHelper h) {
        var level=h.getLevel();var origin=h.absolutePos(new BlockPos(1,1,1));
        var entities=new ArrayList<TransfiguredBlockEntity>();
        for(int i=0;i<64;i++) {
            var entity=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);
            entity.initialize(Blocks.STONE.defaultBlockState(),origin.offset(i%4,i/16,i/4%4));level.addFreshEntity(entity);entities.add(entity);
        }
        var source=entities.getFirst();var random=new Random(42);
        Runnable compare=() -> {
            for(int i=0;i<80;i++) {
                var box=source.getBoundingBox().move(random.nextDouble()*6-2,random.nextDouble()*6-2,random.nextDouble()*6-2).inflate(random.nextDouble()*2);
                var expected=level.getEntityCollisions(source,box).stream().map(VoxelShape::bounds).toList();
                var actual=TransfiguredCollisionIndex.collisions(level,source,box).stream().map(VoxelShape::bounds).toList();
                h.assertTrue(expected.size()==actual.size() && new HashSet<>(expected).equals(new HashSet<>(actual)),"spatial_candidates_must_match_vanilla_exactly");
            }
        };
        compare.run();
        for(int i=1;i<entities.size();i+=2)entities.get(i).setPos(entities.get(i).position().add(2.2,.3,-1.1));
        var boat=EntityType.BOAT.create(level);boat.setPos(source.position().add(1,0,1));level.addFreshEntity(boat);
        compare.run();
        boat.setPos(source.position().add(-1,0,0));entities.getLast().discard();compare.run();
        h.runAfterDelay(1,() -> {
            for(int i=1;i<entities.size();i+=2)if(entities.get(i).isAlive())entities.get(i).setPos(entities.get(i).position().add(-1.7,.2,.4));
            boat.discard();compare.run();
        });
        h.runAfterDelay(2,() -> {
            compare.run();for(var entity:entities)entity.discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=80)
    public static void sixtyFourIndependentBlocksMoveAndExpire(GameTestHelper h) {
        var level=h.getLevel();var player=player(h);
        var entities=new ArrayList<TransfiguredBlockEntity>();
        for(int i=0;i<64;i++) {
            var pos=h.absolutePos(new BlockPos(1+i%4,1+i/16,1+i/4%4));
            level.setBlock(pos,Blocks.GOLD_BLOCK.defaultBlockState(),18);
            var entity=TransfiguredBlocks.create(player,pos,2);
            h.assertTrue(entity!=null && !FallingBlockEntity.class.isInstance(entity),"custom_entity_replaces_vanilla_falling_blocks");
            entity.setNoGravity(true);entity.setDeltaMovement(0,.01,0);entities.add(entity);
        }
        double before=entities.getLast().getY();
        h.runAtTickTime(10,() -> {
            h.assertTrue(entities.stream().allMatch(Entity::isAlive),"all_64_remain_active");
            h.assertTrue(entities.getLast().getY()>before,"Custom entities retain movement: "+before+" -> "+entities.getLast().getY()+", velocity="+entities.getLast().getDeltaMovement()+", above="+level.getBlockState(entities.getLast().blockPosition().above()));
        });
        h.runAtTickTime(45,() -> {
            h.assertTrue(entities.stream().allMatch(Entity::isRemoved),"All 64 expire");
            for(var entity:entities)h.assertTrue(level.getBlockState(entity.blockPosition()).is(Blocks.GOLD_BLOCK),"each_entity_restores_its_block");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(h.absolutePos(BlockPos.ZERO)).inflate(8)).isEmpty(),"mass_expiry_has_no_item_drops");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void graphPassesEntityAndUsesOptionalSeconds(GameTestHelper h) {
        for(boolean explicit:List.of(false,true)) {
            var player=player(h);var path=SrpsPaths.TRAILBLAZE;
            PathRewards.unlock(player,path);PathData.setLevel(player,path,100);MainPathManager.select(player,path);
            var nodes=new ArrayList<PathAbilityDesign.Node>();
            if(explicit)nodes.add(new PathAbilityDesign.Node("seconds",SrpsAbilityNodes.CONSTANT,0,0,2));
            nodes.add(new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0));
            nodes.add(new PathAbilityDesign.Node("direction",SrpsAbilityNodes.DIRECTION,0,0,3));
            nodes.add(new PathAbilityDesign.Node("motion",SrpsAbilityNodes.MOTION,0,0));
            var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
            var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
            rules.set(0,new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT,List.of()));
            player.setData(SrpsPathData.NODE_UNLOCKS,nodes.stream().flatMap(node -> PathNodeUnlocks.plan(node.kind()).branches().stream())
                .map(PathNodeUnlocks.Branch::id).collect(java.util.stream.Collectors.toUnmodifiableSet()));
            PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),rules);
            var pos=h.absolutePos(new BlockPos(explicit?4:2,3,2));h.getLevel().setBlock(pos,Blocks.STONE.defaultBlockState(),3);
            PathAbilityExecution.triggerBlock(player,SrpsTriggers.BLOCK_INTERACT,pos);
            var entities=h.getLevel().getEntitiesOfClass(TransfiguredBlockEntity.class,new AABB(pos));
            h.assertTrue(entities.size()==1,"graph_creates_one_entity");
            var entity=entities.getFirst();
            h.assertTrue(entity.getPersistentData().getCompound("srps:transfigure").getLong("remaining")== (explicit?60:20),"optional_seconds_default_to_one_or_use_the_supplied_number");
            h.assertTrue(entity.getDeltaMovement().y>0,"downstream_motion_receives_the_falling_entity");entity.discard();
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void transfigureCooldownAppliesToBlockAndEnergyHits(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(3,3,3));
        var path=SrpsPaths.TRAILBLAZE;
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        var nodes=List.of(((BlockRangeNode)range.kind().definition()).configure(range,1.0),
            new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0));
        var graph=new PathAbilityDesign.Graph(nodes,List.of(new PathAbilityDesign.Edge("root.0","range"),
            new PathAbilityDesign.Edge("range","transfigure")));
        for(var trigger:List.of(SrpsTriggers.BLOCK_INTERACT,SrpsTriggers.IMAGINARY_ENERGY_HIT)) {
            var player=player(h);
            PathRewards.unlock(player,path);PathData.setLevel(player,path,100);MainPathManager.select(player,path);
            player.setData(SrpsPathData.NODE_UNLOCKS,nodes.stream().flatMap(node -> PathNodeUnlocks.plan(node.kind()).branches().stream())
                .map(PathNodeUnlocks.Branch::id).collect(java.util.stream.Collectors.toUnmodifiableSet()));
            PathAbilityCircuits.applyPreset(player,path,graph,Collections.nCopies(5,new PathAbilityRule(trigger,List.of())));
            Runnable activate=() -> {
                if(trigger==SrpsTriggers.BLOCK_INTERACT)PathAbilityExecution.triggerBlock(player,trigger,center);
                else PathAbilityExecution.triggerAt(player,trigger,null,1,new PathPositionParameter(center.getCenter(),Optional.empty()));
            };
            for(var pos:BlockPos.betweenClosed(center.offset(-1,-1,-1),center.offset(1,1,1)))level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
            activate.run();
            level.setBlock(center,Blocks.STONE.defaultBlockState(),3);
            level.setBlock(center.east(),Blocks.STONE.defaultBlockState(),3);
            activate.run();
            h.assertTrue(level.isEmptyBlock(center) && level.isEmptyBlock(center.east()),"one_activation_transfigures_the_whole_range_after_an_empty_attempt");
            level.setBlock(center,Blocks.GOLD_BLOCK.defaultBlockState(),3);
            activate.run();
            h.assertTrue(level.getBlockState(center).is(Blocks.GOLD_BLOCK),"cooldown_blocks_the_next_activation");
            var state=player.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(player);
            state.activate(path);
            h.assertTrue(!state.ready("transfigure",now+19) && state.ready("transfigure",now+20),"transfigure_cooldown_lasts_twenty_ticks");
        }
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void compactAmberReloadsAndWakesWithItsIdentity(GameTestHelper h) {
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(2,3,2));var player=player(h);
        for(var at:BlockPos.betweenClosed(pos.below(2),pos.above(2)))level.setBlock(at,Blocks.AIR.defaultBlockState(),18);
        level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(pos,SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3);
        var crystal=(AmberCrystalBlockEntity)level.getBlockEntity(pos);
        crystal.owner=player.getUUID();crystal.expires=level.getGameTime()+60;
        crystal.algorithm.putLong("offset",19L);
        var entity=TransfiguredBlocks.create(player,pos,6);entity.tick();
        var lifetime=entity.getPersistentData().getCompound("srps:transfigure");lifetime.putBoolean("compact",true);
        h.assertTrue(entity.restingOnSupport() && SettledAmber.pack(level,entity,lifetime),"eligible_amber_compacts");
        var chunk=level.getChunkAt(pos);var data=chunk.getData(SrpsPathData.SETTLED_AMBER);
        var copy=new SettledAmber();copy.deserializeNBT(level.registryAccess(),data.serializeNBT(level.registryAccess()));
        chunk.setData(SrpsPathData.SETTLED_AMBER,copy);
        h.assertTrue(entity.isRemoved() && SettledAmber.contains(level,pos),"chunk_owns_compacted_amber");
        level.removeBlock(pos.below(),false);
        h.runAfterDelay(4,() -> {
            var awake=(TransfiguredBlockEntity)level.getEntity(entity.getUUID());
            h.assertTrue(awake!=null && awake.isAlive() && awake.getY()<pos.getY(),"lost_support_wakes_original_entity");
            h.assertTrue(awake.blockData.equals(entity.blockData) && !SettledAmber.contains(level,pos),"wake_restores_crystal_and_removes_record");
            awake.discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void packedColumnFollowsItsLiveSupport(GameTestHelper h) {
        var level=h.getLevel();var owner=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        level.setBlock(pos.below(2),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        var base=TransfiguredBlocks.create(owner,pos.below(),10);base.tick();
        level.setBlock(pos,SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3);
        var crystal=(AmberCrystalBlockEntity)level.getBlockEntity(pos);
        crystal.owner=owner.getUUID();crystal.expires=level.getGameTime()+60;
        var top=TransfiguredBlocks.create(owner,pos,6);top.tick();
        var data=top.getPersistentData().getCompound("srps:transfigure");data.putBoolean("compact",true);
        h.assertTrue(SettledAmber.pack(level,top,data),"pack_above_live_support");
        h.runAfterDelay(3,() -> {
            h.assertTrue(SettledAmber.contains(level,pos),"column_stays_settled_on_live_support");
            base.discard();
            h.succeedWhen(() -> h.assertTrue(level.getEntity(top.getUUID()) instanceof TransfiguredBlockEntity awake
                && awake.getY()<pos.getY(),"column_rehydrates_when_live_support_leaves"));
        });
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void wakingAmberPreservesTheLastPhysicalTick(GameTestHelper h) {
        var level=h.getLevel();var owner=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        owner.setPos(pos.above(24).getCenter());owner.setNoGravity(true);level.addNewPlayer(owner);
        level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(pos,SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3);
        var crystal=(AmberCrystalBlockEntity)level.getBlockEntity(pos);
        crystal.owner=owner.getUUID();crystal.expires=level.getGameTime()+20;
        var entity=TransfiguredBlocks.create(owner,pos,1);entity.tick();
        var lifetime=entity.getPersistentData().getCompound("srps:transfigure");lifetime.putBoolean("compact",true);
        h.assertTrue(SettledAmber.pack(level,entity,lifetime),"pack_one_tick_before_crystal_expiry");
        SettledAmber.wake(level,pos);
        var awake=(TransfiguredBlockEntity)level.getEntity(entity.getUUID());
        awake.tick();
        var resumed=awake.getPersistentData().getCompound("srps:transfigure");
        h.assertTrue(resumed.getLong("remaining")==19,"wake_preserves_elapsed_tick");
        if(awake.isAlive())SettledAmber.pack(level,awake,resumed);
        h.assertTrue(awake.isRemoved() && SettledAmber.contains(level,pos),"restored_crystal_can_sleep_again");
        h.succeedWhen(() -> {
            h.assertTrue(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity restored
                && restored.id.equals(crystal.id),"physical_lifetime_restores_original_before_crystal_expiry");
            owner.discard();
        });
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void packedAmberExpiresAndNearbyPlayerWakesIt(GameTestHelper h) {
        var level=h.getLevel();var owner=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        var ids=new ArrayList<UUID>();
        for(int i=0;i<2;i++) {
            var at=pos.offset(i,0,0);
            level.setBlock(at.below(),Blocks.STONE.defaultBlockState(),3);
            level.setBlock(at,SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3);
            var crystal=(AmberCrystalBlockEntity)level.getBlockEntity(at);
            crystal.owner=owner.getUUID();crystal.expires=level.getGameTime()+(i==0?3:60);
            var entity=TransfiguredBlocks.create(owner,at,5);entity.tick();ids.add(entity.getUUID());
            var data=entity.getPersistentData().getCompound("srps:transfigure");data.putBoolean("compact",true);
            h.assertTrue(SettledAmber.pack(level,entity,data),"pack_expiry_and_proximity_fixture");
        }
        h.runAfterDelay(5,() -> {
            h.assertTrue(level.getBlockState(pos).isAir() && level.getEntity(ids.getFirst())==null
                && !SettledAmber.contains(level,pos),"packed_expiry_removes_record_and_block");
            var nearby=new net.neoforged.neoforge.common.util.FakePlayer(level,new GameProfile(UUID.randomUUID(),"AmberWake"));
            nearby.setPos(pos.north(3).getCenter());nearby.setNoGravity(true);level.addNewPlayer(nearby);
            h.runAfterDelay(5,() -> {
                var awake=level.getEntity(ids.getLast());
                h.assertTrue(awake instanceof TransfiguredBlockEntity && !SettledAmber.contains(level,pos.east()),"player_proximity_rehydrates_original_entity");
                awake.discard();nearby.discard();h.succeed();
            });
        });
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void settledStackWakesOnSupportRemovalAndImpulse(GameTestHelper h) {
        var level=h.getLevel();var player=player(h);var floor=h.absolutePos(new BlockPos(2,3,2));
        for(var pos:BlockPos.betweenClosed(floor.offset(-1,0,-1),floor.offset(1,4,1)))
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
        for(int y=0;y<3;y++)level.setBlock(floor.above(y),Blocks.STONE.defaultBlockState(),3);
        var bottom=TransfiguredBlocks.create(player,floor.above(),10);
        var top=TransfiguredBlocks.create(player,floor.above(2),10);
        bottom.tick();top.tick();
        h.assertTrue(bottom.restingOnSupport() && top.restingOnSupport(),"stack_reuses_real_support");
        var start=top.position();level.removeBlock(floor,false);
        bottom.tick();top.tick();
        h.assertTrue(bottom.getY()<floor.getY()+1 && top.getY()<start.y,"stack_falls_on_first_unsupported_tick");
        top.setDeltaMovement(.2,.4,0);bottom.discard();top.tick();
        h.assertTrue(top.getX()>start.x && top.getY()>start.y,"impulse_moves_previously_settled_block "+start+" "+top.position());
        top.discard();h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void lastsUntilExpiryAndRestoresWithoutItems(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(2,2,2));
        h.getLevel().setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos,Blocks.GOLD_BLOCK.defaultBlockState(),3);
        var entity=TransfiguredBlocks.create(player(h),pos,1);
        h.assertTrue(entity!=null && !entity.isAttackable() && h.getLevel().getBlockState(pos).isAir(),"source_becomes_a_non_dropping_falling_entity");
        h.runAtTickTime(10,() -> h.assertTrue(entity.isAlive() && h.getLevel().getBlockState(pos).isAir(),"landing_does_not_end_the_duration"));
        h.runAtTickTime(22,() -> {
            h.assertTrue(entity.isRemoved() && h.getLevel().getBlockState(pos).is(Blocks.GOLD_BLOCK),"expiry_restores_the_block");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,entity.getBoundingBox().inflate(3)).isEmpty(),"no_item_drops");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void retriesNearbyAndDisappearsWhenSealed(GameTestHelper h) {
        var player=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        h.getLevel().setBlock(pos,Blocks.GOLD_BLOCK.defaultBlockState(),3);
        var entity=TransfiguredBlocks.create(player,pos,1);
        h.assertTrue(entity!=null,"valid_block_transforms");
        h.getLevel().setBlock(pos,Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(TransfiguredBlocks.restore(player,entity) && h.getLevel().getBlockState(pos.above()).is(Blocks.GOLD_BLOCK),"occupied_origin_retries_above_without_replacing_stone");
        entity.discard();
        var source=pos.offset(3,0,0);h.getLevel().setBlock(source,Blocks.GOLD_BLOCK.defaultBlockState(),3);
        var trapped=TransfiguredBlocks.create(player,source,.05);
        for(var p:List.of(source,source.above(),source.below(),source.north(),source.south(),source.east(),source.west()))h.getLevel().setBlock(p,Blocks.STONE.defaultBlockState(),3);
        trapped.tick();
        h.assertTrue(trapped.isRemoved(),"seven_blocked_positions_end_the_entity");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,trapped.getBoundingBox().inflate(3)).isEmpty(),"failed_placement_never_drops_items");h.succeed();
    }
    @GameTest(template="empty")
    public static void preservesBlockEntityDataAcrossSaveAndExpiry(GameTestHelper h) {
        var player=player(h);var level=h.getLevel();
        for(var block:List.of(Blocks.CHEST,Blocks.FURNACE,Blocks.SHULKER_BOX)) {
            var pos=h.absolutePos(new BlockPos(2,3,2));
            level.setBlock(pos,block.defaultBlockState(),3);
            var original=(BaseContainerBlockEntity)level.getBlockEntity(pos);
            original.setItem(0,new ItemStack(Items.DIAMOND,7));
            var named=original.saveWithoutMetadata(level.registryAccess());
            named.putString("CustomName","\"Saved container\"");
            original.loadWithComponents(named,level.registryAccess());
            original.getPersistentData().putString("srps:test","preserved");
            var expected=original.saveWithoutMetadata(level.registryAccess());
            var entity=TransfiguredBlocks.create(player,pos,.05);
            h.assertTrue(entity!=null && level.getBlockState(pos).isAir(),"container_transforms");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(2)).isEmpty(),"removing_container_does_not_spill_inventory");
            var saved=new CompoundTag();entity.save(saved);entity.discard();
            var loaded=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);loaded.load(saved);
            level.setBlock(pos,Blocks.STONE.defaultBlockState(),3);
            loaded.tick();
            var restored=level.getBlockEntity(pos.above());
            h.assertTrue(loaded.isRemoved() && restored!=null && restored.getBlockState().is(block),"expiry_restores_container_at_nearby_free_position");
            h.assertTrue(expected.equals(restored.saveWithoutMetadata(level.registryAccess())),"inventory_name_and_persistent_data_survive_entity_save_load_and_relocation");
            level.removeBlockEntity(pos.above());level.setBlock(pos.above(),Blocks.AIR.defaultBlockState(),3);
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void pairedBlocksRoundTripFromEitherHalf(GameTestHelper h) {
        var level=h.getLevel();var player=player(h);var base=h.absolutePos(new BlockPos(2,3,2));
        for(var block:List.of(Blocks.OAK_DOOR,Blocks.IRON_DOOR,Blocks.RED_BED,Blocks.LILAC,Blocks.CHEST)) {
            for(var direction:Direction.Plane.HORIZONTAL)for(boolean second:List.of(false,true)) {
                var states=pairStates(block,direction);
                var offset=block instanceof BedBlock?direction.getNormal():block instanceof ChestBlock?ChestBlock.getConnectedDirection(states.getFirst()).getNormal():Direction.UP.getNormal();
                var positions=List.of(base,base.offset(offset));
                for(var at:positions)level.setBlock(at.below(),Blocks.GRASS_BLOCK.defaultBlockState(),18);
                for(int i=0;i<2;i++)level.setBlock(positions.get(i),states.get(i),18);
                var expected=new ArrayList<CompoundTag>();
                for(int i=0;i<2;i++) {
                    var be=level.getBlockEntity(positions.get(i));
                    if(be!=null) {
                        be.getPersistentData().putInt("half",i);
                        if(be instanceof Container container)container.setItem(0,new ItemStack(Items.DIAMOND,i+2));
                    }
                    expected.add(be==null?null:be.saveWithoutMetadata(level.registryAccess()));
                }
                var root=TransfiguredBlocks.create(player,positions.get(second?1:0),.1);
                h.assertTrue(root!=null,"Pair transforms from either half: "+block);
                for(var at:positions)h.assertTrue(level.getBlockState(at).isAir(),"both_halves_removed_without_neighbour_destruction");
                var follower=(TransfiguredBlockEntity)level.getEntity(root.getPersistentData().getCompound("srps:transfigure").getCompound("pair").getUUID("entity"));
                h.assertTrue(follower!=null,"second_half_has_a_visible_entity");
                var rootSave=new CompoundTag();root.save(rootSave);var partSave=new CompoundTag();follower.save(partSave);
                root.discard();follower.discard();
                root=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);root.load(rootSave);root.setNoGravity(true);
                follower=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);follower.load(partSave);
                level.addFreshEntity(root);level.addFreshEntity(follower);
                root.tick();
                follower.tick();
                var relative=BlockPos.of(root.getPersistentData().getCompound("srps:transfigure").getCompound("pair").getLong("offset"));
                h.assertTrue(follower.position().subtract(root.position()).distanceTo(Vec3.atLowerCornerOf(relative))<.001,"pair_keeps_relative_position");
                root.tick();
                h.assertTrue(root.isRemoved() && follower.isRemoved(),"expiry_removes_both_entities");
                for(int i=0;i<2;i++) {
                    h.assertTrue(level.getBlockState(positions.get(i)).equals(states.get(i)),"Both states restored: "+block);
                    if(expected.get(i)!=null)h.assertTrue(expected.get(i).equals(level.getBlockEntity(positions.get(i)).saveWithoutMetadata(level.registryAccess())),"each_half_preserves_its_own_data");
                    level.removeBlockEntity(positions.get(i));level.setBlock(positions.get(i),Blocks.AIR.defaultBlockState(),18);
                }
                h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(base).inflate(4)).isEmpty(),"pair_never_drops_items");
            }
        }
        h.succeed();
    }
    private static List<BlockState> pairStates(Block block,Direction direction) {
        var state=block.defaultBlockState();
        if(block instanceof BedBlock) {
            state=state.setValue(BedBlock.FACING,direction);
            return List.of(state.setValue(BedBlock.PART,BedPart.FOOT),state.setValue(BedBlock.PART,BedPart.HEAD));
        }
        if(block instanceof ChestBlock) {
            state=state.setValue(ChestBlock.FACING,direction);
            return List.of(state.setValue(ChestBlock.TYPE,ChestType.LEFT),state.setValue(ChestBlock.TYPE,ChestType.RIGHT));
        }
        if(state.hasProperty(BlockStateProperties.HORIZONTAL_FACING))state=state.setValue(BlockStateProperties.HORIZONTAL_FACING,direction);
        return List.of(state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.LOWER),state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER));
    }
    @GameTest(template="empty")
    public static void pairedProtectionAndSpawnRollback(GameTestHelper h) {
        var level=h.getLevel();var player=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        var states=pairStates(Blocks.OAK_DOOR,Direction.NORTH);
        level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(pos,states.get(0),18);level.setBlock(pos.above(),states.get(1),18);
        Consumer<BlockEvent.BreakEvent> denyBreak=e -> {if(e.getPos().equals(pos.above()))e.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(denyBreak);
        try {h.assertTrue(TransfiguredBlocks.create(player,pos,1)==null,"protecting_second_half_rejects_whole_pair");}
        finally {NeoForge.EVENT_BUS.unregister(denyBreak);}
        Consumer<EntityJoinLevelEvent> denySpawn=e -> {if(e.getEntity().getPersistentData().contains("srps:transfigure_part"))e.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(denySpawn);
        try {h.assertTrue(TransfiguredBlocks.create(player,pos,1)==null,"rejected_follower_rolls_back_whole_operation");}
        finally {NeoForge.EVENT_BUS.unregister(denySpawn);}
        h.assertTrue(level.getBlockState(pos).equals(states.get(0)) && level.getBlockState(pos.above()).equals(states.get(1)),"failed_creation_leaves_both_halves_intact");
        var root=TransfiguredBlocks.create(player,pos,1);
        Consumer<BlockEvent.EntityPlaceEvent> denyPlace=e -> {if(e.getPlacedBlock().hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && e.getPlacedBlock().getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER)e.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(denyPlace);
        try {h.assertTrue(!TransfiguredBlocks.restore(player,root),"protecting_upper_placement_rejects_every_whole_pair_candidate");}
        finally {NeoForge.EVENT_BUS.unregister(denyPlace);}
        h.assertTrue(level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir(),"rejected_placement_leaves_no_partial_door");
        h.assertTrue(TransfiguredBlocks.restore(player,root),"pair_can_restore_after_protection_is_removed");root.discard();
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void upperDoorFallsAndRestoresAsWhole(GameTestHelper h) {
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(2,3,2));
        var states=pairStates(Blocks.OAK_DOOR,Direction.NORTH);
        level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(pos,states.get(0),18);level.setBlock(pos.above(),states.get(1),18);
        var root=TransfiguredBlocks.create(player(h),pos.above(),1);
        h.assertTrue(root!=null && root.blockPosition().equals(pos),"upper_half_trigger_anchors_physics_at_lower_half");
        h.runAtTickTime(22,() -> {
            h.assertTrue(root.isRemoved() && level.getBlockState(pos).equals(states.get(0)) && level.getBlockState(pos.above()).equals(states.get(1)),"gravity_and_expiry_preserve_the_whole_door");
            h.assertTrue(level.getEntitiesOfClass(TransfiguredBlockEntity.class,new AABB(pos).inflate(2)).isEmpty(),"no_follower_remains_after_expiry");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void wholeAssemblyCollidesAndPersistsAppearance(GameTestHelper h) {
        var level=h.getLevel();var player=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        for(var block:List.of(Blocks.OAK_DOOR,Blocks.RED_BED,Blocks.CHEST)) {
            var states=pairStates(block,Direction.NORTH);
            var offset=block instanceof BedBlock?Direction.NORTH.getNormal():block instanceof ChestBlock?ChestBlock.getConnectedDirection(states.getFirst()).getNormal():Direction.UP.getNormal();
            var other=pos.offset(offset);
            level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(pos,states.getFirst(),18);level.setBlock(other,states.getLast(),18);
            var root=(TransfiguredBlockEntity)TransfiguredBlocks.create(player,pos,5);
            h.assertTrue(root!=null && root.canBeCollidedWith(),"assembly_has_physical_collision");
            h.assertTrue(root.appearance().contains("state") && root.partnerState().equals(states.getLast()),"renderer_receives_the_second_block_state");
            var partnerBounds=states.getLast().getCollisionShape(level,other).bounds().move(other);
            h.assertTrue(root.getBoundingBox().minmax(partnerBounds).equals(root.getBoundingBox()),"collision_bounds_include_partner_half");
            var follower=level.getEntity(root.getPersistentData().getCompound("srps:transfigure").getCompound("pair").getUUID("entity"));
            h.assertTrue(follower instanceof TransfiguredBlockEntity part && part.follower() && !part.canBeCollidedWith(),"follower_neither_renders_nor_collides_separately");
            var saved=new CompoundTag();root.save(saved);
            var reloaded=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);reloaded.load(saved);
            h.assertTrue(root.appearance().equals(reloaded.appearance()) && root.getBoundingBox().equals(reloaded.getBoundingBox()),"save_load_retains_appearance_and_full_collision_bounds");
            root.setNoGravity(true);
            var obstacle=other.east(2);level.setBlock(obstacle,Blocks.STONE.defaultBlockState(),18);
            double before=root.getX();root.setDeltaMovement(4,0,0);
            root.tick();
            h.assertTrue(root.getX()>before && root.getBoundingBox().maxX<=obstacle.getX()+.00001,"obstacle_touching_only_partner_half_stops_entire_assembly");
            h.assertTrue(root.getBoundingBox().getYsize()==reloaded.getBoundingBox().getYsize(),"movement_preserves_combined_bounds");
            root.discard();follower.discard();level.setBlock(obstacle,Blocks.AIR.defaultBlockState(),18);
            level.setBlock(pos.below(),Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void nonSolidBlocksRestoreWithSupportAndFacing(GameTestHelper h) {
        var level=h.getLevel();var player=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        var states=new ArrayList<BlockState>();
        for(var block:List.of(Blocks.TORCH,Blocks.SHORT_GRASS,Blocks.FERN,Blocks.DANDELION,Blocks.RAIL,Blocks.GLASS))states.add(block.defaultBlockState());
        for(var direction:Direction.Plane.HORIZONTAL)states.add(Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,direction));
        for(var state:states) {
            level.setBlock(pos.below(),Blocks.GRASS_BLOCK.defaultBlockState(),3);
            if(state.is(Blocks.WALL_TORCH))level.setBlock(pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite()),Blocks.STONE.defaultBlockState(),3);
            level.setBlock(pos,state,3);
            h.assertTrue(level.getBlockState(pos).equals(state),"fixture_has_valid_support");
            var entity=TransfiguredBlocks.create(player,pos,.05);
            h.assertTrue(entity!=null && level.getBlockState(pos).isAir(),"Non-solid or transparent block transforms: "+state);
            var saved=new CompoundTag();entity.save(saved);entity.discard();
            var loaded=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);loaded.load(saved);
            loaded.tick();
            h.assertTrue(loaded.isRemoved() && level.getBlockState(pos).equals(state),"Expiry restores exact state and facing: "+state);
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
            if(state.is(Blocks.WALL_TORCH))level.setBlock(pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite()),Blocks.AIR.defaultBlockState(),3);
        }
        for(var block:List.of(Blocks.TORCH,Blocks.SHORT_GRASS,Blocks.WALL_TORCH)) {
            level.setBlock(pos.south(),Blocks.STONE.defaultBlockState(),3);
            level.setBlock(pos,block.defaultBlockState(),3);
            var entity=TransfiguredBlocks.create(player,pos,.05);
            h.assertTrue(entity!=null,"supported_block_transforms_before_moving");
            entity.setPos(pos.getX()+.5,pos.getY()+8,pos.getZ()+.5);
            h.assertTrue(!TransfiguredBlocks.restore(player,entity),"restoration_still_requires_ground_or_wall_support");
            entity.discard();level.setBlock(pos.south(),Blocks.AIR.defaultBlockState(),3);
        }
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(3)).isEmpty(),"transform_and_restore_never_drop_items");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void rejectsIllegalAndProtectedBlocksAndPersistsDuration(GameTestHelper h) {
        var player=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        for(var block:List.of(Blocks.AIR,Blocks.WATER,Blocks.LAVA,Blocks.BEDROCK,Blocks.BARRIER,Blocks.COMMAND_BLOCK,Blocks.OAK_DOOR)) {
            h.getLevel().setBlock(pos,block.defaultBlockState(),3);
            h.assertTrue(TransfiguredBlocks.create(player,pos,1)==null,"Reject illegal block "+block);
        }
        h.getLevel().setBlock(pos,Blocks.GOLD_BLOCK.defaultBlockState(),3);
        Consumer<BlockEvent.BreakEvent> deny=event -> {if(event.getPos().equals(pos))event.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(deny);
        try {h.assertTrue(TransfiguredBlocks.create(player,pos,1)==null && h.getLevel().getBlockState(pos).is(Blocks.GOLD_BLOCK),"break_protection_preserves_source");}
        finally {NeoForge.EVENT_BUS.unregister(deny);}
        var entity=TransfiguredBlocks.create(player,pos,2.5);
        var saved=new CompoundTag();entity.save(saved);entity.discard();
        var loaded=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),h.getLevel());loaded.load(saved);
        h.assertTrue(!saved.getBoolean("DropItem") && loaded.getPersistentData().getCompound("srps:transfigure").getLong("remaining")==50,"duration_and_no_drop_survive_save_load");
        Consumer<BlockEvent.EntityPlaceEvent> denyPlace=event -> {if(event.getEntity()==player)event.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(denyPlace);
        try {h.assertTrue(!TransfiguredBlocks.restore(player,loaded) && h.getLevel().getBlockState(pos).isAir(),"placement_protection_applies_to_every_retry");}
        finally {NeoForge.EVENT_BUS.unregister(denyPlace);loaded.discard();}
        h.succeed();
    }
}
