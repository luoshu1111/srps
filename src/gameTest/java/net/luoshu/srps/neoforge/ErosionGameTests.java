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
    private static ServerPlayer player(GameTestHelper helper,List<Integer> darkness) {
        var player=new FakePlayer(helper.getLevel(),new GameProfile(UUID.randomUUID(),"ErosionCheck")) {
            @Override public boolean hasDisconnected() {return false;}
        };
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(helper.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {
                if(packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof ErosionDarknessSync pulse)darkness.add(pulse.ticks());
            }
        };
        PathRewards.unlock(player,SrpsPaths.ABUNDANCE);PathData.setLevel(player,SrpsPaths.ABUNDANCE,100);
        player.tickCount=1;player.setHealth(4);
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
    @GameTest(template="empty",timeoutTicks=270) public static void complexThirtyBudget(GameTestHelper helper) {
        var darkness=new ArrayList<Integer>();var player=player(helper,darkness);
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
        for(int index=0;index<6;index++) {
            int cast=index;
            helper.runAfterDelay(index*42+1,() -> {
                first.setHealth(1);second.setHealth(1);
                PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,7);
                near(helper,AbundanceErosion.snapshot(player).points(),cast*14.5);
                helper.assertTrue(first.getHealth()>1 && second.getHealth()>1,"Immediate branch heals multiple entities before settlement");
            });
            helper.runAfterDelay(index*42+21,() -> {
                resume(player);double points=(cast+1)*14.5;near(helper,AbundanceErosion.snapshot(player).points(),points);
                var curve=AbundanceErosion.curve(points);
                near(helper,player.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(AbundanceErosion.MODIFIER).amount(),curve.attackBonus());
                System.out.printf(Locale.ROOT,"Erosion live calibration: cost %.2f, completed cast %d, points %.1f, duration %.2fs%n",
                    cost,cast+1,points,AbundanceErosion.snapshot(player).remaining(PathRewards.time(player))/20.0);
                if(cast==5) {
                    helper.assertTrue(darkness.equals(List.of(60)),"Sixth cast sends three-second darkness without a status effect");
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
        helper.runAfterDelay(20,() -> {resume(player);near(helper,player.getHealth(),5);near(helper,AbundanceErosion.snapshot(player).points(),0);});
        helper.runAfterDelay(40,() -> {resume(player);near(helper,player.getHealth(),6);near(helper,AbundanceErosion.snapshot(player).points(),6);helper.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=60) public static void canceledAndBlockedNodes(GameTestHelper helper) {
        var player=player(helper,new ArrayList<>());
        var graph=new PathAbilityDesign.Graph(List.of(node("value",EVENT_VALUE),node("wait",WAIT_TRIGGER),node("heal",HEAL)),
            List.of(edge("root.0","value"),edge("value","wait"),edge("wait","heal")));
        install(player,graph);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,2);near(helper,AbundanceErosion.snapshot(player).points(),0);
        install(player,graph);near(helper,AbundanceErosion.snapshot(player).points(),3);
        helper.runAfterDelay(21,() -> {
            resume(player);near(helper,player.getHealth(),4);near(helper,AbundanceErosion.snapshot(player).points(),3);
            AbundanceErosion.replace(player,0,0);
            install(player,new PathAbilityDesign.Graph(List.of(node("count",COUNT),node("heal",HEAL)),List.of(edge("root.0","count"),edge("count","heal"))));
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);near(helper,AbundanceErosion.snapshot(player).points(),1);
            helper.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=40) public static void healthAttributesAndExpiry(GameTestHelper helper) {
        var player=player(helper,new ArrayList<>());player.setHealth(10);
        var other=ResourceLocation.parse("srps_test:other_attack");var attack=player.getAttribute(Attributes.ATTACK_DAMAGE);
        attack.addTransientModifier(new AttributeModifier(other,2,AttributeModifier.Operation.ADD_VALUE));double baseline=attack.getValue();
        AbundanceErosion.replace(player,80,800);var curve=AbundanceErosion.curve(80);
        near(helper,attack.getValue(),baseline*(1+curve.attackBonus()));
        player.setHealth(14);near(helper,player.getHealth(),10+4*(1-curve.healingLoss()));
        float before=player.getHealth();player.heal(2);near(helper,player.getHealth(),before+2*(1-curve.healingLoss()));
        before=player.getHealth();player.setHealth(before-2);near(helper,player.getHealth(),before-2);
        AbundanceErosion.replace(player,80,1);
        helper.runAfterDelay(2,() -> {
            AbundanceErosion.tick(new PlayerTickEvent.Post(player));near(helper,AbundanceErosion.snapshot(player).points(),0);
            near(helper,attack.getValue(),baseline);helper.assertTrue(attack.getModifier(other)!=null,"Expiry preserves another modifier");
            helper.assertTrue(player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(AbundanceErosion.MODIFIER)==null,"Expiry removes only erosion movement modifier");
            helper.succeed();
        });
    }
}
