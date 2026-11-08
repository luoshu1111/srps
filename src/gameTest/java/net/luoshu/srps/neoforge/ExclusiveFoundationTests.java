package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

// 验证专有词条权限、共享接口、旧档迁移及资源边界。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExclusiveFoundationTests {
    private static ServerPlayer player(GameTestHelper h,PathType path,int level) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"ExclusiveTest"));
        h.getLevel().addNewPlayer(p);p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        PathRewards.unlock(p,path);PathData.setLevel(p,path,level);PathData.setPathExp(p,path,10000);
        MainPathManager.select(p,path);return p;
    }
    private static void reject(Runnable action) {
        try {action.run();throw new AssertionError("Invalid exclusive operation accepted");}catch(IllegalArgumentException expected) {}
    }
    @GameTest(template="empty")
    public static void exclusivePermissionsPricesAndSharedSlots(GameTestHelper h) {
        var path=PathType.TRAILBLAZE;var p=player(h,path,39);
        reject(() -> PathDetectorTalents.purchase(p,path,AffixType.PHASE_STEP,0));
        PathData.setLevel(p,path,40);
        reject(() -> PathDetectorTalents.purchase(p,path,AffixType.ARMOR_BURST,0));
        reject(() -> PathDetectorTalents.install(p,path,0,AffixType.PHASE_STEP,0));
        reject(() -> PathDetectorTalents.purchase(p,path,AffixType.PHASE_STEP,1));
        PathData.setPathExp(p,path,0);reject(() -> PathDetectorTalents.purchase(p,path,AffixType.PHASE_STEP,0));
        PathData.setPathExp(p,path,10000);double points=PathData.getPathExp(p,path);
        for(int tier=0;tier<3;tier++)PathDetectorTalents.purchase(p,path,AffixType.PHASE_STEP,tier);
        h.assertTrue(PathData.getPathExp(p,path)==points-60,"Exclusive 3-level costs changed");
        PathDetectorTalents.install(p,path,0,AffixType.SPEED,0);
        PathDetectorTalents.install(p,path,1,AffixType.PHASE_STEP,2);
        reject(() -> PathDetectorTalents.install(p,path,2,AffixType.PHASE_STEP,0));
        reject(() -> PathDetectorTalents.install(p,path,0,AffixType.PHASE_STEP,1));
        h.assertTrue(ExclusiveTalents.level(p,AffixType.PHASE_STEP)==3 && ExclusiveTalents.activeLevel(p,AffixType.PHASE_STEP)==0,"Level and detector activation were conflated");
        PathDetectorTalents.detected(p,path);
        h.assertTrue(ExclusiveTalents.activeLevel(p,AffixType.PHASE_STEP)==3,"Exclusive-only detection was lost");
        PathData.setLevel(p,path,39);h.assertTrue(ExclusiveTalents.level(p,AffixType.PHASE_STEP)==0,"Exclusive survived level gate");
        PathData.setLevel(p,path,40);MainPathManager.abandon(p,path);
        h.assertTrue(ExclusiveTalents.level(p,AffixType.PHASE_STEP)==0,"Exclusive survived inactive path");
        h.assertTrue(PathDetectorTalents.availableAffixes(path).size()==8 && PathDetectorTalents.slotCount(40)==2,"Exclusive expanded common library or slot count");
        h.assertTrue(PathDetectorTalents.price(PathType.ABUNDANCE,AffixType.GROWTH,9)==55
            && PathDetectorTalents.price(PathType.HUNT,AffixType.ARROW_REFUND,0)==10
            && PathDetectorTalents.price(PathType.PRESERVATION,AffixType.ARMOR_BURST,9)==55,"Exclusive price schedule changed");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void energySpendingAndSecondaryGuardStaySeparate(GameTestHelper h) {
        var path=PathType.HUNT;var p=player(h,path,40);double points=PathData.getPathExp(p,path);
        PathData.setMaxImaginaryEnergy(p,100);PathData.setImaginaryEnergy(p,5);
        h.assertTrue(!ExclusiveTalents.spend(p,6) && PathData.getImaginaryEnergy(p)==5,"Insufficient energy was spent");
        h.assertTrue(ExclusiveTalents.spend(p,2.5) && PathData.getImaginaryEnergy(p)==2.5,"Energy cost not deducted");
        h.assertTrue(PathData.getPathExp(p,path)==points,"Runtime cost consumed path points");
        h.assertTrue(!ExclusiveTalents.spend(p,Double.NaN) && !ExclusiveTalents.spend(p,-1),"Invalid energy amount accepted");
        ExclusiveTalents.secondary(() -> {h.assertTrue(ExclusiveTalents.isSecondary(),"Secondary guard absent");ExclusiveTalents.secondary(() -> {});h.assertTrue(ExclusiveTalents.isSecondary(),"Nested guard reset parent");});
        h.assertTrue(!ExclusiveTalents.isSecondary(),"Secondary guard leaked");h.succeed();
    }
    @GameTest(template="empty")
    public static void oldAndExclusiveLoadoutsRoundTrip(GameTestHelper h) {
        var old=new CompoundTag();var legacy=new CompoundTag();legacy.putInt("unlocked",0);var slots=new ListTag();
        for(int i=0;i<5;i++)slots.add(IntTag.valueOf(-1));legacy.put("slots",slots);old.put("trailblaze",legacy);
        var loadout=PathTalentLoadout.CODEC.parse(NbtOps.INSTANCE,old).getOrThrow();
        var path=PathType.PRESERVATION;loadout=loadout.with(path,loadout.entry(path).withUnlocked(AffixType.ARMOR_BURST,9).withSlot(1,new PathTalentLoadout.Slot(AffixType.ARMOR_BURST,9)));
        var encoded=PathTalentLoadout.CODEC.encodeStart(NbtOps.INSTANCE,loadout).getOrThrow();
        h.assertTrue(PathTalentLoadout.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().equals(loadout),"Exclusive NBT failed round trip");
        var buffer=Unpooled.buffer();try {
            PathTalentLoadout.STREAM_CODEC.encode(buffer,loadout);var synced=PathTalentLoadout.STREAM_CODEC.decode(buffer);
            for(var type:PathType.values())h.assertTrue(synced.entry(type).equals(loadout.entry(type)),"Exclusive sync failed round trip");
        }finally {buffer.release();}
        h.succeed();
    }
}
