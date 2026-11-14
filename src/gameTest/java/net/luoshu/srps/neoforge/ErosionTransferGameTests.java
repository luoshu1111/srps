package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.abundance.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

// 验证真实接口分摊、非玩家阶段攻击、存档与死亡复活冷却。
@GameTestHolder("srps_erosion_transfer")
@PrefixGameTestTemplate(false)
public final class ErosionTransferGameTests {
    private static ServerPlayer player(GameTestHelper helper) {
        return player(helper,false);
    }
    private static ServerPlayer player(GameTestHelper helper,boolean real) {
        var profile=new GameProfile(UUID.randomUUID(),"TransferCheck");
        var player=real?new ServerPlayer(helper.getLevel().getServer(),helper.getLevel(),profile,net.minecraft.server.level.ClientInformation.createDefault()):new FakePlayer(helper.getLevel(),profile) {
            @Override public boolean hasDisconnected() {return false;}
        };
        if(real)player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(helper.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet,net.minecraft.network.PacketSendListener listener) {}
        };
        PathRewards.unlock(player,SrpsPaths.ABUNDANCE);PathData.setLevel(player,SrpsPaths.ABUNDANCE,100);
        AbundanceErosion.syncLevel(player);player.tickCount=1;
        var pos=helper.absolutePos(new BlockPos(2,2,2));player.setPos(pos.getX(),pos.getY(),pos.getZ());
        return player;
    }
    private static PathAbilityDesign.Node node(String id,PathAbilityDesign.Kind kind) {return new PathAbilityDesign.Node(id,kind,0,0);}
    private static PathAbilityDesign.Edge edge(String from,String to) {return new PathAbilityDesign.Edge(from,to);}
    private static void install(ServerPlayer player,List<PathAbilityDesign.Node> nodes,List<PathAbilityDesign.Edge> edges) {
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.ABUNDANCE,new PathAbilityDesign.Graph(nodes,edges),rules);
    }
    private static void near(GameTestHelper helper,double actual,double expected) {helper.assertTrue(Math.abs(actual-expected)<.0001,"Expected "+expected+", got "+actual);}
    @GameTest(template="empty",timeoutTicks=30) public static void rangeTargetsSurviveHealingAndRespectReplacement(GameTestHelper helper) {
        var player=player(helper);var first=helper.spawn(EntityType.COW,new BlockPos(3,2,2));var second=helper.spawn(EntityType.COW,new BlockPos(2,2,3));
        first.setNoAi(true);second.setNoAi(true);first.setHealth(2);
        install(player,List.of(node("range",RANGE),node("heal",HEAL),node("transfer",EROSION_TRANSFER)),
            List.of(edge("root.0","range"),edge("range","heal"),edge("heal","transfer")));
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,second,1);
        near(helper,first.getHealth(),3);near(helper,MobErosion.points(first),.15);near(helper,MobErosion.points(second),.15);
        near(helper,AbundanceErosion.snapshot(player).points(),202.7);
        var replaced=player(helper);first.setHealth(2);second.setHealth(second.getMaxHealth());
        install(replaced,List.of(node("range",RANGE),node("heal",HEAL),node("other",OTHER),node("transfer",EROSION_TRANSFER)),
            List.of(edge("root.0","range"),edge("range","heal"),edge("heal","other"),edge("other","transfer")));
        PathAbilityExecution.trigger(replaced,SrpsTriggers.HIT,second,1);
        near(helper,MobErosion.points(first),.15);near(helper,MobErosion.points(second),.55);
        near(helper,AbundanceErosion.snapshot(replaced).points(),203.6);helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void graphOutputAndDownstreamSettlement(GameTestHelper helper) {
        var player=player(helper);var cow=helper.spawn(EntityType.COW,new BlockPos(3,2,2));cow.setNoAi(true);cow.setHealth(2);
        install(player,List.of(node("other",OTHER),node("transfer",EROSION_TRANSFER),node("heal",HEAL)),
            List.of(edge("root.0","other"),edge("other","transfer"),edge("transfer","heal")));
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,cow,1);
        near(helper,cow.getHealth(),2.2);near(helper,MobErosion.points(cow),.3);near(helper,AbundanceErosion.snapshot(player).points(),202.7);
        helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=60) public static void delayedContinuationSharesSameInterface(GameTestHelper helper) {
        var player=player(helper);var cow=helper.spawn(EntityType.COW,new BlockPos(3,2,2));cow.setNoAi(true);cow.setHealth(2);
        install(player,List.of(node("other",OTHER),node("transfer",EROSION_TRANSFER),node("wait",WAIT_TRIGGER),node("heal",HEAL)),
            List.of(edge("root.0","other"),edge("other","transfer"),edge("transfer","wait"),edge("wait","heal")));
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,cow,1);
        near(helper,MobErosion.points(cow),.2);near(helper,AbundanceErosion.snapshot(player).points(),200);
        helper.runAfterDelay(21,() -> {
            PathAbilitySources.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
            near(helper,MobErosion.points(cow),.4);near(helper,AbundanceErosion.snapshot(player).points(),203.6);helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=30) public static void equalSharesCapNegativeAndRepeatedTransfers(GameTestHelper helper) {
        var player=player(helper);var first=helper.spawn(EntityType.COW,new BlockPos(2,2,3));var second=helper.spawn(EntityType.PIG,new BlockPos(3,2,3));
        var transfer=new ErosionTransfer(player);
        near(helper,transfer.add(List.of(first,first,second),.5,10),5);near(helper,MobErosion.points(first),2.5);near(helper,MobErosion.points(second),2.5);
        transfer.settle(20);near(helper,MobErosion.points(first),5);near(helper,MobErosion.points(second),5);near(helper,AbundanceErosion.snapshot(player).points(),210);
        var negative=new ErosionTransfer(player);near(helper,negative.add(List.of(first,second),-.4,10),-4);negative.settle(10);
        near(helper,AbundanceErosion.snapshot(player).points(),224);near(helper,MobErosion.points(first),5);
        var repeated=new ErosionTransfer(player);repeated.add(List.of(first),.5,10);repeated.add(List.of(first),.5,10);repeated.add(List.of(first),.5,10);repeated.settle(10);
        near(helper,MobErosion.points(first),13.75);near(helper,AbundanceErosion.snapshot(player).points(),225.25);
        MobErosion.add(first,100);MobErosion.add(second,94);
        var capped=new ErosionTransfer(player);near(helper,capped.add(List.of(first,second),.9,10),1);capped.settle(10);
        near(helper,MobErosion.points(first),100);near(helper,MobErosion.points(second),100);near(helper,AbundanceErosion.snapshot(player).points(),234.25);helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void overTransferDebitsExistingPointsOnce(GameTestHelper helper) {
        var player=player(helper);AbundanceErosion.add(player,30);
        var first=helper.spawn(EntityType.COW,new BlockPos(2,2,3));var second=helper.spawn(EntityType.PIG,new BlockPos(3,2,3));
        var transfer=new ErosionTransfer(player);near(helper,transfer.add(List.of(first,second),1.6,10),16);
        near(helper,AbundanceErosion.snapshot(player).points(),224);transfer.settle(20);
        near(helper,MobErosion.points(first),16);near(helper,MobErosion.points(second),16);near(helper,AbundanceErosion.snapshot(player).points(),218);
        var limited=player(helper);AbundanceErosion.add(limited,10);
        var earlier=new ErosionTransfer(limited);var later=new ErosionTransfer(limited);
        near(helper,earlier.add(List.of(first,second),1.6,10),16);near(helper,later.add(List.of(first,second),1.6,10),14);
        earlier.settle(10);later.settle(10);near(helper,AbundanceErosion.snapshot(limited).points(),200);
        near(helper,MobErosion.points(first),31);near(helper,MobErosion.points(second),31);
        var refund=player(helper);AbundanceErosion.add(refund,30);var mixed=new ErosionTransfer(refund);
        mixed.add(List.of(first),1.6,10);mixed.add(List.of(first),-.4,10);mixed.settle(10);
        near(helper,AbundanceErosion.snapshot(refund).points(),228);helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void fortyPointsPreventBreeding(GameTestHelper helper) {
        var first=helper.spawn(EntityType.COW,new BlockPos(2,2,2));var second=helper.spawn(EntityType.COW,new BlockPos(3,2,2));
        first.setNoAi(true);second.setNoAi(true);MobErosion.add(first,39.99);
        first.setInLove(null);second.setInLove(null);first.spawnChildFromBreeding(helper.getLevel(),second);
        var bounds=first.getBoundingBox().inflate(4);
        var children=helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class,bounds,net.minecraft.world.entity.animal.Cow::isBaby);
        near(helper,children.size(),1);near(helper,MobErosion.points(children.getFirst()),39.99/2);
        first.setAge(0);second.setAge(0);first.setInLove(null);MobErosion.add(first,.01);
        helper.assertTrue(first.getAge()>0 && !first.isInLove(),"crossing 40 immediately stops breeding");
        first.spawnChildFromBreeding(helper.getLevel(),second);second.spawnChildFromBreeding(helper.getLevel(),first);
        near(helper,helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class,bounds,net.minecraft.world.entity.animal.Cow::isBaby).size(),1);
        var villager=helper.spawn(EntityType.VILLAGER,new BlockPos(2,2,3));villager.setNoAi(true);MobErosion.add(villager,40);
        helper.assertTrue(villager.getAge()>0,"villager breeding is also blocked");
        var baby=helper.spawn(EntityType.PIG,new BlockPos(3,2,3));baby.setBaby(true);MobErosion.add(baby,40);
        helper.assertTrue(baby.isBaby(),"breeding restriction does not turn juveniles into adults");
        first.setAge(0);first.setInLove(null);villager.setAge(0);
        helper.runAfterDelay(2,() -> {
            helper.assertTrue(first.getAge()>0 && !first.isInLove() && villager.getAge()>0,"server ticks prevent renewed breeding");helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=30) public static void offspringInheritsAverageErosion(GameTestHelper helper) {
        var first=helper.spawn(EntityType.COW,new BlockPos(2,2,2));var second=helper.spawn(EntityType.COW,new BlockPos(3,2,2));
        first.setNoAi(true);second.setNoAi(true);MobErosion.replace(first,18.5);MobErosion.replace(second,31.25);
        first.setInLove(null);second.setInLove(null);first.spawnChildFromBreeding(helper.getLevel(),second);
        var children=helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class,first.getBoundingBox().inflate(4),net.minecraft.world.entity.animal.Cow::isBaby);
        near(helper,children.size(),1);var child=children.getFirst();double expected=(18.5+31.25)/2;
        near(helper,MobErosion.points(child),expected);near(helper,MobErosion.points(first),18.5);near(helper,MobErosion.points(second),31.25);
        near(helper,child.getAttribute(Attributes.MAX_HEALTH).getModifier(MobErosion.MODIFIER).amount(),AbundanceErosion.curve(expected).attackBonus());
        helper.assertTrue(ErosionParticles.interval(MobErosion.stage(child))==80 && ErosionParticles.count(MobErosion.stage(child))==4,"Inherited erosion drives the child's particle stage");
        var saved=new net.minecraft.nbt.CompoundTag();child.saveWithoutId(saved);var loaded=EntityType.COW.create(helper.getLevel());loaded.load(saved);MobErosion.refresh(loaded);
        near(helper,MobErosion.points(loaded),expected);near(helper,loaded.getMaxHealth(),child.getMaxHealth());
        var canceled=new net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent(first,second,loaded);canceled.setCanceled(true);
        MobErosion.replace(loaded,3);MobErosion.breed(canceled);near(helper,MobErosion.points(loaded),3);
        MobErosion.breed(new net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent(first,second,null));
        MobErosion.replace(first,0);MobErosion.replace(second,0);
        MobErosion.breed(new net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent(first,second,loaded));near(helper,MobErosion.points(loaded),0);
        helper.assertTrue(loaded.getAttribute(Attributes.MAX_HEALTH).getModifier(MobErosion.MODIFIER)==null,"Zero-erosion parents produce a child without erosion modifiers");
        helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void attributesSaveAndReviveCooldown(GameTestHelper helper) {
        var cow=helper.spawn(EntityType.COW,new BlockPos(2,2,2));cow.setNoAi(true);
        double health=cow.getMaxHealth(),speed=cow.getAttributeValue(Attributes.MOVEMENT_SPEED);
        MobErosion.add(cow,60);helper.assertTrue(cow.getMaxHealth()>health && cow.getAttributeValue(Attributes.MOVEMENT_SPEED)<speed,"erosion adds max health and slows mobs");
        MobErosion.add(cow,20);helper.assertTrue(cow.getAttributeValue(Attributes.MOVEMENT_SPEED)>speed,"80 points boosts speed");
        MobErosion.add(cow,500);near(helper,MobErosion.points(cow),100);
        cow.hurt(cow.damageSources().genericKill(),10000);helper.assertTrue(cow.isAlive(),"100 erosion revives lethal damage");near(helper,cow.getHealth(),cow.getMaxHealth()/2);
        var saved=new net.minecraft.nbt.CompoundTag();cow.saveWithoutId(saved);var loaded=EntityType.COW.create(helper.getLevel());loaded.load(saved);MobErosion.refresh(loaded);
        near(helper,MobErosion.points(loaded),100);near(helper,loaded.getMaxHealth(),cow.getMaxHealth());
        var death=new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(loaded,loaded.damageSources().genericKill());MobErosion.death(death);
        helper.assertTrue(!death.isCanceled(),"revive cooldown survives saving");
        loaded.getPersistentData().putLong("srps:mob_erosion_revive",helper.getLevel().getServer().overworld().getGameTime());
        var ready=new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(loaded,loaded.damageSources().genericKill());MobErosion.death(ready);
        helper.assertTrue(ready.isCanceled(),"revive becomes ready at the cooldown boundary");
        cow.invulnerableTime=0;cow.hurt(cow.damageSources().genericKill(),10000);helper.assertTrue(!cow.isAlive(),"second lethal hit during cooldown kills");helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void cappedTargetKeepsEqualShareAndRateSnapshot(GameTestHelper helper) {
        var player=player(helper);var first=helper.spawn(EntityType.COW,new BlockPos(2,2,3));var second=helper.spawn(EntityType.PIG,new BlockPos(3,2,3));
        MobErosion.add(first,99);AbundanceErosion.multiplier(player,2);
        var transfer=new ErosionTransfer(player);near(helper,transfer.add(List.of(first,second),.5,10),6);
        AbundanceErosion.multiplier(player,0);transfer.settle(20);
        near(helper,MobErosion.points(first),100);near(helper,MobErosion.points(second),10);
        near(helper,AbundanceErosion.snapshot(player).points(),229);near(helper,AbundanceErosion.snapshot(player).multiplier(),0);
        var receiver=player(helper);AbundanceErosion.multiplier(receiver,10);AbundanceErosion.receive(receiver,3);
        near(helper,AbundanceErosion.snapshot(receiver).points(),203);near(helper,AbundanceErosion.snapshot(receiver).multiplier(),10);
        helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=30) public static void erosionTargetHierarchy(GameTestHelper helper) {
        var cow=helper.spawn(EntityType.COW,new BlockPos(2,2,2));cow.setNoAi(true);
        var peer=helper.spawn(EntityType.COW,new BlockPos(3,2,2));peer.setNoAi(true);
        var pig=helper.spawn(EntityType.PIG,new BlockPos(2,2,3));pig.setNoAi(true);
        var player=player(helper);var other=player(helper);
        MobErosion.replace(cow,80);MobErosion.replace(peer,99);MobErosion.replace(pig,99);
        helper.assertTrue(!MobErosion.canAttack(cow,peer),"Same-stage same-type mobs are excluded even with different point totals");
        helper.assertTrue(MobErosion.canAttack(cow,pig),"Same-stage different types remain valid targets");
        MobErosion.replace(peer,79);helper.assertTrue(MobErosion.canAttack(cow,peer),"Lower-stage members of the same type remain valid targets");
        MobErosion.replace(pig,100);helper.assertTrue(!MobErosion.canAttack(cow,pig),"Higher-stage different types are excluded");
        AbundanceErosion.replace(player,1000,800);AbundanceErosion.replace(other,1000,800);
        helper.assertTrue(!MobErosion.canAttack(cow,player),"Mobs still respect a player's higher erosion stage");
        helper.assertTrue(MobErosion.canAttack(player,other),"Players may attack other players at the same erosion stage");
        helper.assertTrue(MobErosion.canAttack(player,pig),"Terminal player and full-erosion mob share a stage but have different types");
        AbundanceErosion.replace(other,650,800);
        helper.assertTrue(MobErosion.canAttack(player,other) && MobErosion.canAttack(other,player),"Player attacks ignore erosion stage in either direction");
        cow.setTarget(player);helper.assertTrue(cow.getTarget()==null,"Native target assignment cannot bypass higher-stage protection");
        MobErosion.replace(peer,80);cow.setTarget(peer);helper.assertTrue(cow.getTarget()==null,"Native target assignment cannot bypass same-type protection");
        cow.setTarget(pig);MobErosion.replace(pig,79);cow.setTarget(pig);
        helper.assertTrue(cow.getTarget()==pig,"Native target assignment still accepts lower stages");
        MobErosion.replace(pig,100);MobErosion.tick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(cow));
        helper.assertTrue(cow.getTarget()==null,"A target gaining a higher stage is released immediately");
        helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=80) public static void erodedMobFleesHigherStage(GameTestHelper helper) {
        for(int x=-16;x<=20;x++)for(int z=-16;z<=20;z++)helper.setBlock(new BlockPos(x,31,z),net.minecraft.world.level.block.Blocks.STONE);
        var cow=helper.spawn(EntityType.COW,new BlockPos(3,32,3));MobErosion.replace(cow,80);
        var stronger=helper.spawn(EntityType.PIG,new BlockPos(5,32,3));stronger.setNoAi(true);MobErosion.replace(stronger,100);
        double distance=cow.distanceToSqr(stronger);float health=stronger.getHealth();
        helper.runAfterDelay(40,() -> {
            helper.assertTrue(cow.distanceToSqr(stronger)>distance+4,"Eroded mob navigates away from a higher-stage entity: distance="+cow.distanceToSqr(stronger)+", cow="+cow.position()+", threat="+stronger.position()+", path="+cow.getNavigation().getPath());
            near(helper,stronger.getHealth(),health);helper.assertTrue(cow.getTarget()==null,"Avoidance takes priority over attacking");
            cow.discard();stronger.discard();helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=60) public static void neutralMobBecomesHostile(GameTestHelper helper) {
        for(int x=0;x<5;x++)for(int z=0;z<5;z++)helper.setBlock(new BlockPos(x,1,z),net.minecraft.world.level.block.Blocks.STONE);
        var player=player(helper,true);player.setPos(player.getX()+.5,player.getY(),player.getZ()+.5);
        for(int tick=0;tick<65;tick++)player.tick();helper.getLevel().addNewPlayer(player);
        var wolf=helper.spawn(EntityType.WOLF,new BlockPos(3,2,2));double attack=wolf.getAttributeValue(Attributes.ATTACK_DAMAGE);
        MobErosion.add(wolf,40);helper.assertTrue(wolf.getAttributeValue(Attributes.ATTACK_DAMAGE)>attack,"erosion increases native attack attribute");
        helper.runAfterDelay(20,() -> {
            helper.assertTrue(player.getHealth()<player.getMaxHealth(),"40-point neutral mob attacks player without provocation: target="+wolf.getTarget()+", distance="+wolf.distanceTo(player));
            player.discard();helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=80) public static void passiveBecomesNeutralThenIndiscriminate(GameTestHelper helper) {
        for(int x=0;x<5;x++)for(int z=0;z<5;z++)helper.setBlock(new BlockPos(x,1,z),net.minecraft.world.level.block.Blocks.STONE);
        var cow=helper.spawn(EntityType.COW,new BlockPos(2,2,2));var pig=helper.spawn(EntityType.PIG,new BlockPos(3,2,2));pig.setNoAi(true);
        MobErosion.add(cow,20);float before=pig.getHealth();
        helper.runAfterDelay(10,() -> {
            near(helper,pig.getHealth(),before);cow.setLastHurtByMob(pig);
        });
        helper.runAfterDelay(25,() -> {
            helper.assertTrue(pig.getHealth()<before,"20-point passive mob retaliates: distance="+cow.distanceTo(pig)+", target="+cow.getTarget()+", attacker="+cow.getLastHurtByMob()+", noAi="+cow.isNoAi());cow.setLastHurtByMob(null);MobErosion.add(cow,60);
            var second=helper.spawn(EntityType.COW,new BlockPos(2,2,3));second.setNoAi(true);pig.discard();
            helper.runAfterDelay(25,() -> {helper.assertTrue(second.getHealth()<second.getMaxHealth(),"80-point mob attacks its own species without provocation");helper.succeed();});
        });
    }
}
