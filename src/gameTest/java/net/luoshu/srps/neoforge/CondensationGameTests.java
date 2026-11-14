package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.entity.monster.CondensedZombie;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.abundance.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 验证凝结的真实执行、出土锁定、协战反攻、落点与存档。
@GameTestHolder("srps_condensation")
@PrefixGameTestTemplate(false)
public final class CondensationGameTests {
    @GameTest(template="empty",timeoutTicks=30) public static void playerSkinSurvivesReload(GameTestHelper helper) {
        var owner=player(helper,true);
        var texture=new com.mojang.authlib.properties.Property("textures","test-skin","test-signature");
        owner.getGameProfile().getProperties().put("textures",texture);
        var summon=(CondensedZombie)CondensedZombie.summon(owner,1).getFirst();
        helper.assertTrue(summon.skinProfile().getId().equals(owner.getUUID()),"summon copies player skin identity");
        var remnant=SrpsEntities.CONDENSED_ZOMBIE.get().create(helper.getLevel());
        remnant.getPersistentData().putBoolean("srps:erosion_remnant",true);
        helper.assertTrue(remnant.getType()==summon.getType(),"summon and death remnant share one entity type");
        for(var entity:List.of(summon,remnant)) {
            entity.skinProfile(owner.getGameProfile());
            var saved=new CompoundTag();entity.save(saved);
            var loaded=(net.luoshu.srps.neoforge.entity.monster.CondensedZombie)EntityType.loadEntityRecursive(saved,helper.getLevel(),mob -> mob);
            helper.assertTrue(loaded!=null && loaded.getType()==entity.getType(),"custom entity type survives reload");
            helper.assertTrue(loaded.skinProfile().getId().equals(owner.getUUID()),"skin identity survives reload");
            helper.assertTrue(loaded.skinProfile().getProperties().get("textures").contains(texture),"signed skin texture survives reload");
            helper.assertTrue(loaded.isRemnant()==entity.isRemnant(),"origin state survives reload");
            if(loaded.isRemnant()) {
                saved.putLong("ExpiresAt",0);loaded.load(saved);loaded.tick();
                helper.assertTrue(!loaded.isRemoved(),"death remnant does not use summon expiration");
                helper.assertTrue(MobErosion.canAttack(loaded,owner),"death remnant does not require a living summoner to select targets");
            }
            loaded.discard();entity.discard();
        }
        owner.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void stageCooldownBlocksRepeatedSummons(GameTestHelper helper) {
        var owner=player(helper,true);PathRewards.unlock(owner,SrpsPaths.ABUNDANCE);PathData.setLevel(owner,SrpsPaths.ABUNDANCE,100);
        AbundanceErosion.multiplier(owner,0);
        double[] points={200,349.99,350,649.99,650,999.99,1000};int[] durations={1200,1200,600,600,300,300,200};
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        for(int i=0;i<points.length;i++) {
            AbundanceErosion.replace(owner,points[i],0);
            var summon=new PathAbilityDesign.Node("cooldown"+i,SrpsAbilityNodes.CONDENSATION,0,0);
            PathAbilityCircuits.applyPreset(owner,SrpsPaths.ABUNDANCE,new PathAbilityDesign.Graph(List.of(summon),List.of(new PathAbilityDesign.Edge("root.0",summon.id()))),rules);
            PathAbilityExecution.trigger(owner,SrpsTriggers.HIT,null,1);
            var state=owner.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(owner);
            helper.assertTrue(!state.ready(summon.id(),now+durations[i]-1) && state.ready(summon.id(),now+durations[i]),"cooldown matches player stage at "+points[i]);
            state.clear();PathAbilityExecution.trigger(owner,SrpsTriggers.HIT,null,1);
            var summons=helper.getLevel().getEntitiesOfClass(CondensedZombie.class,owner.getBoundingBox().inflate(8),mob -> owner.getUUID().equals(mob.ownerId()));
            helper.assertTrue(summons.size()==1,"repeated activation cannot bypass summon cooldown");summons.forEach(CondensedZombie::discard);
        }
        owner.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void currentErosionProvidesTenPercent(GameTestHelper helper) {
        var owner=player(helper,true);PathRewards.unlock(owner,SrpsPaths.ABUNDANCE);PathData.setLevel(owner,SrpsPaths.ABUNDANCE,100);
        AbundanceErosion.replace(owner,380,0);AbundanceErosion.multiplier(owner,0);
        var target=helper.spawn(EntityType.COW,new BlockPos(3,32,2));target.setNoAi(true);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);target.setHealth(200);
        var read=new PathAbilityDesign.Node("read_erosion",SrpsAbilityNodes.CURRENT_EROSION,0,0);
        var harm=new PathAbilityDesign.Node("harm",SrpsAbilityNodes.HARM,0,0);
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(owner,SrpsPaths.ABUNDANCE,new PathAbilityDesign.Graph(List.of(read,harm),
            List.of(new PathAbilityDesign.Edge("root.0",read.id()),new PathAbilityDesign.Edge(read.id(),harm.id()))),rules);
        PathAbilityExecution.trigger(owner,SrpsTriggers.HIT,target,1);
        helper.assertTrue(Math.abs(target.getHealth()-162)<.001,"380 current erosion supplies 38 to downstream damage even after short effects expire");
        helper.assertTrue(AbundanceErosion.snapshot(owner).points()==380,"reading erosion does not withdraw it");
        target.discard();owner.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void expirationReturnsOnlyExcessOnce(GameTestHelper helper) {
        var owner=player(helper,true);PathRewards.unlock(owner,SrpsPaths.ABUNDANCE);PathData.setLevel(owner,SrpsPaths.ABUNDANCE,100);
        AbundanceErosion.replace(owner,200,0);AbundanceErosion.multiplier(owner,10);
        double expected=200;long now=PathRewards.time(owner);
        for(double points:new double[]{0,50,73.5,100}) {
            var zombie=(CondensedZombie)CondensedZombie.summon(owner,1).getFirst();MobErosion.replace(zombie,points);
            var saved=new CompoundTag();zombie.saveWithoutId(saved);
            helper.assertTrue(saved.getLong("ExpiresAt")==now+1200,"lifetime is sixty seconds from creation");
            zombie.load(saved);var restored=new CompoundTag();zombie.saveWithoutId(restored);
            helper.assertTrue(restored.getLong("ExpiresAt")==saved.getLong("ExpiresAt"),"loading preserves the original expiry");
            saved.putLong("ExpiresAt",now+1);zombie.load(saved);zombie.tick();
            helper.assertTrue(!zombie.isRemoved(),"summon survives until its deadline");
            saved.putLong("ExpiresAt",now);zombie.load(saved);zombie.tick();
            helper.assertTrue(zombie.isRemoved(),"expired summon disappears even at terminal erosion");
            AbundanceErosion.collectSummonReturns(owner);expected+=Math.max(0,points-50);
            helper.assertTrue(Math.abs(AbundanceErosion.snapshot(owner).points()-expected)<.001,"only excess erosion returns without applying player's multiplier");
            zombie.tick();AbundanceErosion.collectSummonReturns(owner);
            helper.assertTrue(Math.abs(AbundanceErosion.snapshot(owner).points()-expected)<.001,"expired summon cannot return erosion twice");
        }
        var offlineId=UUID.randomUUID();var zombie=(CondensedZombie)CondensedZombie.summon(owner,1).getFirst();MobErosion.replace(zombie,75);
        var saved=new CompoundTag();zombie.saveWithoutId(saved);saved.putUUID("Summoner",offlineId);saved.putLong("ExpiresAt",now);zombie.load(saved);zombie.tick();
        var world=helper.getLevel().getServer().overworld();
        helper.assertTrue(world.getData(SrpsPathData.SUMMON_EROSION_RETURNS).get(offlineId.toString())==25,"offline owner's return stays in world data");
        var returning=new net.neoforged.neoforge.common.util.FakePlayer(helper.getLevel(),new GameProfile(offlineId,"ReturnCheck"));
        AbundanceErosion.collectSummonReturns(returning);AbundanceErosion.collectSummonReturns(returning);
        helper.assertTrue(AbundanceErosion.snapshot(returning).points()==25 && !world.getData(SrpsPathData.SUMMON_EROSION_RETURNS).containsKey(offlineId.toString()),"return is collected once when the owner is available");
        owner.discard();helper.succeed();
    }
    private static ServerPlayer player(GameTestHelper helper,boolean floor) {
        if(floor)for(int x=0;x<5;x++)for(int z=0;z<5;z++)helper.setBlock(new BlockPos(x,31,z),Blocks.STONE);
        var profile=new GameProfile(UUID.randomUUID(),"CondenseCheck");
        var player=new ServerPlayer(helper.getLevel().getServer(),helper.getLevel(),profile,net.minecraft.server.level.ClientInformation.createDefault());
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(helper.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet,net.minecraft.network.PacketSendListener listener) {}
        };
        var pos=helper.absolutePos(new BlockPos(2,32,2));player.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        for(int tick=0;tick<65;tick++)player.tick();
        helper.getLevel().addNewPlayer(player);
        return player;
    }
    @GameTest(template="empty",timeoutTicks=30) public static void tiersExecuteAndTransferToSummons(GameTestHelper helper) {
        var owner=player(helper,true);PathRewards.unlock(owner,SrpsPaths.ABUNDANCE);PathData.setLevel(owner,SrpsPaths.ABUNDANCE,100);
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        var transfer=new PathAbilityDesign.Node("transfer",SrpsAbilityNodes.EROSION_TRANSFER,0,0).withActionTier(7);
        for(int tier=1;tier<=5;tier++) {
            var summon=new PathAbilityDesign.Node("summon"+tier,SrpsAbilityNodes.CONDENSATION,0,0).withActionTier(tier);
            PathAbilityCircuits.applyPreset(owner,SrpsPaths.ABUNDANCE,new PathAbilityDesign.Graph(List.of(summon,transfer),
                List.of(new PathAbilityDesign.Edge("root.0",summon.id()),new PathAbilityDesign.Edge(summon.id(),"transfer"))),rules);
            owner.getData(SrpsPathData.CIRCUIT_STATE).clear();
            PathAbilityExecution.trigger(owner,SrpsTriggers.HIT,null,1);
            var summons=helper.getLevel().getEntitiesOfClass(CondensedZombie.class,owner.getBoundingBox().inflate(8),mob -> owner.getUUID().equals(mob.ownerId()));
            helper.assertTrue(summons.size()==tier,"tier "+tier+" creates exactly "+tier+" summons, got "+summons.size());
            for(var mob:summons) {
                helper.assertTrue(MobErosion.points(mob)>50,"downstream transfer receives the new summons");
                helper.assertTrue(mob.emergingTicks()==40 && mob.isNoAi(),"summons begin underground without AI");mob.discard();
            }
        }
        owner.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=160) public static void emergenceAssistAndBetrayal(GameTestHelper helper) {
        var owner=player(helper,true);var zombie=(CondensedZombie)CondensedZombie.summon(owner,1).getFirst();
        var target=helper.spawn(EntityType.COW,new BlockPos(3,32,2));target.setNoAi(true);target.setHealth(target.getMaxHealth());
        owner.setLastHurtMob(target);
        helper.assertTrue(MobErosion.points(zombie)==50 && MobErosion.stage(zombie)==2,"starts at moderate erosion");
        helper.runAfterDelay(20,() -> {
            helper.assertTrue(zombie.emergingTicks()>0 && zombie.getTarget()==null,"cannot select targets while rising");
            helper.assertTrue(target.getHealth()==target.getMaxHealth(),"emergence cannot damage the target");
        });
        helper.runAfterDelay(55,() -> owner.setLastHurtMob(null));
        helper.runAfterDelay(65,() -> {
            helper.assertTrue(zombie.emergingTicks()==0 && !zombie.isNoAi(),"emergence completes");
            helper.assertTrue(target.getHealth()<target.getMaxHealth(),"summon actually attacks owner's target");
            helper.assertTrue(zombie.getTarget()==target,"summon keeps fighting after owner's short attack memory expires");
            MobErosion.replace(zombie,99.99);
            helper.assertTrue(!zombie.acceptsTarget(owner),"even severe erosion remains loyal");
            helper.assertTrue(zombie.goalSelector.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal().getClass().getName().contains("Eroded")),"ordinary erosion AI never takes over");
            target.discard();AbundanceErosion.replace(owner,1000,800);MobErosion.replace(zombie,100);
            zombie.moveTo(owner.getX()+1,owner.getY(),owner.getZ(),0,0);
            helper.assertTrue(zombie.acceptsTarget(owner) && MobErosion.canAttack(zombie,owner),"terminal summon attacks even a terminal owner");
        });
        helper.runAfterDelay(90,() -> {
            helper.assertTrue(zombie.getTarget()==owner && owner.getHealth()<owner.getMaxHealth(),"terminal summon actually damages its owner");
            zombie.discard();owner.discard();helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=30) public static void optionalPositionFeedsSummonOutput(GameTestHelper helper) {
        var owner=player(helper,true);PathRewards.unlock(owner,SrpsPaths.ABUNDANCE);PathData.setLevel(owner,SrpsPaths.ABUNDANCE,100);
        for(int x=0;x<5;x++)for(int z=0;z<5;z++)helper.setBlock(new BlockPos(x,63,z),Blocks.STONE);
        var target=helper.spawn(EntityType.COW,new BlockPos(2,64,2));target.setNoAi(true);
        var other=new PathAbilityDesign.Node("other",SrpsAbilityNodes.OTHER,0,0);
        var position=new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0);
        var summon=new PathAbilityDesign.Node("summon",SrpsAbilityNodes.CONDENSATION,0,0).withActionTier(2);
        var transfer=new PathAbilityDesign.Node("transfer",SrpsAbilityNodes.EROSION_TRANSFER,0,0).withActionTier(7);
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(owner,SrpsPaths.ABUNDANCE,new PathAbilityDesign.Graph(List.of(other,position,summon,transfer),
            List.of(new PathAbilityDesign.Edge("root.0","other"),new PathAbilityDesign.Edge("other","position"),
                new PathAbilityDesign.Edge("position","summon"),new PathAbilityDesign.Edge("summon","transfer"))),rules);
        PathAbilityExecution.trigger(owner,SrpsTriggers.HIT,target,1);
        var bounds=target.getBoundingBox().inflate(8);
        var summons=helper.getLevel().getEntitiesOfClass(CondensedZombie.class,bounds,mob -> owner.getUUID().equals(mob.ownerId()));
        helper.assertTrue(summons.size()==2,"upstream position creates summons near the remote target");
        for(var mob:summons) {
            helper.assertTrue(mob.distanceToSqr(owner)>400 && MobErosion.points(mob)>50,"remote summons remain the owner's entities and feed downstream transfer");
            mob.discard();
        }
        helper.assertTrue(MobErosion.points(target)==0,"summon output replaces upstream target entities");
        rules.set(0,new PathAbilityRule(SrpsTriggers.BLOCK_PLACE,List.of()));
        summon=summon.relocated("block_summon",0,0);
        PathAbilityCircuits.applyPreset(owner,SrpsPaths.ABUNDANCE,new PathAbilityDesign.Graph(List.of(summon),List.of(new PathAbilityDesign.Edge("root.0",summon.id()))),rules);
        PathAbilityExecution.triggerBlock(owner,SrpsTriggers.BLOCK_PLACE,helper.absolutePos(new BlockPos(2,64,2)));
        summons=helper.getLevel().getEntitiesOfClass(CondensedZombie.class,bounds,mob -> owner.getUUID().equals(mob.ownerId()));
        helper.assertTrue(summons.size()==2,"trigger position also supplies the summon center");
        summons.forEach(CondensedZombie::discard);
        summon=summon.relocated("invalid_summon",0,0);
        PathAbilityCircuits.applyPreset(owner,SrpsPaths.ABUNDANCE,new PathAbilityDesign.Graph(List.of(summon),List.of(new PathAbilityDesign.Edge("root.0",summon.id()))),rules);
        PathAbilityExecution.triggerBlock(owner,SrpsTriggers.BLOCK_PLACE,helper.absolutePos(new BlockPos(2,100,2)));
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(CondensedZombie.class,owner.getBoundingBox().inflate(80),mob -> owner.getUUID().equals(mob.ownerId())).isEmpty(),
            "an unusable explicit position never falls back to the owner's ground");
        helper.assertTrue(owner.getData(SrpsPathData.CIRCUIT_STATE).ready(summon.id(),PathRewards.time(owner)),"failed summon does not start cooldown");
        target.discard();owner.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void persistenceAndTargetProtection(GameTestHelper helper) {
        var owner=player(helper,true);var first=(CondensedZombie)CondensedZombie.summon(owner,2).getFirst();
        var peer=helper.getLevel().getEntitiesOfClass(CondensedZombie.class,owner.getBoundingBox().inflate(8),mob -> mob!=first && owner.getUUID().equals(mob.ownerId())).getFirst();
        helper.assertTrue(!first.acceptsTarget(owner) && !first.acceptsTarget(peer),"loyal summons protect owner and siblings");
        var pet=helper.spawn(EntityType.WOLF,new BlockPos(1,32,1));pet.tame(owner);
        helper.assertTrue(!first.acceptsTarget(pet),"summons respect owner's tame animals");
        MobErosion.replace(first,100);var saved=new CompoundTag();first.saveWithoutId(saved);
        var loaded=SrpsEntities.CONDENSED_ZOMBIE.get().create(helper.getLevel());loaded.load(saved);MobErosion.refresh(loaded);
        helper.assertTrue(owner.getUUID().equals(loaded.ownerId()) && loaded.owner()==owner,"owner survives saving");
        helper.assertTrue(loaded.emergingTicks()==40 && loaded.isNoAi() && loaded.rebellious(),"emergence and terminal erosion survive saving");
        helper.assertTrue(loaded.acceptsTarget(owner) && !loaded.acceptsTarget(pet),"restored betrayal targets only summoner");
        MobErosion.replace(loaded,99.99);helper.assertTrue(!loaded.acceptsTarget(owner),"lowered erosion restores loyalty");
        first.discard();peer.discard();pet.discard();owner.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void rejectsMissingOrBlockedGround(GameTestHelper helper) {
        var owner=player(helper,false);
        owner.setPos(owner.getX(),owner.getY()+48,owner.getZ());
        helper.assertTrue(CondensedZombie.summon(owner,5).isEmpty(),"no summons appear in midair");
        for(int x=-4;x<=8;x++)for(int z=-4;z<=8;z++)for(int y=76;y<=83;y++)helper.setBlock(new BlockPos(x,y,z),Blocks.STONE);
        helper.assertTrue(CondensedZombie.summon(owner,5).isEmpty(),"no summons appear inside solid blocks");
        owner.discard();helper.succeed();
    }
}
