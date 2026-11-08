package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;

// 验证新增命途的双专长、独立触发窗口和配置持久化。
// @GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExtendedDetectorTests {
    private static ServerPlayer player(GameTestHelper h,PathType path,int level) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"DetectorTest"));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        PathRewards.unlock(p,path);PathData.setLevel(p,path,level);PathData.setPathExp(p,path,1000);
        MainPathManager.select(p,path);return p;
    }
    private static void reject(Runnable action) {
        try {action.run();throw new AssertionError("Invalid detector action accepted");}catch(IllegalArgumentException expected) {}
    }
    @GameTest(template="empty")
    public static void dualSpecialtiesShareOneLevelTwentySlot(GameTestHelper h) {
        for(var path:List.of(PathType.DESTRUCTION,PathType.PROPAGATION,PathType.VORACITY)) {
            var p=player(h,path,20);var specialties=PathTalentRules.specialtyAffixes(path);
            h.assertTrue(specialties.size()==2,"Dual specialty missing");
            for(var affix:specialties) {
                h.assertTrue(PathDetectorTalents.unlockedTier(p,path,affix)==0 && PathTalentRules.requiredLevel(path,affix)==20,"Second specialty was not free at twenty");
                PathDetectorTalents.install(p,path,0,affix,0);
                h.assertTrue(PathDetectorTalents.slot(p,path,0).affix()==affix,"Base specialty could not be installed");
                reject(() -> PathDetectorTalents.install(p,path,1,affix,0));
                PathDetectorTalents.purchase(p,path,affix,1);
            }
            h.assertTrue(PathData.getPathExp(p,path)==980,"Dual base tiers or first upgrades charged incorrectly");
            h.assertTrue(PathTalentRules.slotCount(20)==1,"Second specialty granted an extra slot");
            reject(() -> PathDetectorTalents.purchase(p,path,AffixType.FOOD,0));
            PathData.setLevel(p,path,30);PathDetectorTalents.purchase(p,path,AffixType.FOOD,0);
            h.assertTrue(PathData.getPathExp(p,path)==970,"Common first tier price changed");
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void newSpecialtyCapsAndRoundTrips(GameTestHelper h) {
        h.assertTrue(PathTalentRules.maxTier(PathType.HUNT,AffixType.DAMAGE)==6
            && PathTalentRules.maxTier(PathType.ABUNDANCE,AffixType.HEALING)==6
            && PathTalentRules.maxTier(PathType.DESTRUCTION,AffixType.HEALING)==4
            && PathTalentRules.maxTier(PathType.PROPAGATION,AffixType.DEFENSE)==2,"New specialty caps are wrong");
        h.assertTrue(PathTalentRules.maxTier(PathType.HUNT,AffixType.DEFENSE)==1
            && PathTalentRules.maxTier(PathType.HUNT,AffixType.HEALING)==2
            && !PathTalentRules.supported(PathType.NIHILITY) && !PathTalentRules.supported(PathType.ELATION),"Common caps or deferred paths changed");
        var p=player(h,PathType.DESTRUCTION,20);
        for(int tier=1;tier<=4;tier++)PathDetectorTalents.purchase(p,PathType.DESTRUCTION,AffixType.HEALING,tier);
        reject(() -> PathDetectorTalents.purchase(p,PathType.DESTRUCTION,AffixType.HEALING,5));
        PathDetectorTalents.install(p,PathType.DESTRUCTION,0,AffixType.HEALING,2);
        var value=p.getData(SrpsPathData.TALENTS);
        var nbt=PathTalentLoadout.CODEC.encodeStart(NbtOps.INSTANCE,value).getOrThrow();
        h.assertTrue(PathTalentLoadout.CODEC.parse(NbtOps.INSTANCE,nbt).getOrThrow().equals(value),"Dual specialty NBT roundtrip failed");
        var buffer=Unpooled.buffer();try {
            PathTalentLoadout.STREAM_CODEC.encode(buffer,value);var restored=PathTalentLoadout.STREAM_CODEC.decode(buffer);
            for(var path:PathType.values())h.assertTrue(restored.entry(path).equals(value.entry(path)),"Dual specialty network roundtrip failed");
        }finally {buffer.release();}
        h.succeed();
    }
    @GameTest(template="empty")
    public static void detectedWindowsStayPathLocalAndSurvivePulses(GameTestHelper h) {
        for(var path:List.of(PathType.HUNT,PathType.ABUNDANCE,PathType.DESTRUCTION,PathType.PROPAGATION,PathType.VORACITY)) {
            var p=player(h,path,30);PathTalentDurationUpgrades.purchase(p,path,20);
            PathDetectorTalents.purchase(p,path,AffixType.FOOD,0);PathDetectorTalents.install(p,path,0,AffixType.FOOD,0);
            PathDetectorTalents.detected(p,path);
            h.assertTrue(PathDetectorTalents.remainingTicks(p,path)==300,"Generic detector did not use purchased duration");
            var r=p.getData(SrpsPathData.TALENT_RUNTIME);long deadline=r.until(path);
            for(var other:PathType.values())if(other!=path)h.assertTrue(r.until(other)==0,"Detector window leaked to another path");
            p.getFoodData().setFoodLevel(10);
            p.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(r.sprintUntil(),r.defenseUntil(),r.blockedDamage(),
                Map.of(path,PathRewards.time(p)),r.foodRemainders(),r.repairs(),r.untils()));
            PathTalentEffects.pulse(p);
            h.assertTrue(p.getFoodData().getFoodLevel()==11 && p.getData(SrpsPathData.TALENT_RUNTIME).until(path)==deadline,"Pulse lost generic detector window");
            MainPathManager.abandon(p,path);PathDetectorTalents.refresh(p);
            h.assertTrue(PathDetectorTalents.remainingTicks(p,path)==0,"Abandon kept detector active");
        }
        h.succeed();
    }
    @GameTest(template="empty")
    public static void destructionRefreshesOnlyWhileHealthIsMissing(GameTestHelper h) {
        var path=PathType.DESTRUCTION;var p=player(h,path,20);
        PathDetectorTalents.install(p,path,0,AffixType.DAMAGE,0);p.setHealth(p.getMaxHealth());
        PathDetectorTalents.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(PathDetectorTalents.remainingTicks(p,path)==0,"Full health triggered destruction detector");
        p.setHealth(p.getMaxHealth()-1);PathDetectorTalents.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(PathDetectorTalents.remainingTicks(p,path)==200,"Missing health failed to refresh detection");
        p.setHealth(p.getMaxHealth());PathDetectorTalents.clearRuntime(p,path);PathDetectorTalents.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(PathDetectorTalents.remainingTicks(p,path)==0,"Full health continued refreshing detection");
        h.succeed();
    }
}
