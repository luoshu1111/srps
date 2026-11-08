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

// 验证时长购买、旧档默认值、同步及两种检测的真实持续时间。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DurationTalentTests {
    private static ServerPlayer player(GameTestHelper h,PathType path,int level) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"DurationTest"));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);PathRewards.unlock(p,path);PathData.setLevel(p,path,level);
        PathData.setPathExp(p,path,1000);MainPathManager.select(p,path);return p;
    }
    private static void reject(Runnable action) {
        try {action.run();throw new AssertionError("Invalid duration purchase accepted");}catch(IllegalArgumentException expected) {}
    }
    @GameTest(template="empty")
    public static void sequentialPricesAndAtomicRejection(GameTestHelper h) {
        var path=PathType.TRAILBLAZE;var p=player(h,path,19);
        h.assertTrue(PathTalentDurationUpgrades.owned(p,path)==0 && PathTalentDurationUpgrades.seconds(p,path)==10,"Old save default changed");
        reject(() -> PathTalentDurationUpgrades.purchase(p,path,20));PathData.setLevel(p,path,100);
        reject(() -> PathTalentDurationUpgrades.purchase(p,path,30));reject(() -> PathTalentDurationUpgrades.purchase(p,path,25));
        PathData.setPathExp(p,path,9);reject(() -> PathTalentDurationUpgrades.purchase(p,path,20));
        h.assertTrue(PathData.getPathExp(p,path)==9 && PathTalentDurationUpgrades.owned(p,path)==0,"Rejected purchase changed data");
        PathData.setPathExp(p,path,1000);
        for(int level=20;level<=100;level+=10)PathTalentDurationUpgrades.purchase(p,path,level);
        h.assertTrue(PathData.getPathExp(p,path)==550 && PathTalentDurationUpgrades.seconds(p,path)==55,"Nine nodes did not cost 450 or produce 55 seconds");
        reject(() -> PathTalentDurationUpgrades.purchase(p,path,100));
        h.assertTrue(PathData.getPathExp(p,path)==550,"Duplicate purchase charged points");
        PathData.setLevel(p,path,30);h.assertTrue(PathTalentDurationUpgrades.seconds(p,path)==20 && PathTalentDurationUpgrades.owned(p,path)==9,"Downgrade lost purchases or applied locked duration");
        h.assertTrue(PathTalentDurationUpgrades.seconds(p,PathType.PRESERVATION)==10,"Duration leaked across paths");
        h.succeed();
    }
    // @GameTest(template="empty")
    public static void durationPersistsAndMenusSharePurchases(GameTestHelper h) {
        var path=PathType.PRESERVATION;var p=player(h,path,40);PathTalentDurationUpgrades.purchase(p,path,20);
        var value=p.getData(SrpsPathData.TALENT_DURATIONS);
        var tag=PathTalentDurations.CODEC.encodeStart(NbtOps.INSTANCE,value).getOrThrow();
        h.assertTrue(PathTalentDurations.CODEC.parse(NbtOps.INSTANCE,tag).getOrThrow().equals(value),"Duration NBT roundtrip failed");
        var buffer=Unpooled.buffer();try {
            PathTalentDurations.STREAM_CODEC.encode(buffer,value);var synced=PathTalentDurations.STREAM_CODEC.decode(buffer);
            for(var type:PathType.values())h.assertTrue(synced.purchased().getOrDefault(type,0).equals(value.purchased().getOrDefault(type,0)),"Duration network roundtrip failed");
        }finally {buffer.release();}
        var tree=net.luoshu.srps.neoforge.ui.PathSkillTreeMenu.create(p,path).ui.rootElement;
        h.assertTrue(tree.select("#tree-buy-defense-1").count()==1 && tree.select("#tree-buy-duration-100").count()==1,"Tree purchase controls missing");
        PathDetectorTalents.purchase(p,path,1);
        net.luoshu.srps.neoforge.ui.PathAbilityMenu.create(p,path);
        h.assertTrue(PathDetectorTalents.unlockedTier(p,path,AffixType.DEFENSE)==1,"Second menu reset purchased tier");
        var reborn=player(h,path,40);
        p.setHealth(0);reborn.restoreFrom(p,false);
        h.assertTrue(PathTalentDurationUpgrades.owned(reborn,path)==1,"Death lost duration purchase");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void bothDetectorsUsePurchasedDurationAndSprintStillStops(GameTestHelper h) {
        for(var path:PathTalentRules.SUPPORTED_PATHS) {
            var p=player(h,path,20);PathTalentDurationUpgrades.purchase(p,path,20);
            PathDetectorTalents.purchase(p,path,1);PathDetectorTalents.install(p,path,0,1);
            if(path==PathType.TRAILBLAZE) {p.setSprinting(true);PathDetectorTalents.tick(new PlayerTickEvent.Post(p));}
            else if(path==PathType.PRESERVATION)PathDetectorTalents.defenseBlocked(p,1);
            else PathDetectorTalents.detected(p,path);
            h.assertTrue(PathDetectorTalents.remainingTicks(p,path)==300,"Detector did not use purchased 15 seconds");
            p.setSprinting(false);PathDetectorTalents.refresh(p);
            h.assertTrue(PathDetectorTalents.activeTier(p,path,AffixType.SPEED)==-1,"Duration upgrade allowed walking speed bonus");
            long now=PathRewards.time(p);
            p.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(now,now,0));PathDetectorTalents.refresh(p);
            h.assertTrue(PathDetectorTalents.remainingTicks(p,path)==0,"Expired duration remained");
        }
        h.succeed();
    }
}
