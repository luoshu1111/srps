package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.network.ErosionDarknessSync;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.abundance.*;
import net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

// 实际执行三十费用内双分支路线，验证侵蚀结算、血量钩子和属性共存。
@GameTestHolder("srps_erosion")
@PrefixGameTestTemplate(false)
public final class ErosionGameTests {
    @GameTest(template="empty",timeoutTicks=20) public static void mobRevivalDoesNotFertilize(GameTestHelper helper) {
        var crop=new net.minecraft.core.BlockPos(2,2,2);
        helper.setBlock(crop.below(),net.minecraft.world.level.block.Blocks.FARMLAND);
        helper.setBlock(crop,net.minecraft.world.level.block.Blocks.WHEAT);
        var mob=helper.spawn(EntityType.COW,2,2,2);mob.setNoAi(true);
        MobErosion.replace(mob,100);mob.setHealth(0);
        var revived=new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(mob,mob.damageSources().genericKill());
        MobErosion.death(revived);
        net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks.tick(null);
        helper.assertTrue(revived.isCanceled() && mob.isAlive(),"Full erosion revives the first lethal hit");
        helper.assertTrue(helper.getBlockState(crop).getValue(net.minecraft.world.level.block.CropBlock.AGE)==0,"Revival does not apply bone meal");
        mob.setHealth(0);
        var death=new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(mob,mob.damageSources().genericKill());
        MobErosion.death(death);
        net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks.tick(null);
        int age=helper.getBlockState(crop).getValue(net.minecraft.world.level.block.CropBlock.AGE);
        helper.assertTrue(!death.isCanceled() && age>=2 && age<=5,"Death during revival cooldown applies one bone meal");
        net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks.tick(null);
        helper.assertTrue(helper.getBlockState(crop).getValue(net.minecraft.world.level.block.CropBlock.AGE)==age,"Bone meal does not repeat");
        mob.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=20) public static void remnantDeathFertilizesOnce(GameTestHelper helper) {
        var center=new net.minecraft.core.BlockPos(2,2,2);
        var edge=center.offset(3,0,0);var outside=center.offset(3,0,1);
        for(var pos:List.of(center,edge,outside)) {
            helper.setBlock(pos.below(),net.minecraft.world.level.block.Blocks.FARMLAND);
            helper.setBlock(pos,net.minecraft.world.level.block.Blocks.WHEAT);
        }
        var zombie=helper.spawn(EntityType.ZOMBIE,2,2,2);zombie.setNoAi(true);
        zombie.getPersistentData().putBoolean("srps:erosion_remnant",true);
        zombie.setHealth(0);
        var canceled=new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(zombie,zombie.damageSources().genericKill());
        ErosionPossession.death(canceled);canceled.setCanceled(true);
        net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks.tick(null);
        helper.assertTrue(helper.getBlockState(center).getValue(net.minecraft.world.level.block.CropBlock.AGE)==0,"Canceled death does not fertilize");
        ErosionPossession.death(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(zombie,zombie.damageSources().genericKill()));
        net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks.tick(null);
        int age=helper.getBlockState(center).getValue(net.minecraft.world.level.block.CropBlock.AGE);
        helper.assertTrue(age>=2 && age<=5,"Death applies one vanilla bone meal to each crop");
        helper.assertTrue(helper.getBlockState(edge).getValue(net.minecraft.world.level.block.CropBlock.AGE)>0,"Radius includes the three-block boundary");
        helper.assertTrue(helper.getBlockState(outside).getValue(net.minecraft.world.level.block.CropBlock.AGE)==0,"Outside the sphere stays unchanged");
        net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks.tick(null);
        helper.assertTrue(helper.getBlockState(center).getValue(net.minecraft.world.level.block.CropBlock.AGE)==age,"Fertilization does not repeat next tick");
        zombie.discard();helper.succeed();
    }
    private static ServerPlayer player(GameTestHelper helper,List<Integer> darkness) {
        return player(helper,darkness,false);
    }
    private static ServerPlayer player(GameTestHelper helper,List<Integer> darkness,boolean real) {
        return player(helper,darkness,real,packet -> {});
    }
    private static ServerPlayer player(GameTestHelper helper,List<Integer> darkness,boolean real,java.util.function.Consumer<net.minecraft.network.protocol.Packet<?>> received) {
        var profile=new GameProfile(UUID.randomUUID(),"ErosionCheck");
        var player=real?new ServerPlayer(helper.getLevel().getServer(),helper.getLevel(),profile,net.minecraft.server.level.ClientInformation.createDefault()):new FakePlayer(helper.getLevel(),profile) {
            @Override public boolean hasDisconnected() {return false;}
        };
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(helper.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {
                received.accept(packet);
                if(packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof ErosionDarknessSync pulse)darkness.add(pulse.ticks());
            }
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet,net.minecraft.network.PacketSendListener listener) {send(packet);}
        };
        PathRewards.unlock(player,SrpsPaths.ABUNDANCE);PathData.setLevel(player,SrpsPaths.ABUNDANCE,100);
        AbundanceErosion.tick(new PlayerTickEvent.Post(player));player.tickCount=1;player.setHealth(4);
        var pos=helper.absolutePos(new net.minecraft.core.BlockPos(2,2,2));player.setPos(pos.getX(),pos.getY(),pos.getZ());
        return player;
    }
    private static PathAbilityDesign.Node node(String id,PathAbilityDesign.Kind kind) {return new PathAbilityDesign.Node(id,kind,0,0);}
    private static PathAbilityDesign.Edge edge(String from,String to) {return new PathAbilityDesign.Edge(from,to);}
    private static void install(ServerPlayer player,PathAbilityDesign.Graph graph) {
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.ABUNDANCE,graph,rules);
    }
    private static void resume(ServerPlayer player) {PathAbilitySources.tick(new PlayerTickEvent.Post(player));}
    private static void near(GameTestHelper helper,double actual,double expected) {
        helper.assertTrue(Math.abs(actual-expected)<.0001,"Expected "+expected+", got "+actual);
    }
    private static void attackOnce(GameTestHelper helper,ServerPlayer player,net.minecraft.world.entity.LivingEntity target) {
        float health=target.getHealth();
        for(int tick=0;tick<40 && target.getHealth()==health;tick++) {player.doTick();ErosionPossession.tick(player);}
        helper.assertTrue(target.getHealth()<health,"Possession turns toward the target and then attacks");
    }
    @GameTest(template="empty",timeoutTicks=60) public static void entityCommandsAndParticlePackets(GameTestHelper helper) throws Exception {
        var packets=new ArrayList<net.minecraft.network.protocol.Packet<?>>();
        var player=player(helper,new ArrayList<>(),true,packets::add);helper.getLevel().addNewPlayer(player);
        var cow=helper.spawn(EntityType.COW,3,2,2);cow.setNoAi(true);
        var commands=helper.getLevel().getServer().getCommands().getDispatcher();var source=player.createCommandSourceStack().withPermission(2);
        String tag="erosion_"+UUID.randomUUID().toString().replace("-","");cow.addTag(tag);
        commands.execute("srps erosion set 20 @e[tag="+tag+"]",source);near(helper,MobErosion.points(cow),20);
        helper.assertTrue(commands.execute("srps erosion get @e[tag="+tag+"]",source)==1,"Entity selector queries non-player erosion");
        packets.clear();cow.tickCount=80;MobErosion.particles(new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(cow));
        var particles=packets.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
            && custom.payload() instanceof com.lowdragmc.photon.command.BlockEffectCommand)
            .map(packet -> (com.lowdragmc.photon.command.BlockEffectCommand)((net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket)packet).payload()).toList();
        helper.assertTrue(particles.size()==4,"Stage two mobs send four Photon effects to tracking observers");
        var posField=com.lowdragmc.photon.command.BlockEffectCommand.class.getDeclaredField("pos");posField.setAccessible(true);
        var offsetField=com.lowdragmc.photon.command.EffectCommand.class.getDeclaredField("offset");offsetField.setAccessible(true);
        var idField=com.lowdragmc.photon.command.EffectCommand.class.getDeclaredField("location");idField.setAccessible(true);
        for(var particle:particles) {
            helper.assertTrue(net.minecraft.resources.ResourceLocation.parse("eff_yx_idle:eff_yx_idle").equals(idField.get(particle)),"Idle FX pack is used");
            var position=net.minecraft.world.phys.Vec3.atCenterOf((net.minecraft.core.BlockPos)posField.get(particle)).add((net.minecraft.world.phys.Vec3)offsetField.get(particle));
            helper.assertTrue(position.y>cow.getY() && position.y<cow.getY()+cow.getBbHeight(),"Effects spawn at body height");
            double dx=position.x-cow.getX(),dz=position.z-cow.getZ();
            helper.assertTrue(dx*dx+dz*dz>cow.getBbWidth()*cow.getBbWidth()/4,"Effects spawn outside the body");
        }
        player.addTag(tag);double previous=AbundanceErosion.snapshot(player).points();boolean rejected=false;
        try {commands.execute("srps erosion set 101 @e[tag="+tag+"]",source);}catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected) {rejected=true;}
        helper.assertTrue(rejected,"Mixed targets reject amounts beyond the mob limit before modifying anyone");
        near(helper,MobErosion.points(cow),20);near(helper,AbundanceErosion.snapshot(player).points(),previous);player.removeTag(tag);
        commands.execute("srps erosion set 0 @e[tag="+tag+"]",source);near(helper,MobErosion.points(cow),0);
        helper.assertTrue(cow.getAttribute(Attributes.MAX_HEALTH).getModifier(MobErosion.MODIFIER)==null,"Clearing mob erosion removes its attributes");
        packets.clear();MobErosion.particles(new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(cow));
        helper.assertTrue(packets.stream().noneMatch(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom && custom.payload() instanceof com.lowdragmc.photon.command.BlockEffectCommand),"Cleared mobs stop emitting");
        commands.execute("srps erosion set 350 @s",source);packets.clear();player.tickCount=80;AbundanceErosion.tick(new PlayerTickEvent.Post(player));
        helper.assertTrue(packets.stream().anyMatch(packet -> packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom && custom.payload() instanceof com.lowdragmc.photon.command.BlockEffectCommand),"Player erosion emits through the shared Photon executor");
        player.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=80) public static void terminalAttacksSameStagePlayer(GameTestHelper helper) {
        for(int x=0;x<7;x++)for(int z=0;z<7;z++)helper.setBlock(x,1,z,net.minecraft.world.level.block.Blocks.STONE);
        var player=player(helper,new ArrayList<>(),true);var peer=player(helper,new ArrayList<>(),true);
        helper.getLevel().addNewPlayer(player);helper.getLevel().addNewPlayer(peer);
        peer.setPos(player.getX()+1,player.getY(),player.getZ());
        peer.setHealth(20);for(int tick=0;tick<65;tick++)peer.tick();
        AbundanceErosion.replace(player,1000,800);AbundanceErosion.replace(peer,1000,800);
        var server=helper.getLevel().getServer();boolean pvp=server.isPvpAllowed();
        server.setPvpAllowed(true);
        try {attackOnce(helper,player,peer);}
        finally {server.setPvpAllowed(pvp);player.discard();peer.discard();}
        helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=80) public static void terminalFacesBeforeAttack(GameTestHelper helper) {
        for(int x=0;x<7;x++)for(int z=0;z<7;z++)helper.setBlock(x,1,z,net.minecraft.world.level.block.Blocks.STONE);
        var packets=new ArrayList<net.minecraft.network.protocol.Packet<?>>();
        var player=player(helper,new ArrayList<>(),true,packets::add);helper.getLevel().addNewPlayer(player);
        var cow=helper.spawn(EntityType.COW,4,2,2);cow.setNoAi(true);cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);cow.setHealth(1000);
        cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);player.setYRot(90);player.setXRot(0);
        AbundanceErosion.replace(player,1000,800);for(int tick=0;tick<30;tick++)player.doTick();
        ErosionPossession.tick(player);near(helper,cow.getHealth(),1000);
        helper.assertTrue(!ErosionPossession.inFront(player,cow),"Target behind the player is not attacked before turning");
        attackOnce(helper,player,cow);
        helper.assertTrue(ErosionPossession.lookingAt(player,cow),"Primary attack ray is aimed into the target");
        near(helper,player.getYHeadRot(),player.getYRot());near(helper,player.yBodyRot,player.getYRot());
        helper.assertTrue(player.getXRot()>0,"Player looks down toward the lower target's body");
        int poseIndex=-1,swingIndex=-1;
        for(int index=0;index<packets.size();index++) {
            var packet=packets.get(index);
            if(packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom && custom.payload() instanceof net.luoshu.srps.neoforge.network.ErosionPossessionSync pose) {
                poseIndex=index;
            }
            if(packet instanceof net.minecraft.network.protocol.game.ClientboundAnimatePacket)swingIndex=index;
        }
        helper.assertTrue(poseIndex>=0 && swingIndex>poseIndex,"Owner receives target-facing pose before the attack animation");
        player.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=400) public static void complexThirtyBudget(GameTestHelper helper) {
        var darkness=new ArrayList<Integer>();var player=player(helper,darkness);var expected=new ErosionState[]{ErosionState.EMPTY.withLevel(100)};
        var filter=((EntityTypeFilterNode)ENTITY_TYPE_FILTER.definition()).configure(node("filter",ENTITY_TYPE_FILTER),1);
        var nodes=List.of(node("value",EVENT_VALUE),node("ratio",RATIO),node("self_a",SELF),node("position",ENTITY_POSITION),
            node("range",RANGE).withRange(new PathAbilityDesign.RangeSettings(6,false,true)),filter,node("heal_a",HEAL).withActionTier(8),
            node("wait",WAIT_TRIGGER),node("constant",CONSTANT).withPreset(3),node("self_b",SELF),node("heal_b",HEAL).withActionTier(3));
        var graph=new PathAbilityDesign.Graph(nodes,List.of(edge("root.0","value"),edge("value","ratio"),edge("ratio","self_a"),
            edge("self_a","position"),edge("position","range"),edge("range","filter"),edge("filter","heal_a"),
            edge("ratio","wait"),edge("wait","constant"),edge("constant","self_b"),edge("self_b","heal_b")));
        double cost=PathAbilityCircuits.descendantsCost(graph,SrpsPaths.ABUNDANCE,"root.0");near(helper,cost,29.88);
        helper.assertTrue(cost<=30,"Calibration respects the actual interface budget including duplicate action fees");install(player,graph);
        var first=helper.spawn(EntityType.COW,3,2,2);var second=helper.spawn(EntityType.COW,3,2,3);first.setNoAi(true);second.setNoAi(true);
        for(int index=0;index<9;index++) {
            int cast=index;
            helper.runAfterDelay(index*42+1,() -> {
                first.setHealth(1);second.setHealth(1);player.setHealth(4);
                PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,7);
                near(helper,AbundanceErosion.snapshot(player).points(),expected[0].points());
                helper.assertTrue(first.getHealth()>1 && second.getHealth()>1,"Immediate branch heals multiple entities before settlement");
            });
            helper.runAfterDelay(index*42+21,() -> {
                resume(player);expected[0]=AbundanceErosion.accumulate(expected[0],13.5,PathRewards.time(player),100);double points=expected[0].points();near(helper,AbundanceErosion.snapshot(player).points(),points);
                near(helper,AbundanceErosion.snapshot(player).workload(),expected[0].workload());
                var curve=AbundanceErosion.curve(points);
                near(helper,player.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(AbundanceErosion.MODIFIER).amount(),curve.attackBonus());
                System.out.printf(Locale.ROOT,"Erosion live calibration: cost %.2f, completed cast %d, points %.6f, duration %.2fs%n",
                    cost,cast+1,points,AbundanceErosion.snapshot(player).remaining(PathRewards.time(player))/20.0);
                if(cast==8) {
                    helper.assertTrue(darkness.isEmpty(),"Normal use does not trigger darkness");
                    helper.assertTrue(!AbundanceErosion.terminal(player) && Math.abs(points-321.5)<.0001,"Nine complex casts add their full 121.5 node points");
                    helper.assertTrue(!player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS),"No vanilla darkness effect is installed");helper.succeed();
                }
            });
        }
    }
    @GameTest(template="empty",timeoutTicks=80) public static void allDelayedBranchesFinish(GameTestHelper helper) {
        var player=player(helper,new ArrayList<>());
        var wait=node("later",WAIT_TRIGGER);
        wait=((net.luoshu.srps.neoforge.system.path.content.WaitTriggerNode)WAIT_TRIGGER.definition()).configure(wait,2);
        var graph=new PathAbilityDesign.Graph(List.of(node("self",SELF),node("soon",WAIT_TRIGGER),wait,node("heal_a",HEAL),node("heal_b",HEAL)),
            List.of(edge("root.0","self"),edge("self","soon"),edge("self","later"),edge("soon","heal_a"),edge("later","heal_b")));
        install(player,graph);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        helper.runAfterDelay(20,() -> {resume(player);near(helper,player.getHealth(),4+1-AbundanceErosion.curve(200).healingLoss());near(helper,AbundanceErosion.snapshot(player).points(),200);});
        helper.runAfterDelay(40,() -> {resume(player);near(helper,player.getHealth(),4+2*(1-AbundanceErosion.curve(200).healingLoss()));near(helper,AbundanceErosion.snapshot(player).workload(),5);helper.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=60) public static void canceledAndBlockedNodes(GameTestHelper helper) {
        var player=player(helper,new ArrayList<>());
        var graph=new PathAbilityDesign.Graph(List.of(node("value",EVENT_VALUE),node("wait",WAIT_TRIGGER),node("heal",HEAL)),
            List.of(edge("root.0","value"),edge("value","wait"),edge("wait","heal")));
        install(player,graph);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,2);near(helper,AbundanceErosion.snapshot(player).points(),200);
        install(player,graph);near(helper,AbundanceErosion.snapshot(player).workload(),2);
        helper.runAfterDelay(21,() -> {
            resume(player);near(helper,player.getHealth(),4);near(helper,AbundanceErosion.snapshot(player).workload(),2);
            AbundanceErosion.replace(player,0,0);
            install(player,new PathAbilityDesign.Graph(List.of(node("count",COUNT),node("heal",HEAL)),List.of(edge("root.0","count"),edge("count","heal"))));
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);near(helper,AbundanceErosion.snapshot(player).workload(),0);
            helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=40) public static void healthAttributesAndExpiry(GameTestHelper helper) {
        var player=player(helper,new ArrayList<>());player.tickCount=0;player.setHealth(10);player.tickCount=1;
        var other=ResourceLocation.parse("srps_test:other_attack");var attack=player.getAttribute(Attributes.ATTACK_DAMAGE);
        attack.addTransientModifier(new AttributeModifier(other,2,AttributeModifier.Operation.ADD_VALUE));double baseline=attack.getValue()/(1+AbundanceErosion.curve(200).attackBonus());
        AbundanceErosion.replace(player,500,800);var curve=AbundanceErosion.curve(500);
        near(helper,attack.getValue(),baseline*(1+curve.attackBonus()));
        player.setHealth(14);near(helper,player.getHealth(),10+4*(1-curve.healingLoss()));
        float before=player.getHealth();player.heal(2);near(helper,player.getHealth(),before+2*(1-curve.healingLoss()));
        before=player.getHealth();player.setHealth(before-2);near(helper,player.getHealth(),before-2);
        AbundanceErosion.replace(player,500,1);
        helper.runAfterDelay(2,() -> {
            AbundanceErosion.tick(new PlayerTickEvent.Post(player));near(helper,AbundanceErosion.snapshot(player).points(),500);near(helper,AbundanceErosion.activePoints(player),200);
            near(helper,attack.getValue(),baseline*(1+AbundanceErosion.curve(200).attackBonus()));helper.assertTrue(attack.getModifier(other)!=null,"Expiry preserves another modifier");
            near(helper,player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(AbundanceErosion.MODIFIER).amount(),-AbundanceErosion.curve(200).speedLoss());
            helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=300) public static void terminalControlAndConversion(GameTestHelper helper) {
        for(int x=0;x<10;x++)for(int z=0;z<8;z++)helper.setBlock(x,1,z,net.minecraft.world.level.block.Blocks.STONE);
        for(int x=0;x<7;x++)for(int z=0;z<7;z++)helper.setBlock(x,5,z,net.minecraft.world.level.block.Blocks.STONE);
        var player=player(helper,new ArrayList<>(),true);player.setHealth(20);player.setOnGround(true);
        player.getAttribute(Attributes.MAX_HEALTH).addTransientModifier(new AttributeModifier(ResourceLocation.parse("srps_test:health"),60,AttributeModifier.Operation.ADD_VALUE));
        helper.getLevel().addNewPlayer(player);
        var cow=helper.spawn(EntityType.COW,6,2,2);cow.setNoAi(true);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);cow.setHealth(200);
        double baseline=player.getAttributeValue(Attributes.ATTACK_DAMAGE)/(1+AbundanceErosion.curve(200).attackBonus());
        AbundanceErosion.replace(player,1000,1);
        helper.assertTrue(AbundanceErosion.terminal(player),"Threshold enters terminal state");
        near(helper,player.getAttributeValue(Attributes.ATTACK_DAMAGE),baseline*4);
        helper.assertTrue(player.getSpeed()>0,"Possession blocks manual input without disabling native sword sweep checks");
        var start=player.position();
        player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(start.x+20,start.y,start.z,true));
        helper.assertTrue(player.position().equals(start),"Forged movement packet cannot control the body");
        player.attack(cow);near(helper,cow.getHealth(),200);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE));
        player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(!player.isUsingItem(),"Terminal player cannot eat");
        for(int tick=1;tick<=100;tick++)helper.runAfterDelay(tick,player.connection::tick);
        helper.runAfterDelay(101,() -> {
            helper.assertTrue(AbundanceErosion.terminal(player),"Terminal state survives the original expiration time");
            helper.assertTrue(player.position().distanceTo(start)>1,"Server connection tick moves the actual body");
            helper.assertTrue(cow.getHealth()<200,"Possession attacks a nearby passive creature");
            var position=player.position();double attack=player.getAttributeValue(Attributes.ATTACK_DAMAGE),pathAttack=player.getAttributeValue(SrpsAttributes.ATTACK),maximum=player.getMaxHealth();
            var state=player.getData(SrpsPathData.CIRCUIT_STATE);state.activate(SrpsPaths.ABUNDANCE);
            long summonedAt=PathRewards.time(player);
            int cooldown=net.luoshu.srps.neoforge.system.path.content.CondensationNode.cooldownTicks(AbundanceErosion.snapshot(player));
            state.cooldown("summon",summonedAt,cooldown);
            player.setHealth(0);player.die(player.damageSources().genericKill());
            helper.runAfterDelay(1,() -> {
                var zombies=helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,new net.minecraft.world.phys.AABB(position,position).inflate(1),
                    entity -> entity.hasCustomName() && entity.getCustomName().getString().equals(player.getDisplayName().getString()));
                helper.assertTrue(!state.ready("summon",PathRewards.time(player)),"Condensation cooldown is still active at terminal death");
                helper.assertTrue(zombies.size()==1,"Confirmed terminal death creates exactly one zombie despite active condensation cooldown");
                helper.assertTrue(!state.ready("summon",summonedAt+cooldown-1) && state.ready("summon",summonedAt+cooldown),"Death remnant does not clear or extend condensation cooldown");
                var zombie=zombies.getFirst();near(helper,zombie.getAttributeValue(Attributes.ATTACK_DAMAGE),attack);
                near(helper,zombie.getAttributeValue(SrpsAttributes.ATTACK),pathAttack);
                near(helper,zombie.getAttributeValue(Attributes.MOVEMENT_SPEED),ErosionPossession.SPEED);
                helper.assertTrue(maximum>20,"Health inheritance includes player modifiers");
                near(helper,zombie.getMaxHealth(),maximum);near(helper,zombie.getHealth(),maximum);
                helper.assertTrue(!zombie.isNoAi(),"Converted zombie has normal AI enabled");
                for(var type:List.of(Attributes.ATTACK_DAMAGE,Attributes.MOVEMENT_SPEED,Attributes.MAX_HEALTH))
                    helper.assertTrue(zombie.getAttribute(type).getModifier(ErosionPossession.INHERITANCE)!=null,"Inheritance uses normal attribute modifiers");
                helper.assertTrue(zombie.getMainHandItem().isEmpty(),"Death does not duplicate the held item");
                var replacement=player(helper,new ArrayList<>());replacement.restoreFrom(player,false);
                helper.assertTrue(AbundanceErosion.terminal(replacement),"Lifetime terminal erosion survives death and cloning");player.discard();
                var saved=new net.minecraft.nbt.CompoundTag();zombie.saveWithoutId(saved);zombie.discard();
                helper.assertTrue(zombie.getType()==net.luoshu.srps.neoforge.registry.SrpsEntities.CONDENSED_ZOMBIE.get(),"Death creates the independent abundance remnant");
                var loaded=net.luoshu.srps.neoforge.registry.SrpsEntities.CONDENSED_ZOMBIE.get().create(helper.getLevel());loaded.load(saved);helper.getLevel().addFreshEntity(loaded);
                helper.assertTrue(loaded.skinProfile().getId().equals(player.getUUID()),"Death remnant retains the player's skin after reload");
                near(helper,loaded.getMaxHealth(),maximum);near(helper,loaded.getAttributeValue(Attributes.ATTACK_DAMAGE),attack);
                near(helper,loaded.getAttributeValue(Attributes.MOVEMENT_SPEED),ErosionPossession.SPEED);
                near(helper,loaded.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE),player.entityInteractionRange());
                var destination=helper.absolutePos(new net.minecraft.core.BlockPos(5,2,6));cow.moveTo(destination.getX()+.5,destination.getY(),destination.getZ()+.5);
                var origin=loaded.position();float before=cow.getHealth();
                helper.runAfterDelay(140,() -> {
                    helper.assertTrue(loaded.position().distanceTo(origin)>1,"Reloaded remnant actually moves through normal mob navigation");
                    helper.assertTrue(cow.getHealth()<before,"Reloaded remnant acquires and attacks a passive target without forced movement");
                    loaded.discard();helper.succeed();
                });
            });
        });
    }
    @GameTest(template="empty",timeoutTicks=30) public static void canceledTerminalDeath(GameTestHelper helper) {
        var player=player(helper,new ArrayList<>());AbundanceErosion.replace(player,1000,1);
        var death=new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(player,player.damageSources().genericKill());
        ErosionPossession.death(death);death.setCanceled(true);player.setHealth(0);
        helper.runAfterDelay(2,() -> {
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,player.getBoundingBox().inflate(2)).isEmpty(),"Canceled death cannot create a zombie");
            helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=160) public static void terminalNavigatesStep(GameTestHelper helper) {
        for(int x=0;x<7;x++)for(int z=0;z<7;z++) {
            helper.setBlock(x,1,z,net.minecraft.world.level.block.Blocks.STONE);
            if(x>=4)helper.setBlock(x,2,z,net.minecraft.world.level.block.Blocks.STONE);
        }
        var player=player(helper,new ArrayList<>(),true);player.setHealth(20);helper.getLevel().addNewPlayer(player);
        var cow=helper.spawn(EntityType.COW,5,3,2);cow.setNoAi(true);cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);cow.setHealth(200);
        cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        AbundanceErosion.replace(player,1000,1);double initialY=player.getY();
        for(int tick=1;tick<=120;tick++)helper.runAfterDelay(tick,player.connection::tick);
        helper.runAfterDelay(121,() -> {
            helper.assertTrue(player.getY()>=initialY+.99,"Possessed body climbs the one-block step using collision and jumping");
            helper.assertTrue(cow.getHealth()<200,"Possessed body reaches and attacks elevated target");
            player.discard();helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=60) public static void automaticAttackUsesPlayerAttributesAndReach(GameTestHelper helper) {
        for(int x=0;x<7;x++)for(int z=0;z<7;z++)helper.setBlock(x,1,z,net.minecraft.world.level.block.Blocks.STONE);
        var packets=new ArrayList<net.minecraft.network.protocol.Packet<?>>();
        var player=player(helper,new ArrayList<>(),true,packets::add);helper.getLevel().addNewPlayer(player);
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(12);
        player.getAttribute(SrpsAttributes.ATTACK).setBaseValue(1000);
        player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).setBaseValue(1);
        AbundanceErosion.replace(player,1000,1);
        var cow=helper.spawn(EntityType.COW,6,2,2);cow.setNoAi(true);cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);cow.setHealth(1000);
        for(int tick=0;tick<30;tick++)player.doTick();
        ErosionPossession.tick(player);near(helper,cow.getHealth(),1000);
        helper.assertTrue(packets.stream().noneMatch(packet -> packet instanceof net.minecraft.network.protocol.game.ClientboundAnimatePacket),"No swing beyond the player's interaction range");
        player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).setBaseValue(8);
        double damage=player.getAttributeValue(Attributes.ATTACK_DAMAGE)*net.luoshu.srps.neoforge.system.path.general.gameplay.PathCombat.attackMultiplier(player.getAttributeValue(SrpsAttributes.ATTACK));
        attackOnce(helper,player,cow);near(helper,cow.getHealth(),1000-damage);
        helper.assertTrue(packets.stream().anyMatch(packet -> packet instanceof net.minecraft.network.protocol.game.ClientboundAnimatePacket),"Autonomous swing is sent to the controlling player's own client");
        helper.assertTrue(player.swinging,"Autonomous attack actually starts the arm animation");
        player.discard();helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=60) public static void terminalHeldItemAndBareHandStayAuthoritative(GameTestHelper helper) {
        for(int x=0;x<7;x++)for(int z=0;z<7;z++)helper.setBlock(x,1,z,net.minecraft.world.level.block.Blocks.STONE);
        var packets=new ArrayList<net.minecraft.network.protocol.Packet<?>>();
        var player=player(helper,new ArrayList<>(),true,packets::add);helper.getLevel().addNewPlayer(player);player.initInventoryMenu();
        PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().select(SrpsPaths.TRAILBLAZE)));
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_SWORD));
        AbundanceErosion.replace(player,1000,800);
        for(int tick=0;tick<30;tick++)player.doTick();
        near(helper,player.getAttributeValue(Attributes.ATTACK_DAMAGE),32);
        packets.clear();
        player.connection.handleSetCarriedItem(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(1));
        helper.assertTrue(player.getInventory().selected==0 && player.getMainHandItem().is(net.minecraft.world.item.Items.NETHERITE_SWORD),"Possession rejects switching to an empty slot");
        helper.assertTrue(packets.stream().anyMatch(packet -> packet instanceof net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket carried && carried.getSlot()==0),"Rejected switch restores the client's actual selected slot");
        for(var action:List.of(net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.DROP_ITEM,
            net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS,
            net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND)) {
            packets.clear();
            player.connection.handlePlayerAction(new net.minecraft.network.protocol.game.ServerboundPlayerActionPacket(action,net.minecraft.core.BlockPos.ZERO,net.minecraft.core.Direction.DOWN));
            helper.assertTrue(player.getMainHandItem().is(net.minecraft.world.item.Items.NETHERITE_SWORD),"Rejected inventory action retains the real weapon");
            helper.assertTrue(packets.stream().anyMatch(packet -> packet instanceof net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket),"Rejected inventory prediction receives authoritative contents");
        }
        AbundanceErosion.replace(player,200,800);
        packets.clear();player.connection.handleSetCarriedItem(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(1));
        helper.assertTrue(player.getInventory().selected==1 && player.getMainHandItem().isEmpty(),"Normal state can genuinely switch to an empty hand");
        helper.assertTrue(packets.isEmpty(),"Normal hotbar changes are not intercepted");
        AbundanceErosion.replace(player,1000,800);
        for(int tick=0;tick<30;tick++)player.doTick();
        near(helper,player.getAttributeValue(Attributes.ATTACK_DAMAGE),4);
        helper.assertTrue(player.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(ErosionPossession.INHERITANCE)==null,"A living terminal player never receives corpse inheritance");
        double damage=4*net.luoshu.srps.neoforge.system.path.general.gameplay.PathCombat.attackMultiplier(player.getAttributeValue(SrpsAttributes.ATTACK));
        var cow=helper.spawn(EntityType.COW,3,2,2);cow.setNoAi(true);cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);cow.setHealth(1000);
        cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        attackOnce(helper,player,cow);near(helper,cow.getHealth(),1000-damage);
        var position=player.position();player.setHealth(0);player.die(player.damageSources().genericKill());
        helper.runAfterDelay(1,() -> {
            var remnants=helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,new net.minecraft.world.phys.AABB(position,position).inflate(2),
                entity -> entity.hasCustomName() && entity.getCustomName().getString().equals(player.getDisplayName().getString()));
            helper.assertTrue(remnants.size()==1,"Only confirmed death creates the inherited remnant");
            var zombie=remnants.getFirst();near(helper,zombie.getAttributeValue(Attributes.ATTACK_DAMAGE),4);
            helper.assertTrue(zombie.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(ErosionPossession.INHERITANCE)!=null,"Inheritance belongs to the dead player's zombie");
            cow.invulnerableTime=0;cow.setHealth(1000);zombie.doHurtTarget(cow);near(helper,cow.getHealth(),1000-damage);
            player.discard();zombie.discard();helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=80) public static void terminalSwordRetainsDamageSweepAndCooldown(GameTestHelper helper) {
        for(int x=0;x<7;x++)for(int z=0;z<7;z++)helper.setBlock(x,1,z,net.minecraft.world.level.block.Blocks.STONE);
        var packets=new ArrayList<net.minecraft.network.protocol.Packet<?>>();
        var player=player(helper,new ArrayList<>(),true,packets::add);helper.getLevel().addNewPlayer(player);
        var sword=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
        var enchantments=helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        sword.enchant(enchantments.getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS),3);
        sword.enchant(enchantments.getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SWEEPING_EDGE),3);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,sword);
        var origin=helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5,2,2.5));player.setPos(origin);player.setYRot(-90);
        var target=helper.spawn(EntityType.COW,3,2,2);var adjacent=helper.spawn(EntityType.COW,3,2,3);var behind=helper.spawn(EntityType.COW,2,2,4);
        target.setPos(origin.add(1,0,0));adjacent.setPos(origin.add(1,0,.7));
        behind.setPos(origin.add(-.3,0,1.1));behind.setNoAi(true);behind.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);behind.setHealth(1000);
        for(var cow:List.of(target,adjacent)) {
            cow.setNoAi(true);cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);cow.setHealth(1000);
        }
        AbundanceErosion.replace(player,1000,800);
        for(int tick=0;tick<30;tick++)player.doTick();
        near(helper,player.getAttributeValue(Attributes.ATTACK_DAMAGE),28);
        int cooldown=(int)Math.ceil(player.getCurrentItemAttackStrengthDelay());helper.assertTrue(cooldown==13,"Vanilla sword takes thirteen ticks to fully recharge");
        float raw=net.minecraft.world.item.enchantment.EnchantmentHelper.modifyDamage(helper.getLevel(),sword,target,player.damageSources().playerAttack(player),28);
        near(helper,raw,30);
        double damage=raw*net.luoshu.srps.neoforge.system.path.general.gameplay.PathCombat.attackMultiplier(player.getAttributeValue(SrpsAttributes.ATTACK));
        attackOnce(helper,player,target);near(helper,target.getHealth(),1000-damage);
        helper.assertTrue(adjacent.getHealth()<1000,"Native sword sweep and Sweeping Edge affect the adjacent creature");
        near(helper,behind.getHealth(),1000);near(helper,behind.getDeltaMovement().lengthSqr(),0);
        for(int tick=1;tick<=cooldown;tick++) {
            int elapsed=tick;
            helper.runAfterDelay(tick,() -> {
                player.connection.tick();
                near(helper,target.getHealth(),1000-damage*(elapsed==cooldown?2:1));
                if(elapsed==cooldown) {
                    helper.assertTrue(player.getMainHandItem().getDamageValue()==2,"Both autonomous hits consume normal sword durability");
                    helper.assertTrue(packets.stream().filter(packet -> packet instanceof net.minecraft.network.protocol.game.ClientboundAnimatePacket animation && animation.getId()==player.getId() && animation.getAction()==net.minecraft.network.protocol.game.ClientboundAnimatePacket.SWING_MAIN_HAND).count()==2,"Both sword swings are visible to the player's client");
                    player.discard();helper.succeed();
                }
            });
        }
    }
    @GameTest(template="empty",timeoutTicks=60) public static void lifetimeDeathAndCommands(GameTestHelper helper) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player=player(helper,new ArrayList<>());var source=player.createCommandSourceStack().withPermission(2);
        var commands=helper.getLevel().getServer().getCommands().getDispatcher();
        commands.execute("srps erosion rate 100 @s",source);near(helper,AbundanceErosion.snapshot(player).multiplier(),100);
        commands.execute("srps erosion set 50",source);
        boolean rejected=false;
        try {commands.execute("srps erosion rate 0",source.withPermission(0));} catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected) {rejected=true;}
        helper.assertTrue(rejected,"Only operators may change erosion multipliers");
        install(player,new PathAbilityDesign.Graph(List.of(node("self",SELF),node("wait",WAIT_TRIGGER),node("heal",HEAL)),
            List.of(edge("root.0","self"),edge("self","wait"),edge("wait","heal"))));
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);near(helper,AbundanceErosion.snapshot(player).points(),200);
        player.setHealth(0);
        var replacement=player(helper,new ArrayList<>());replacement.restoreFrom(player,false);
        var copied=AbundanceErosion.snapshot(replacement);
        helper.assertTrue(copied.points()>200,"Death settles already passed nodes before copying lifetime erosion");
        near(helper,copied.multiplier(),100);near(helper,copied.workload(),2);
        helper.assertTrue(ErosionState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,ErosionState.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,copied).getOrThrow()).getOrThrow().equals(copied),"Points, workload and multiplier survive saving");
        AbundanceErosion.replace(replacement,copied.points(),1);
        helper.runAfterDelay(2,() -> {
            AbundanceErosion.tick(new PlayerTickEvent.Post(replacement));near(helper,AbundanceErosion.snapshot(replacement).points(),copied.points());near(helper,AbundanceErosion.activePoints(replacement),200);
            try {
                var replacementSource=replacement.createCommandSourceStack().withPermission(2);
                commands.execute("srps erosion set 1000",replacementSource);helper.assertTrue(AbundanceErosion.terminal(replacement),"Debug set can enter terminal stage directly");
                commands.execute("srps erosion get",replacementSource);
                commands.execute("srps erosion set 0",replacementSource);helper.assertTrue(!AbundanceErosion.terminal(replacement),"Debug set zero can safely leave terminal stage");
                near(helper,AbundanceErosion.snapshot(replacement).multiplier(),100);
            } catch(com.mojang.brigadier.exceptions.CommandSyntaxException exception) {throw new RuntimeException(exception);}
            helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=60) public static void deathAndRespawnReprieve(GameTestHelper helper) {
        var darkness=new ArrayList<Integer>();var player=player(helper,darkness,true);
        var other=helper.spawn(EntityType.COW,4,2,2);other.setNoAi(true);
        AbundanceErosion.replace(player,1000,800);player.kill();
        helper.assertTrue(!player.isAlive(),"Terminal players still use normal death processing");
        var replacement=player(helper,darkness,true);replacement.restoreFrom(player,false);replacement.setHealth(replacement.getMaxHealth());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(replacement,false));
        var effect=replacement.getEffect(SrpsMobEffects.LAST_REPRIEVE);
        helper.assertTrue(effect!=null && effect.getDuration()==1200 && effect.showIcon(),"A terminal respawn grants exactly one minute of HUD-visible reprieve");
        helper.assertTrue(AbundanceErosion.snapshot(replacement).terminal() && !AbundanceErosion.terminal(replacement),"Lifetime terminal state persists while possession is suspended");
        near(helper,replacement.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(AbundanceErosion.MODIFIER).amount(),AbundanceErosion.curve(1000).attackBonus());
        near(helper,replacement.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(AbundanceErosion.MODIFIER).amount(),-AbundanceErosion.curve(1000).speedLoss());
        var attack=new net.neoforged.neoforge.event.entity.player.AttackEntityEvent(replacement,other);ErosionPossession.attack(attack);
        helper.assertTrue(!attack.isCanceled(),"Reprieve permits manual attacks");
        var apple=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE);
        var use=new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start(replacement,apple,net.minecraft.world.InteractionHand.MAIN_HAND,32);ErosionPossession.use(use);
        helper.assertTrue(!use.isCanceled(),"Reprieve permits eating");
        for(int tick=0;tick<1199;tick++)replacement.doTick();
        helper.assertTrue(replacement.hasEffect(SrpsMobEffects.LAST_REPRIEVE) && !AbundanceErosion.terminal(replacement),"Reprieve lasts until its final tick");
        var saved=new net.minecraft.nbt.CompoundTag();replacement.saveWithoutId(saved);
        var loaded=player(helper,new ArrayList<>(),true);loaded.load(saved);
        helper.assertTrue(loaded.getEffect(SrpsMobEffects.LAST_REPRIEVE).getDuration()==1,"Saving and loading preserves remaining reprieve rather than granting another minute");
        replacement.doTick();AbundanceErosion.tick(new PlayerTickEvent.Post(replacement));
        helper.assertTrue(!replacement.hasEffect(SrpsMobEffects.LAST_REPRIEVE) && AbundanceErosion.terminal(replacement),"Reprieve expiry restores possession without requiring another trigger");
        near(helper,replacement.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(AbundanceErosion.MODIFIER).amount(),-AbundanceErosion.curve(1000).speedLoss());
        near(helper,replacement.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(AbundanceErosion.MODIFIER).amount(),3);
        var normal=player(helper,new ArrayList<>());AbundanceErosion.replace(normal,500,800);
        AbundanceErosion.respawn(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(normal,false));
        helper.assertTrue(!normal.hasEffect(SrpsMobEffects.LAST_REPRIEVE),"Normal respawns do not grant terminal reprieve");
        var endReturn=player(helper,new ArrayList<>());AbundanceErosion.replace(endReturn,1000,800);
        AbundanceErosion.respawn(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(endReturn,true));
        helper.assertTrue(!endReturn.hasEffect(SrpsMobEffects.LAST_REPRIEVE),"Returning from the End does not reset the reprieve timer");
        helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=40) public static void levelBaseOnlyOnce(GameTestHelper helper) {
        var player=player(helper,new ArrayList<>());near(helper,AbundanceErosion.snapshot(player).points(),200);
        near(helper,AbundanceErosion.activePoints(player),200);
        near(helper,player.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(AbundanceErosion.MODIFIER).amount(),AbundanceErosion.curve(200).attackBonus());
        near(helper,player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(AbundanceErosion.MODIFIER).amount(),-AbundanceErosion.curve(200).speedLoss());
        for(int count=0;count<100;count++)AbundanceErosion.tick(new PlayerTickEvent.Post(player));
        near(helper,AbundanceErosion.snapshot(player).points(),200);near(helper,AbundanceErosion.snapshot(player).workload(),0);
        AbundanceErosion.add(player,2);var used=AbundanceErosion.snapshot(player);near(helper,used.points(),202);near(helper,used.workload(),2);
        var replacement=player(helper,new ArrayList<>());player.setHealth(0);replacement.restoreFrom(player,false);
        AbundanceErosion.respawn(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(replacement,false));
        near(helper,AbundanceErosion.snapshot(replacement).points(),used.points());near(helper,AbundanceErosion.snapshot(replacement).levelBase(),200);
        var younger=player(helper,new ArrayList<>());PathData.setLevel(younger,SrpsPaths.ABUNDANCE,20);younger.setData(SrpsPathData.EROSION,ErosionState.EMPTY);
        AbundanceErosion.syncLevel(younger);AbundanceErosion.add(younger,2);var before=AbundanceErosion.snapshot(younger);
        PathData.setLevel(younger,SrpsPaths.ABUNDANCE,50);AbundanceErosion.tick(new PlayerTickEvent.Post(younger));var after=AbundanceErosion.snapshot(younger);
        near(helper,after.levelBase(),30.04);near(helper,after.points()-before.points(),23.59);near(helper,after.workload(),before.workload());
        helper.assertTrue(!AbundanceErosion.terminal(younger),"An ordinary level increase does not force terminal erosion");helper.succeed();
    }
    @GameTest(template="empty",timeoutTicks=8050) public static void normalUseReachesTerminal(GameTestHelper helper) {
        var player=player(helper,new ArrayList<>());
        install(player,new PathAbilityDesign.Graph(List.of(node("self",SELF),node("heal",HEAL)),List.of(edge("root.0","self"),edge("self","heal"))));
        for(int cast=1;cast<=400;cast++) {
            int count=cast;
            helper.runAfterDelay(cast*20,() -> {
                player.setHealth(4);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
                near(helper,AbundanceErosion.snapshot(player).points(),200+count*2);
                helper.assertTrue(AbundanceErosion.terminal(player)==(count==400),"One normal self-heal per second reaches terminal on the four hundredth cast");
            });
        }
        helper.runAfterDelay(8001,helper::succeed);
    }
    @GameTest(template="empty",timeoutTicks=220) public static void frequentHealthTriggers(GameTestHelper helper) {
        var player=player(helper,new ArrayList<>());player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        player.setData(SrpsPathData.INTERFACE_PROGRESS,player.getData(SrpsPathData.INTERFACE_PROGRESS).with(SrpsPaths.ABUNDANCE,
            new PathInterfaceProgress.Entry(PathInterfaceGrowth.branchBudget(30),5)));
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int root=0;root<5;root++) {
            nodes.add(node("self"+root,SELF));nodes.add(node("heal"+root,HEAL));
            edges.add(edge("root."+root,"self"+root));edges.add(edge("self"+root,"heal"+root));
        }
        var rules=java.util.Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.HEALTH_CHANGE,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.ABUNDANCE,new PathAbilityDesign.Graph(nodes,edges),rules);
        for(int tick=1;tick<=160;tick++) {
            int count=tick;
            helper.runAfterDelay(tick,() -> {
                player.setHealth(4);PathAbilityExecution.trigger(player,SrpsTriggers.HEALTH_CHANGE,null,.01);
                if(count==140) {
                    near(helper,AbundanceErosion.snapshot(player).points(),935);
                    helper.assertTrue(!AbundanceErosion.terminal(player),"One hundred forty triggers have not yet passed eight hundred nodes");
                }
            });
        }
        helper.runAfterDelay(161,() -> {
            var state=AbundanceErosion.snapshot(player);
            helper.assertTrue(state.terminal(),"Frequent interfaces can reach terminal in seconds");near(helper,state.points(),1000);helper.succeed();
        });
    }
}
