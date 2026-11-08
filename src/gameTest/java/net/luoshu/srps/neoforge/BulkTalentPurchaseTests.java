package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ChestMenu;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

// 验证跨档累计费用、服务端读条与取消和重复请求原子性。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BulkTalentPurchaseTests {
    private static ServerPlayer player(GameTestHelper h) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"BulkTest"));h.getLevel().addNewPlayer(p);
        PathRewards.unlock(p,PathType.TRAILBLAZE);PathData.setLevel(p,PathType.TRAILBLAZE,40);PathData.setPathExp(p,PathType.TRAILBLAZE,1000);MainPathManager.select(p,PathType.TRAILBLAZE);
        p.containerMenu=ChestMenu.threeRows(1,p.getInventory());
        h.onEachTick(() -> PathTalentPurchases.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p)));return p;
    }
    private static void reject(Runnable action) {try {action.run();throw new AssertionError("Invalid bulk purchase accepted");}catch(IllegalArgumentException expected) {}}
    @GameTest(template="empty") public static void cumulativePricesAreAtomic(GameTestHelper h) {
        var p=player(h);var path=PathType.TRAILBLAZE;
        h.assertTrue(PathDetectorTalents.bulkPrice(p,path,AffixType.SPEED,4)==100,"Free specialty base charged twice");
        h.assertTrue(PathDetectorTalents.bulkPrice(p,path,AffixType.PHASE_STEP,2)==60,"Exclusive cumulative cost incorrect");
        h.assertTrue(PathDetectorTalents.bulkPrice(p,path,AffixType.ARMOR_REPAIR,4)==150,"Common cumulative cost incorrect");
        PathData.setPathExp(p,path,59);reject(() -> PathDetectorTalents.purchaseBulk(p,path,AffixType.PHASE_STEP,2));
        h.assertTrue(PathData.getPathExp(p,path)==59 && PathDetectorTalents.unlockedTier(p,path,AffixType.PHASE_STEP)==-1,"Insufficient bulk purchase partially mutated state");
        PathData.setPathExp(p,path,1000);PathDetectorTalents.purchaseBulk(p,path,AffixType.PHASE_STEP,2);
        h.assertTrue(PathData.getPathExp(p,path)==940 && PathDetectorTalents.unlockedTier(p,path,AffixType.PHASE_STEP)==2,"Bulk purchase failed");
        reject(() -> PathDetectorTalents.purchaseBulk(p,path,AffixType.PHASE_STEP,2));h.assertTrue(PathData.getPathExp(p,path)==940,"Duplicate charged points");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=120) public static void serverCountdownAndReplacementChargeOnce(GameTestHelper h) {
        var p=player(h);var path=PathType.TRAILBLAZE;
        PathTalentPurchases.begin(p,path,AffixType.SPEED,1,"old");PathTalentPurchases.begin(p,path,AffixType.PHASE_STEP,2,"new");
        PathTalentPurchases.cancel(p,"old");
        long start=h.getLevel().getGameTime();
        h.onEachTick(() -> {
            PathTalentPurchases.heartbeat(p,"new");
            PathTalentPurchases.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
            long elapsed=h.getLevel().getGameTime()-start;
            if(elapsed==29)h.assertTrue(PathData.getPathExp(p,path)==1000 && PathDetectorTalents.unlockedTier(p,path,AffixType.PHASE_STEP)==-1,"Charged before thirty ticks");
            if(elapsed==30)h.assertTrue(PathData.getPathExp(p,path)==940 && PathDetectorTalents.unlockedTier(p,path,AffixType.PHASE_STEP)==2,"Did not complete at thirty server ticks");
        });
        h.assertTrue(PathData.getPathExp(p,path)==1000,"Countdown precharged points");
        h.runAtTickTime(40,() -> {
            h.assertTrue(PathData.getPathExp(p,path)==940 && PathDetectorTalents.unlockedTier(p,path,AffixType.PHASE_STEP)==2 && PathDetectorTalents.unlockedTier(p,path,AffixType.SPEED)==0,"Replacement charged wrong cumulative amount or stale cancellation killed new target");h.succeed();
        });
    }

    @GameTest(template="empty",timeoutTicks=120) public static void cancellationAndMenuClosureNeverCharge(GameTestHelper h) {
        var p=player(h);var path=PathType.TRAILBLAZE;PathTalentPurchases.begin(p,path,AffixType.PHASE_STEP,2);PathTalentPurchases.cancel(p);
        h.runAtTickTime(10,() -> {PathTalentPurchases.begin(p,path,AffixType.SPEED,4);p.containerMenu=p.inventoryMenu;});
        h.runAtTickTime(90,() -> {
            h.assertTrue(PathData.getPathExp(p,path)==1000 && PathDetectorTalents.unlockedTier(p,path,AffixType.PHASE_STEP)==-1 && PathDetectorTalents.unlockedTier(p,path,AffixType.SPEED)==0,"Cancelled/closed purchase charged points");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=120) public static void balanceAndOwnedTierChangesAbortPending(GameTestHelper h) {
        var p=player(h);var path=PathType.TRAILBLAZE;PathTalentPurchases.begin(p,path,AffixType.PHASE_STEP,2,"balance");
        h.onEachTick(() -> PathTalentPurchases.heartbeat(p,"balance"));
        h.runAtTickTime(15,() -> PathData.setPathExp(p,path,0));
        h.runAtTickTime(35,() -> {
            h.assertTrue(PathDetectorTalents.unlockedTier(p,path,AffixType.PHASE_STEP)==-1,"Pending purchased after balance dropped");
            PathData.setPathExp(p,path,1000);PathTalentPurchases.begin(p,path,AffixType.PHASE_STEP,2,"balance");
            PathDetectorTalents.purchase(p,path,AffixType.PHASE_STEP,0);
        });
        h.runAtTickTime(110,() -> {
            h.assertTrue(PathData.getPathExp(p,path)==990 && PathDetectorTalents.unlockedTier(p,path,AffixType.PHASE_STEP)==0,"Stale pending charged after another purchase changed ownership");h.succeed();
        });
    }

    @GameTest(template="empty",timeoutTicks=70) public static void lostHeartbeatAndReleaseCancelWithoutCharge(GameTestHelper h) {
        var p=player(h);var path=PathType.TRAILBLAZE;PathTalentPurchases.begin(p,path,AffixType.PHASE_STEP,2,"lost");
        h.runAtTickTime(12,() -> {PathTalentPurchases.heartbeat(p,"lost");h.assertTrue(PathTalentPurchases.progress(p,path,AffixType.PHASE_STEP,2)==0,"Late heartbeat revived expired hold");PathTalentPurchases.begin(p,path,AffixType.PHASE_STEP,2,"release");});
        h.runAtTickTime(16,() -> PathTalentPurchases.cancel(p,"release"));
        h.runAtTickTime(50,() -> {h.assertTrue(PathData.getPathExp(p,path)==1000 && PathDetectorTalents.unlockedTier(p,path,AffixType.PHASE_STEP)==-1,"Release or heartbeat expiry charged points");h.succeed();});
    }

}
