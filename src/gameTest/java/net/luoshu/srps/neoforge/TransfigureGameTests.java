package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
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
            var entities=h.getLevel().getEntitiesOfClass(FallingBlockEntity.class,new net.minecraft.world.phys.AABB(pos));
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
        h.assertTrue(entity!=null && !entity.dropItem && h.getLevel().getBlockState(pos).isAir(),"Source becomes a non-dropping falling entity");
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
        TransfiguredBlocks.tick(new EntityTickEvent.Pre(trapped));
        h.assertTrue(trapped.isRemoved(),"Seven blocked positions end the entity");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,trapped.getBoundingBox().inflate(3)).isEmpty(),"Failed placement never drops items");h.succeed();
    }
    @GameTest(template="empty")
    public static void rejectsIllegalAndProtectedBlocksAndPersistsDuration(GameTestHelper h) {
        var player=player(h);var pos=h.absolutePos(new BlockPos(2,3,2));
        for(var block:List.of(Blocks.AIR,Blocks.WATER,Blocks.BEDROCK,Blocks.BARRIER,Blocks.CHEST,Blocks.COMMAND_BLOCK,Blocks.OAK_DOOR)) {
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
        var loaded=new FallingBlockEntity(EntityType.FALLING_BLOCK,h.getLevel());loaded.load(saved);
        h.assertTrue(!loaded.dropItem && loaded.getPersistentData().getCompound("srps:transfigure").getLong("remaining")==50,"Duration and no-drop survive save/load");
        Consumer<BlockEvent.EntityPlaceEvent> denyPlace=event -> {if(event.getEntity()==player)event.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(denyPlace);
        try {h.assertTrue(!TransfiguredBlocks.restore(player,loaded) && h.getLevel().getBlockState(pos).isAir(),"Placement protection applies to every retry");}
        finally {NeoForge.EVENT_BUS.unregister(denyPlace);loaded.discard();}
        h.succeed();
    }
}
