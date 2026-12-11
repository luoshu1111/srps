package net.luoshu.srps.neoforge;

import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.destruction.Ravage;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.neoforged.neoforge.gametest.*;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

@GameTestHolder("srps_destruction")
@PrefixGameTestTemplate(false)
public final class DestructionGameTests {
    private static ServerPlayer caster(GameTestHelper h) {
        var player=TeleportGameTests.player(h,"RavageTest");
        var path=SrpsPaths.DESTRUCTION;
        PathRewards.unlock(player,path);PathData.setLevel(player,path,100);MainPathManager.select(player,path);
        TeleportGameTests.unlockNodes(player,DAMAGE_RATIO,REPRISAL,ASSIMILATE,SELF,OTHER,HEAL,HARM);
        return player;
    }
    private static PathAbilityDesign.Node node(String id,PathAbilityDesign.Kind kind) {return new PathAbilityDesign.Node(id,kind,0,0);}
    private static void install(ServerPlayer player,PathAbilityDesign.Node... nodes) {
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.length;i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes[i-1].id(),nodes[i].id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.HURT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.DESTRUCTION,new PathAbilityDesign.Graph(List.of(nodes),edges),rules);
    }
    @GameTest(template="empty") public static void damageRatioUsesInjuredHealth(GameTestHelper h) {
        var player=caster(h);var attacker=h.spawn(EntityType.COW,2,2,2);
        install(player,node("ratio",DAMAGE_RATIO),node("self",SELF),node("heal",HEAL));
        player.setHealth(4);
        PathAbilityExecution.trigger(player,SrpsTriggers.HURT,attacker,player.getMaxHealth()*.25);
        h.assertTrue(player.getHealth()==6,"one_quarter_of_injured_max_health_yields_two");
        install(player,node("other",OTHER),node("ratio",DAMAGE_RATIO),node("self",SELF),node("cap",HEAL));
        player.setHealth(2);
        PathAbilityExecution.trigger(player,SrpsTriggers.HURT,attacker,attacker.getMaxHealth()*2);
        h.assertTrue(player.getHealth()==12,"explicit_target_and_overkill_cap");
        install(player,node("ratio",DAMAGE_RATIO),node("self",SELF),node("below",HEAL));
        PathAbilityExecution.trigger(player,SrpsTriggers.HURT,attacker,player.getMaxHealth()*.09);
        h.assertTrue(player.getHealth()==12,"sub_threshold_outputs_zero");
        h.succeed();
    }
    @GameTest(template="empty") public static void reprisalTransfersEveryActualHit(GameTestHelper h) throws ReflectiveOperationException {
        var player=caster(h);var target=h.spawn(EntityType.COW,2,2,2);
        install(player,node("harm",HARM),node("reply",REPRISAL).withActionTier(5));
        float before=target.getHealth();
        PathAbilityExecution.trigger(player,SrpsTriggers.HURT,target,2);
        h.assertTrue(Math.abs(before-target.getHealth()-2.8)<.001 && target.getPersistentData().getInt("srps:ravage_hits")==2,
            "reflects_event_and_upstream_hit_separately_despite_hurt_cooldown");
        var transferred=target.getPersistentData().getList("srps:ravage_damage",net.minecraft.nbt.Tag.TAG_DOUBLE);
        h.assertTrue(transferred.size()==2 && Math.abs(transferred.getDouble(0)-.4)<.001 && Math.abs(transferred.getDouble(1)-.4)<.001,
            "transferred_record_contains_both_actual_hits");
        var next=h.spawn(EntityType.COW,3,2,2);
        install(player,node("reply",REPRISAL));
        var spawnProtection=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
        spawnProtection.setAccessible(true);
        spawnProtection.setInt(player,0);
        float health=player.getHealth();
        h.assertTrue(player.hurt(next.damageSources().mobAttack(next),2),"primary_attack_lands");
        double expected=(health-player.getHealth())*.04;
        h.assertTrue(Math.abs(next.getMaxHealth()-next.getHealth()-expected)<.001 && next.getPersistentData().getInt("srps:ravage_hits")==1,
            "real_damage_dispatches_once_and_discards_previous_route_history");
        h.succeed();
    }
    @GameTest(template="empty") public static void directlyConnectedAssimilateCountsRealHits(GameTestHelper h) throws ReflectiveOperationException {
        var player=caster(h);
        h.getLevel().addNewPlayer(player);
        var target=h.spawn(EntityType.COW,2,2,2);
        install(player,node("convert",ASSIMILATE));
        var protection=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
        protection.setAccessible(true);
        protection.setInt(player,0);
        int half=(int)(target.getMaxHealth()/2);
        for(int i=1;i<=half+1;i++) {
            player.invulnerableTime=0;
            h.assertTrue(player.hurt(target.damageSources().mobAttack(target),.25f),"source_can_keep_attacking");
            h.assertTrue(target.getPersistentData().getInt("srps:ravage_hits")==i,"one_layer_per_hit");
            h.assertTrue(Ravage.isVoidranger(target)==(i>half),"strict_threshold_on_direct_route");
        }
        h.assertTrue(target.getTeam()!=null && target.getTeam()==player.getTeam(),"direct_route_binds_team");
        player.invulnerableTime=0;
        h.assertTrue(!player.hurt(target.damageSources().mobAttack(target),.25f),"converted_follower_spares_owner");
        h.getLevel().removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);
        h.succeed();
    }
    @GameTest(template="empty") public static void passiveMobAttacksAndFollows(GameTestHelper h) {
        var player=caster(h);
        var mob=h.spawn(EntityType.COW,2,2,2);
        var prey=h.spawn(EntityType.PIG,2,2,3);
        for(int x=-1;x<=13;x++)for(int z=-1;z<=1;z++)
            h.getLevel().setBlockAndUpdate(mob.blockPosition().offset(x,-1,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        player.setPos(mob.getX()+2,mob.getY(),mob.getZ());
        h.getLevel().addNewPlayer(player);
        Ravage.reflect(player,mob,List.of(new Ravage.Hit(.05)),1,() -> true);
        mob.setNoAi(false);mob.setOnGround(true);mob.tickCount=20;
        Ravage.tick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(mob));
        h.assertTrue(mob.getTarget()==prey && prey.getHealth()<prey.getMaxHealth(),"ravaged_passive_mob_can_damage_prey");
        for(int i=0;i<mob.getMaxHealth()/2;i++)Ravage.reflect(player,mob,List.of(new Ravage.Hit(.05)),1,() -> true);
        h.assertTrue(Ravage.assimilate(mob),"threshold_reached");
        player.setPos(mob.getX()+12,mob.getY(),mob.getZ());
        Ravage.tick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(mob));
        var path=mob.getNavigation().getPath();
        h.assertTrue(mob.getTarget()==null && path!=null && path.getTarget().distSqr(player.blockPosition())<=2,
            "distant_owner_has_follow_priority: "+mob.getTarget()+" / "+(path==null?null:path.getTarget())+" / "+player.blockPosition());
        h.getLevel().removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);
        h.succeed();
    }
    @GameTest(template="empty") public static void assimilatesOnlyBeyondThreshold(GameTestHelper h) {
        var player=caster(h);h.getLevel().addNewPlayer(player);
        var target=h.spawn(EntityType.COW,2,2,2);target.setNoAi(true);
        install(player,node("reply",REPRISAL),node("convert",ASSIMILATE));
        int half=(int)(target.getMaxHealth()/2);
        for(int i=0;i<half;i++)PathAbilityExecution.trigger(player,SrpsTriggers.HURT,target,1);
        h.assertTrue(!Ravage.isVoidranger(target) && target.getPersistentData().getInt("srps:ravage_hits")==half,
            "reprisal_followed_by_assimilate_counts_each_hit_once");
        PathAbilityExecution.trigger(player,SrpsTriggers.HURT,target,1);
        h.assertTrue(Ravage.isVoidranger(target) && target.getTeam()!=null && target.getTeam()==player.getTeam(),"next_hit_converts_and_binds_team");
        var second=h.spawn(EntityType.COW,3,2,2);
        var prey=h.spawn(EntityType.PIG,4,2,2);
        for(int i=0;i<=half;i++)Ravage.reflect(player,second,List.of(new Ravage.Hit(.05)),1,() -> true);
        h.assertTrue(Ravage.assimilate(second),"second_voidranger");
        target.setTarget(second);h.assertTrue(target.getTarget()==null,"no_autonomous_attack_on_voidranger");
        target.setTarget(prey);h.assertTrue(target.getTarget()==prey,"ordinary_target_allowed");
        second.invulnerableTime=0;
        h.assertTrue(second.hurt(player.damageSources().playerAttack(player),1),"owner_actually_hits_the_voidranger");
        target.setTarget(second);h.assertTrue(target.getTarget()==second,"owner_attack_permits_assist");
        h.getLevel().removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);
        h.succeed();
    }
}
