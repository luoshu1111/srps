package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsAttributes;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.*;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;

// 在真实服务端验证通用词条迁移、并行效果与周期恢复。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CommonTalentTests {
    private static ServerPlayer player(GameTestHelper helper,PathType path,int level) {
        var p=FakePlayerFactory.get(helper.getLevel(),new GameProfile(UUID.randomUUID(),"AffixTest"));
        var pos=helper.absolutePos(new BlockPos(2,2,2));p.setPos(pos.getX(),pos.getY(),pos.getZ());helper.getLevel().addNewPlayer(p);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);PathRewards.unlock(p,path);PathData.setLevel(p,path,level);
        PathData.setPathExp(p,path,10000);MainPathManager.select(p,path);return p;
    }
    private static void buy(ServerPlayer p,PathType path,AffixType affix,int tier) {
        for(int i=PathDetectorTalents.unlockedTier(p,path,affix)+1;i<=tier;i++)PathDetectorTalents.purchase(p,path,affix,i);
    }
    private static void reject(Runnable action) {
        try {action.run();throw new AssertionError("Invalid affix request accepted");}catch(IllegalArgumentException expected) {}
    }
    private static void trigger(ServerPlayer p) {
        p.setSprinting(true);PathDetectorTalents.tick(new PlayerTickEvent.Post(p));p.setSprinting(false);
    }
    private static void forcePulse(ServerPlayer p,PathType path) {
        var r=p.getData(SrpsPathData.TALENT_RUNTIME);var next=new EnumMap<PathType,Long>(PathType.class);next.putAll(r.nextPulse());next.put(path,PathRewards.time(p));
        p.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(r.sprintUntil(),r.defenseUntil(),r.blockedDamage(),next,r.foodRemainders(),r.repairs()));
        PathTalentEffects.pulse(p);
    }
    @GameTest(template="empty")
    public static void legacyLoadoutMigratesToPathBaseAffix(GameTestHelper h) {
        var tag=new CompoundTag();var old=new CompoundTag();old.putInt("unlocked",4);var slots=new ListTag();
        for(int value:new int[]{-1,1,-1,-1,-1})slots.add(IntTag.valueOf(value));old.put("slots",slots);tag.put("preservation",old);
        var migrated=PathTalentLoadout.CODEC.parse(NbtOps.INSTANCE,tag).getOrThrow();var entry=migrated.entry(PathType.PRESERVATION);
        h.assertTrue(entry.unlockedAffixes().get(AffixType.DEFENSE)==4 && entry.connections().get(1).affix()==AffixType.DEFENSE
            && entry.connections().get(1).tier()==1,"Legacy defense unlock or lower-tier slot was lost");
        var encoded=PathTalentLoadout.CODEC.encodeStart(NbtOps.INSTANCE,migrated).getOrThrow();
        h.assertTrue(PathTalentLoadout.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().equals(migrated),"New loadout NBT did not round trip");
        var buffer=Unpooled.buffer();try {
            PathTalentLoadout.STREAM_CODEC.encode(buffer,migrated);var synced=PathTalentLoadout.STREAM_CODEC.decode(buffer);
            for(var path:PathType.values())h.assertTrue(synced.entry(path).equals(migrated.entry(path)),"Affix network round trip changed path data");
        }finally {buffer.release();}
        h.succeed();
    }
    @GameTest(template="empty")
    public static void commonAffixValidationAndIndependentSlots(GameTestHelper h) {
        var path=PathType.TRAILBLAZE;var p=player(h,path,20);
        reject(() -> PathDetectorTalents.purchase(p,path,AffixType.DAMAGE,0));
        PathData.setLevel(p,path,30);reject(() -> PathDetectorTalents.install(p,path,0,AffixType.DAMAGE,0));
        double before=PathData.getPathExp(p,path);buy(p,path,AffixType.DAMAGE,2);
        h.assertTrue(PathData.getPathExp(p,path)==before-60,"Common tier prices were not ten, twenty, thirty");
        PathDetectorTalents.install(p,path,0,AffixType.DAMAGE,1);
        reject(() -> PathDetectorTalents.install(p,path,1,AffixType.DAMAGE,0));
        PathData.setLevel(p,path,40);buy(p,path,AffixType.HEALING,2);PathDetectorTalents.install(p,path,1,AffixType.HEALING,2);
        reject(() -> PathDetectorTalents.install(p,path,1,AffixType.DAMAGE,2));
        h.assertTrue(PathDetectorTalents.slot(p,path,0).affix()==AffixType.DAMAGE && PathDetectorTalents.slot(p,path,1).affix()==AffixType.HEALING,
            "Different affixes could not coexist or failed request mutated a slot");
        PathData.setLevel(p,path,20);h.assertTrue(!PathDetectorTalents.hasInstalled(p,path),"Common affix remained usable below thirty");
        h.succeed();
    }
    // @GameTest(template="empty")
    public static void specialtyCapsAndCommonSprintGate(GameTestHelper h) {
        h.assertTrue(PathTalentRules.maxTier(PathType.TRAILBLAZE,AffixType.SPEED)==8
            && PathTalentRules.maxTier(PathType.PRESERVATION,AffixType.SPEED)==2
            && PathTalentRules.maxTier(PathType.PRESERVATION,AffixType.DEFENSE)==4
            && PathTalentRules.maxTier(PathType.TRAILBLAZE,AffixType.DEFENSE)==1,"Specialty caps were flattened into common caps");
        var path=PathType.PRESERVATION;var p=player(h,path,40);buy(p,path,AffixType.SPEED,2);
        reject(() -> PathDetectorTalents.purchase(p,path,AffixType.SPEED,3));
        PathDetectorTalents.install(p,path,0,AffixType.SPEED,2);
        var speed=p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);double walking=speed.getValue();
        PathDetectorTalents.defenseBlocked(p,1);
        h.assertTrue(Math.abs(speed.getValue()-walking)<0.000001,"Defense trigger accelerated walking");
        p.setSprinting(true);double sprint=speed.getValue();PathDetectorTalents.refresh(p);
        h.assertTrue(Math.abs(speed.getValue()-sprint*2)<0.000001,"Common sprint affix failed while sprinting");
        p.setSprinting(false);PathDetectorTalents.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(Math.abs(speed.getValue()-walking)<0.000001,"Common sprint bonus lingered after stopping");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void commonDamageAndHealingUseRealEvents(GameTestHelper h) {
        var path=PathType.TRAILBLAZE;var p=player(h,path,40);
        buy(p,path,AffixType.DAMAGE,2);buy(p,path,AffixType.HEALING,2);
        PathDetectorTalents.install(p,path,0,AffixType.DAMAGE,2);PathDetectorTalents.install(p,path,1,AffixType.HEALING,2);
        p.getAttribute(SrpsAttributes.ATTACK).setBaseValue(1-PathGrowth.total(path,40).attack());p.setHealth(5);
        p.heal(1);h.assertTrue(p.getHealth()==6,"Disconnected detector unexpectedly amplified healing");
        trigger(p);p.heal(2);h.assertTrue(Math.abs(p.getHealth()-8.2)<.00001,"Healing affix did not apply balanced actual healing");
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,3));cow.setNoAi(true);cow.hurt(p.damageSources().playerAttack(p),2);
        h.assertTrue(Math.abs(cow.getHealth()-7.8)<0.00001,"Damage affix was not multiplied after custom attack scaling");
        float health=p.getHealth();forcePulse(p,path);h.assertTrue(p.getHealth()==health,"Healing multiplier generated automatic healing");
        MainPathManager.abandon(p,path);p.heal(1);h.assertTrue(p.getHealth()==health+1,"Inactive healing affix remained effective");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void periodicRepairAndFoodKeepFractionalRemainders(GameTestHelper h) {
        var path=PathType.TRAILBLAZE;var p=player(h,path,100);
        buy(p,path,AffixType.WEAPON_REPAIR,0);buy(p,path,AffixType.ARMOR_REPAIR,0);buy(p,path,AffixType.SHIELD_REPAIR,0);buy(p,path,AffixType.FOOD,1);
        PathDetectorTalents.install(p,path,0,AffixType.WEAPON_REPAIR,0);PathDetectorTalents.install(p,path,1,AffixType.ARMOR_REPAIR,0);
        PathDetectorTalents.install(p,path,2,AffixType.SHIELD_REPAIR,0);PathDetectorTalents.install(p,path,3,AffixType.FOOD,1);
        var sword=new ItemStack(Items.WOODEN_SWORD);sword.setDamageValue(40);p.setItemSlot(EquipmentSlot.MAINHAND,sword);
        var armor=new ItemStack(Items.LEATHER_HELMET);armor.setDamageValue(40);p.setItemSlot(EquipmentSlot.HEAD,armor);
        var shield=new ItemStack(Items.SHIELD);shield.setDamageValue(200);p.setItemSlot(EquipmentSlot.OFFHAND,shield);
        PathData.setImaginaryEnergy(p,100);p.getFoodData().setFoodLevel(0);p.getFoodData().setSaturation(0);trigger(p);
        h.assertTrue(sword.getDamageValue()==40 && p.getFoodData().getFoodLevel()==0,"Periodic recovery applied immediately on trigger");
        for(int i=0;i<10;i++)forcePulse(p,path);
        h.assertTrue(sword.getDamageValue()==40 && armor.getDamageValue()==40 && shield.getDamageValue()==199,"Recovery ignored its balanced fractional rate");
        h.assertTrue(p.getFoodData().getFoodLevel()==2 && p.getFoodData().getSaturationLevel()==0,"Food recovery exceeded rolling limit or added saturation");
        h.assertTrue(Math.abs(PathData.getImaginaryEnergy(p)-94)<.001,"Recovery did not pay for real output");
        PathTalentEffects.pulse(p);h.assertTrue(p.getFoodData().getFoodLevel()==2,"Repeated same-tick pulse restored food twice");
        PathDetectorTalents.uninstall(p,path,0);forcePulse(p,path);h.assertTrue(sword.getDamageValue()==40,"Uninstall did not stop recovery");
        h.succeed();
    }
}
