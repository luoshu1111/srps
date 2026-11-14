package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 验证幻化实体的到期还原、禁止掉落和世界操作保护。
@GameTestHolder("srps_transfigure")
@PrefixGameTestTemplate(false)
public final class TransfigureGameTests {
    private static ServerPlayer player(GameTestHelper h) {
        var player=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"TransfigureCheck"));
        player.setPos(h.absolutePos(new BlockPos(6,2,6)).getCenter());return player;
    }
    @GameTest(template="empty")
    public static void spatialCollisionsMatchVanillaDuringMovementAndSpawns(GameTestHelper h) {
        var level=h.getLevel();var origin=h.absolutePos(new BlockPos(1,1,1));
        var entities=new java.util.ArrayList<TransfiguredBlockEntity>();
        for(int i=0;i<64;i++) {
            var entity=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);
            entity.initialize(Blocks.STONE.defaultBlockState(),origin.offset(i%4,i/16,i/4%4));level.addFreshEntity(entity);entities.add(entity);
        }
        var source=entities.getFirst();var random=new java.util.Random(42);
        Runnable compare=() -> {
            for(int i=0;i<80;i++) {
                var box=source.getBoundingBox().move(random.nextDouble()*6-2,random.nextDouble()*6-2,random.nextDouble()*6-2).inflate(random.nextDouble()*2);
                var expected=level.getEntityCollisions(source,box).stream().map(net.minecraft.world.phys.shapes.VoxelShape::bounds).toList();
                var actual=net.luoshu.srps.neoforge.entity.misc.TransfiguredCollisionIndex.collisions(level,source,box).stream().map(net.minecraft.world.phys.shapes.VoxelShape::bounds).toList();
                h.assertTrue(expected.size()==actual.size() && new java.util.HashSet<>(expected).equals(new java.util.HashSet<>(actual)),"Spatial candidates must match vanilla exactly");
            }
        };
        compare.run();
        for(int i=1;i<entities.size();i+=2)entities.get(i).setPos(entities.get(i).position().add(2.2,.3,-1.1));
        var boat=net.minecraft.world.entity.EntityType.BOAT.create(level);boat.setPos(source.position().add(1,0,1));level.addFreshEntity(boat);
        compare.run();
        boat.setPos(source.position().add(-1,0,0));entities.getLast().discard();compare.run();
        for(var entity:entities)entity.discard();boat.discard();h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=80)
    public static void sixtyFourIndependentBlocksMoveAndExpire(GameTestHelper h) {
        var level=h.getLevel();var player=player(h);
        var entities=new java.util.ArrayList<TransfiguredBlockEntity>();
        for(int i=0;i<64;i++) {
            var pos=h.absolutePos(new BlockPos(1+i%4,1+i/16,1+i/4%4));
            level.setBlock(pos,Blocks.GOLD_BLOCK.defaultBlockState(),18);
            var entity=TransfiguredBlocks.create(player,pos,2);
            h.assertTrue(entity!=null && !net.minecraft.world.entity.item.FallingBlockEntity.class.isInstance(entity),"Custom entity replaces vanilla falling blocks");
            entity.setNoGravity(true);entity.setDeltaMovement(0,.01,0);entities.add(entity);
        }
        double before=entities.getLast().getY();
        h.runAtTickTime(10,() -> {
            h.assertTrue(entities.stream().allMatch(net.minecraft.world.entity.Entity::isAlive),"All 64 remain active");
            h.assertTrue(entities.getLast().getY()>before,"Custom entities retain movement: "+before+" -> "+entities.getLast().getY()+", velocity="+entities.getLast().getDeltaMovement()+", above="+level.getBlockState(entities.getLast().blockPosition().above()));
        });
        h.runAtTickTime(45,() -> {
            h.assertTrue(entities.stream().allMatch(net.minecraft.world.entity.Entity::isRemoved),"All 64 expire");
            for(var entity:entities)h.assertTrue(level.getBlockState(entity.blockPosition()).is(Blocks.GOLD_BLOCK),"Each entity restores its block");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(8)).isEmpty(),"Mass expiry has no item drops");
            h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void graphPassesEntityAndUsesOptionalSeconds(GameTestHelper h) {
        for(boolean explicit:List.of(false,true)) {
            var player=player(h);var path=SrpsPaths.TRAILBLAZE;
            PathRewards.unlock(player,path);PathData.setLevel(player,path,100);MainPathManager.select(player,path);
            var nodes=new java.util.ArrayList<PathAbilityDesign.Node>();
            if(explicit)nodes.add(new PathAbilityDesign.Node("seconds",SrpsAbilityNodes.CONSTANT,0,0,2));
            nodes.add(new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0));
            nodes.add(new PathAbilityDesign.Node("direction",SrpsAbilityNodes.DIRECTION,0,0,3));
            nodes.add(new PathAbilityDesign.Node("motion",SrpsAbilityNodes.MOTION,0,0));
            var edges=new java.util.ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
            var rules=new java.util.ArrayList<>(java.util.Collections.nCopies(5,PathAbilityRule.DEFAULT));
            rules.set(0,new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT,List.of()));
            PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),rules);
            var pos=h.absolutePos(new BlockPos(explicit?4:2,3,2));h.getLevel().setBlock(pos,Blocks.STONE.defaultBlockState(),3);
            PathAbilityExecution.triggerBlock(player,SrpsTriggers.BLOCK_INTERACT,pos);
            var entities=h.getLevel().getEntitiesOfClass(TransfiguredBlockEntity.class,new net.minecraft.world.phys.AABB(pos));
            h.assertTrue(entities.size()==1,"Graph creates one entity");
            var entity=entities.getFirst();
            h.assertTrue(entity.getPersistentData().getCompound("srps:transfigure").getLong("remaining")== (explicit?60:20),"Optional seconds default to one or use the supplied number");
            h.assertTrue(entity.getDeltaMovement().y>0,"Downstream motion receives the falling entity");entity.discard();
        }
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void lastsUntilExpiryAndRestoresWithoutItems(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(2,2,2));
        h.getLevel().setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        h.getLevel().setBlock(pos,Blocks.GOLD_BLOCK.defaultBlockState(),3);
        var entity=TransfiguredBlocks.create(player(h),pos,1);
        h.assertTrue(entity!=null && !entity.isAttackable() && h.getLevel().getBlockState(pos).isAir(),"Source becomes a non-dropping falling entity");
        h.runAtTickTime(10,() -> h.assertTrue(entity.isAlive() && h.getLevel().getBlockState(pos).isAir(),"Landing does not end the duration"));
        h.runAtTickTime(22,() -> {
            h.assertTrue(entity.isRemoved() && h.getLevel().getBlockState(pos).is(Blocks.GOLD_BLOCK),"Expiry restores the block");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,entity.getBoundingBox().inflate(3)).isEmpty(),"No item drops");h.succeed();
        });
    }
    @GameTest(template="empty")
    public static void retriesNearbyAndDisappearsWhenSealed(GameTestHelper h) {
        var player=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        h.getLevel().setBlock(pos,Blocks.GOLD_BLOCK.defaultBlockState(),3);
        var entity=TransfiguredBlocks.create(player,pos,1);
        h.assertTrue(entity!=null,"Valid block transforms");
        h.getLevel().setBlock(pos,Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(TransfiguredBlocks.restore(player,entity) && h.getLevel().getBlockState(pos.above()).is(Blocks.GOLD_BLOCK),"Occupied origin retries above without replacing stone");
        entity.discard();
        var source=pos.offset(3,0,0);h.getLevel().setBlock(source,Blocks.GOLD_BLOCK.defaultBlockState(),3);
        var trapped=TransfiguredBlocks.create(player,source,.05);
        for(var p:List.of(source,source.above(),source.below(),source.north(),source.south(),source.east(),source.west()))h.getLevel().setBlock(p,Blocks.STONE.defaultBlockState(),3);
        trapped.tick();
        h.assertTrue(trapped.isRemoved(),"Seven blocked positions end the entity");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,trapped.getBoundingBox().inflate(3)).isEmpty(),"Failed placement never drops items");h.succeed();
    }
    @GameTest(template="empty")
    public static void preservesBlockEntityDataAcrossSaveAndExpiry(GameTestHelper h) {
        var player=player(h);var level=h.getLevel();
        for(var block:List.of(Blocks.CHEST,Blocks.FURNACE,Blocks.SHULKER_BOX)) {
            var pos=h.absolutePos(new BlockPos(2,3,2));
            level.setBlock(pos,block.defaultBlockState(),3);
            var original=(net.minecraft.world.level.block.entity.BaseContainerBlockEntity)level.getBlockEntity(pos);
            original.setItem(0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,7));
            var named=original.saveWithoutMetadata(level.registryAccess());
            named.putString("CustomName","\"Saved container\"");
            original.loadWithComponents(named,level.registryAccess());
            original.getPersistentData().putString("srps:test","preserved");
            var expected=original.saveWithoutMetadata(level.registryAccess());
            var entity=TransfiguredBlocks.create(player,pos,.05);
            h.assertTrue(entity!=null && level.getBlockState(pos).isAir(),"Container transforms");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(2)).isEmpty(),"Removing container does not spill inventory");
            var saved=new CompoundTag();entity.save(saved);entity.discard();
            var loaded=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);loaded.load(saved);
            level.setBlock(pos,Blocks.STONE.defaultBlockState(),3);
            loaded.tick();
            var restored=level.getBlockEntity(pos.above());
            h.assertTrue(loaded.isRemoved() && restored!=null && restored.getBlockState().is(block),"Expiry restores container at nearby free position");
            h.assertTrue(expected.equals(restored.saveWithoutMetadata(level.registryAccess())),"Inventory, name and persistent data survive entity save/load and relocation");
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
                var expected=new java.util.ArrayList<CompoundTag>();
                for(int i=0;i<2;i++) {
                    var be=level.getBlockEntity(positions.get(i));
                    if(be!=null) {
                        be.getPersistentData().putInt("half",i);
                        if(be instanceof net.minecraft.world.Container container)container.setItem(0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,i+2));
                    }
                    expected.add(be==null?null:be.saveWithoutMetadata(level.registryAccess()));
                }
                var root=TransfiguredBlocks.create(player,positions.get(second?1:0),.1);
                h.assertTrue(root!=null,"Pair transforms from either half: "+block);
                for(var at:positions)h.assertTrue(level.getBlockState(at).isAir(),"Both halves removed without neighbour destruction");
                var follower=(TransfiguredBlockEntity)level.getEntity(root.getPersistentData().getCompound("srps:transfigure").getCompound("pair").getUUID("entity"));
                h.assertTrue(follower!=null,"Second half has a visible entity");
                var rootSave=new CompoundTag();root.save(rootSave);var partSave=new CompoundTag();follower.save(partSave);
                root.discard();follower.discard();
                root=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);root.load(rootSave);root.setNoGravity(true);
                follower=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);follower.load(partSave);
                level.addFreshEntity(root);level.addFreshEntity(follower);
                root.tick();
                follower.tick();
                var relative=BlockPos.of(root.getPersistentData().getCompound("srps:transfigure").getCompound("pair").getLong("offset"));
                h.assertTrue(follower.position().subtract(root.position()).distanceTo(net.minecraft.world.phys.Vec3.atLowerCornerOf(relative))<.001,"Pair keeps relative position");
                root.tick();
                h.assertTrue(root.isRemoved() && follower.isRemoved(),"Expiry removes both entities");
                for(int i=0;i<2;i++) {
                    h.assertTrue(level.getBlockState(positions.get(i)).equals(states.get(i)),"Both states restored: "+block);
                    if(expected.get(i)!=null)h.assertTrue(expected.get(i).equals(level.getBlockEntity(positions.get(i)).saveWithoutMetadata(level.registryAccess())),"Each half preserves its own data");
                    level.removeBlockEntity(positions.get(i));level.setBlock(positions.get(i),Blocks.AIR.defaultBlockState(),18);
                }
                h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(base).inflate(4)).isEmpty(),"Pair never drops items");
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
        try {h.assertTrue(TransfiguredBlocks.create(player,pos,1)==null,"Protecting second half rejects whole pair");}
        finally {NeoForge.EVENT_BUS.unregister(denyBreak);}
        Consumer<net.neoforged.neoforge.event.entity.EntityJoinLevelEvent> denySpawn=e -> {if(e.getEntity().getPersistentData().contains("srps:transfigure_part"))e.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(denySpawn);
        try {h.assertTrue(TransfiguredBlocks.create(player,pos,1)==null,"Rejected follower rolls back whole operation");}
        finally {NeoForge.EVENT_BUS.unregister(denySpawn);}
        h.assertTrue(level.getBlockState(pos).equals(states.get(0)) && level.getBlockState(pos.above()).equals(states.get(1)),"Failed creation leaves both halves intact");
        var root=TransfiguredBlocks.create(player,pos,1);
        Consumer<BlockEvent.EntityPlaceEvent> denyPlace=e -> {if(e.getPlacedBlock().hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && e.getPlacedBlock().getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER)e.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(denyPlace);
        try {h.assertTrue(!TransfiguredBlocks.restore(player,root),"Protecting upper placement rejects every whole-pair candidate");}
        finally {NeoForge.EVENT_BUS.unregister(denyPlace);}
        h.assertTrue(level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir(),"Rejected placement leaves no partial door");
        h.assertTrue(TransfiguredBlocks.restore(player,root),"Pair can restore after protection is removed");root.discard();
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=50)
    public static void upperDoorFallsAndRestoresAsWhole(GameTestHelper h) {
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(2,3,2));
        var states=pairStates(Blocks.OAK_DOOR,Direction.NORTH);
        level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(pos,states.get(0),18);level.setBlock(pos.above(),states.get(1),18);
        var root=TransfiguredBlocks.create(player(h),pos.above(),1);
        h.assertTrue(root!=null && root.blockPosition().equals(pos),"Upper-half trigger anchors physics at lower half");
        h.runAtTickTime(22,() -> {
            h.assertTrue(root.isRemoved() && level.getBlockState(pos).equals(states.get(0)) && level.getBlockState(pos.above()).equals(states.get(1)),"Gravity and expiry preserve the whole door");
            h.assertTrue(level.getEntitiesOfClass(TransfiguredBlockEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(2)).isEmpty(),"No follower remains after expiry");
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
            h.assertTrue(root!=null && root.canBeCollidedWith(),"Assembly has physical collision");
            h.assertTrue(root.appearance().contains("state") && root.partnerState().equals(states.getLast()),"Renderer receives the second block state");
            var partnerBounds=states.getLast().getCollisionShape(level,other).bounds().move(other);
            h.assertTrue(root.getBoundingBox().minmax(partnerBounds).equals(root.getBoundingBox()),"Collision bounds include partner half");
            var follower=level.getEntity(root.getPersistentData().getCompound("srps:transfigure").getCompound("pair").getUUID("entity"));
            h.assertTrue(follower instanceof TransfiguredBlockEntity part && part.follower() && !part.canBeCollidedWith(),"Follower neither renders nor collides separately");
            var saved=new CompoundTag();root.save(saved);
            var reloaded=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),level);reloaded.load(saved);
            h.assertTrue(root.appearance().equals(reloaded.appearance()) && root.getBoundingBox().equals(reloaded.getBoundingBox()),"Save/load retains appearance and full collision bounds");
            root.setNoGravity(true);
            var obstacle=other.east(2);level.setBlock(obstacle,Blocks.STONE.defaultBlockState(),18);
            double before=root.getX();root.setDeltaMovement(4,0,0);
            root.tick();
            h.assertTrue(root.getX()>before && root.getBoundingBox().maxX<=obstacle.getX()+.00001,"Obstacle touching only partner half stops entire assembly");
            h.assertTrue(root.getBoundingBox().getYsize()==reloaded.getBoundingBox().getYsize(),"Movement preserves combined bounds");
            root.discard();follower.discard();level.setBlock(obstacle,Blocks.AIR.defaultBlockState(),18);
            level.setBlock(pos.below(),Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void nonSolidBlocksRestoreWithSupportAndFacing(GameTestHelper h) {
        var level=h.getLevel();var player=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        var states=new java.util.ArrayList<BlockState>();
        for(var block:List.of(Blocks.TORCH,Blocks.SHORT_GRASS,Blocks.FERN,Blocks.DANDELION,Blocks.RAIL,Blocks.GLASS))states.add(block.defaultBlockState());
        for(var direction:Direction.Plane.HORIZONTAL)states.add(Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,direction));
        for(var state:states) {
            level.setBlock(pos.below(),Blocks.GRASS_BLOCK.defaultBlockState(),3);
            if(state.is(Blocks.WALL_TORCH))level.setBlock(pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite()),Blocks.STONE.defaultBlockState(),3);
            level.setBlock(pos,state,3);
            h.assertTrue(level.getBlockState(pos).equals(state),"Fixture has valid support");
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
            h.assertTrue(entity!=null,"Supported block transforms before moving");
            entity.setPos(pos.getX()+.5,pos.getY()+8,pos.getZ()+.5);
            h.assertTrue(!TransfiguredBlocks.restore(player,entity),"Restoration still requires ground or wall support");
            entity.discard();level.setBlock(pos.south(),Blocks.AIR.defaultBlockState(),3);
        }
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(3)).isEmpty(),"Transform and restore never drop items");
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
        try {h.assertTrue(TransfiguredBlocks.create(player,pos,1)==null && h.getLevel().getBlockState(pos).is(Blocks.GOLD_BLOCK),"Break protection preserves source");}
        finally {NeoForge.EVENT_BUS.unregister(deny);}
        var entity=TransfiguredBlocks.create(player,pos,2.5);
        var saved=new CompoundTag();entity.save(saved);entity.discard();
        var loaded=new TransfiguredBlockEntity(SrpsEntities.TRANSFIGURED_BLOCK.get(),h.getLevel());loaded.load(saved);
        h.assertTrue(!saved.getBoolean("DropItem") && loaded.getPersistentData().getCompound("srps:transfigure").getLong("remaining")==50,"Duration and no-drop survive save/load");
        Consumer<BlockEvent.EntityPlaceEvent> denyPlace=event -> {if(event.getEntity()==player)event.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(denyPlace);
        try {h.assertTrue(!TransfiguredBlocks.restore(player,loaded) && h.getLevel().getBlockState(pos).isAir(),"Placement protection applies to every retry");}
        finally {NeoForge.EVENT_BUS.unregister(denyPlace);loaded.discard();}
        h.succeed();
    }
}
