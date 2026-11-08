package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents;
import net.luoshu.srps.neoforge.path.hunt.HuntTalents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 验证真实伤害来源、逐目标命中计数及追猎标记的完整生命周期。
// @GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HuntTalentTests {
    private static ServerPlayer player(GameTestHelper h,int level) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"HuntTest")) {
            @Override public boolean isInvulnerableTo(DamageSource source) {return false;}
            @Override public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other) {return true;}
        };
        try {
            var protection=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");protection.setAccessible(true);protection.setInt(p,0);
        } catch(ReflectiveOperationException exception) {throw new AssertionError("Could not clear test player spawn protection",exception);}
        var pos=h.absolutePos(new BlockPos(2,2,2));p.setPos(pos.getX(),pos.getY(),pos.getZ());h.getLevel().addNewPlayer(p);
        p.setGameMode(GameType.SURVIVAL);PathRewards.unlock(p,PathType.HUNT);PathData.setLevel(p,PathType.HUNT,level);
        PathData.setPathExp(p,PathType.HUNT,1000);MainPathManager.select(p,PathType.HUNT);return p;
    }
    private static void hurt(LivingEntity victim,DamageSource source) {
        victim.invulnerableTime=0;
        float before=victim.getHealth();
        if(!victim.hurt(source,.25f) || victim.getHealth()>=before)
            throw new AssertionError("Expected actual health loss for "+victim.getType()+" from "+source.getMsgId());
    }
    @GameTest(template="empty")
    public static void outgoingAndIncomingCountersArePerTarget(GameTestHelper h) {
        var p=player(h,10);var a=h.spawn(EntityType.COW,new BlockPos(3,2,3));a.setNoAi(true);
        var b=h.spawn(EntityType.COW,new BlockPos(4,2,3));b.setNoAi(true);
        var enemy=h.spawn(EntityType.COW,new BlockPos(5,2,3));enemy.setNoAi(true);
        hurt(a,p.damageSources().playerAttack(p));hurt(a,p.damageSources().playerAttack(p));hurt(b,p.damageSources().playerAttack(p));
        hurt(p,p.damageSources().mobAttack(enemy));hurt(p,p.damageSources().mobAttack(enemy));
        h.assertTrue(HuntTalents.markedTargets(p).isEmpty(),"Different targets or incoming/outgoing hits shared counters");
        hurt(a,p.damageSources().playerAttack(p));hurt(p,p.damageSources().mobAttack(enemy));
        hurt(b,p.damageSources().playerAttack(p));hurt(b,p.damageSources().playerAttack(p));
        h.assertTrue(HuntTalents.markedTargets(p).size()==3,"Three independent enemies were not marked together");
        a.discard();h.assertTrue(!HuntTalents.markedTargets(p).containsKey(a.getUUID()),"Removed target retained a mark");
        MainPathManager.abandon(p,PathType.HUNT);
        h.assertTrue(HuntTalents.markedTargets(p).isEmpty(),"Leaving Hunt retained marks");h.succeed();
    }
    @GameTest(template="empty")
    public static void actualDamageUsesOwnerAndRejectsEnvironmentAndSelf(GameTestHelper h) {
        var p=player(h,20);var target=h.spawn(EntityType.COW,new BlockPos(3,2,3));target.setNoAi(true);
        PathDetectorTalents.purchase(p,PathType.HUNT,AffixType.DAMAGE,1);
        PathDetectorTalents.install(p,PathType.HUNT,0,AffixType.DAMAGE,1);
        hurt(target,target.damageSources().generic());hurt(p,p.damageSources().generic());hurt(p,p.damageSources().playerAttack(p));
        h.assertTrue(HuntTalents.markedTargets(p).isEmpty() && PathDetectorTalents.remainingTicks(p,PathType.HUNT)==0,
            "Environment or self damage triggered Hunt");
        var projectile=h.spawn(EntityType.ARROW,new BlockPos(4,2,3));
        var source=new DamageSource(p.damageSources().playerAttack(p).typeHolder(),projectile,p);
        hurt(target,source);
        h.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.HUNT)>0,"Player-owned indirect damage failed to trigger Hunt");
        int count=HuntTalents.markedTargets(p).size();target.invulnerableTime=0;target.hurt(source,0);
        h.assertTrue(HuntTalents.markedTargets(p).size()==count,"Zero damage created a mark");
        PathData.setLevel(p,PathType.HUNT,9);hurt(target,source);hurt(target,source);hurt(target,source);
        h.assertTrue(HuntTalents.markedTargets(p).isEmpty(),"Below-level hunter obtained marks");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=1450)
    public static void hitWindowResetsAndSixtySecondMarksExpire(GameTestHelper h) {
        var p=player(h,10);var target=h.spawn(EntityType.COW,new BlockPos(3,2,3));target.setNoAi(true);
        hurt(target,p.damageSources().playerAttack(p));hurt(target,p.damageSources().playerAttack(p));
        h.runAfterDelay(HuntTalents.HIT_WINDOW_TICKS,() -> {
            hurt(target,p.damageSources().playerAttack(p));
            h.assertTrue(HuntTalents.markedTargets(p).isEmpty(),"Ten-second inactivity did not clear the hit streak");
            hurt(target,p.damageSources().playerAttack(p));hurt(target,p.damageSources().playerAttack(p));
            long until=HuntTalents.markedTargets(p).getOrDefault(target.getUUID(),0L);
            h.assertTrue(until-PathRewards.time(p)==HuntTalents.MARK_DURATION_TICKS,"Mark duration is not sixty seconds");
        });
        h.runAfterDelay(HuntTalents.HIT_WINDOW_TICKS+HuntTalents.MARK_DURATION_TICKS-1,() ->
            h.assertTrue(HuntTalents.markedTargets(p).containsKey(target.getUUID()),"Mark expired before sixty seconds"));
        h.runAfterDelay(HuntTalents.HIT_WINDOW_TICKS+HuntTalents.MARK_DURATION_TICKS,() -> {
            h.assertTrue(HuntTalents.markedTargets(p).isEmpty(),"Expired mark remained visible");h.succeed();
        });
    }
}
