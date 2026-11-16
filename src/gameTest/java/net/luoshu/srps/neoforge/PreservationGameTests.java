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
    @GameTest(template="empty",timeoutTicks=100)
    public static void realBlocksMiningExplosionAndExpiry(GameTestHelper h) {
        var level=h.getLevel();var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"AmberCheck"));
        var center=h.absolutePos(new BlockPos(6,12,6));player.setPos(center.getX()+.5,center.getY(),center.getZ()+.5);player.setNoGravity(true);level.addNewPlayer(player);
        PathRewards.unlock(player,SrpsPaths.PRESERVATION);PathData.setLevel(player,SrpsPaths.PRESERVATION,100);MainPathManager.select(player,SrpsPaths.PRESERVATION);
        var position=new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0);
        var shapeNode=new PathAbilityDesign.Node("shape",SrpsAbilityNodes.CRYSTAL_SHAPE,0,0);
        shapeNode=((net.luoshu.srps.neoforge.system.path.content.CrystalShapeNode)shapeNode.kind().definition()).configure(shapeNode,true);
        var create=new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(10);
        var graph=new PathAbilityDesign.Graph(List.of(position,shapeNode,create),List.of(new PathAbilityDesign.Edge("root.0","position"),new PathAbilityDesign.Edge("position","shape"),new PathAbilityDesign.Edge("shape","create")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,graph,rules);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var positions=new PathShapeParameter(PathShapeParameter.Form.SHELL,net.minecraft.core.Direction.NORTH).offsets(98).stream().map(offset -> center.offset(offset)).toList();
        h.assertTrue(positions.stream().allMatch(pos -> level.getBlockState(pos).is(SrpsBlocks.AMBER_CRYSTAL.get())),"graph_places_98_real_blocks");
        h.assertTrue(AmberCrystals.create(player,center.offset(0,0,6).getCenter(),new PathShapeParameter(PathShapeParameter.Form.WALL,net.minecraft.core.Direction.NORTH),1).isEmpty(),"shared_capacity");
        var state=level.getBlockState(positions.getFirst());h.assertTrue(state.getDestroySpeed(level,positions.getFirst())==1.5F,"finite_mining_hardness");
        h.assertTrue(!state.getCollisionShape(level,positions.getFirst()).isEmpty(),"full_block_collision");
        var origin=player.position();player.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(4,0,0));
        h.assertTrue(player.getX()-origin.x<1.3,"real_wall_blocks_movement");player.setPos(origin);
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
        var nodes=List.of(new PathAbilityDesign.Node("shape",SrpsAbilityNodes.CRYSTAL_SHAPE,0,0),
            new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(1),
            new PathAbilityDesign.Node("duration",SrpsAbilityNodes.CONSTANT,0,0,10),
            new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0));
        var graph=new PathAbilityDesign.Graph(nodes,List.of(new PathAbilityDesign.Edge("root.0","shape"),new PathAbilityDesign.Edge("shape","create"),new PathAbilityDesign.Edge("create","duration"),new PathAbilityDesign.Edge("duration","transfigure")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,graph,rules);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var transformed=level.getEntitiesOfClass(net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity.class,player.getBoundingBox().inflate(20),entity -> entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()));
        h.assertTrue(transformed.size()==10,"tier_one_full_batch_reaches_existing_transfigure");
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

}
