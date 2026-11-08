package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.luoshu.srps.neoforge.initial.SrpsAttributes;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.path.hunt.HuntExclusiveTalents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 通过实际受伤和弓箭飞行验证专有修复、返还以及反伤边界。
// @GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CombatExclusiveTalentTests {
    private static ServerPlayer player(GameTestHelper h,PathType path) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"ExclusiveCombat")) {
            @Override public boolean isInvulnerableTo(DamageSource source) {return false;}
            @Override public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other) {return true;}
        };
        try {
            var field=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");field.setAccessible(true);field.setInt(p,0);
        } catch(ReflectiveOperationException exception) {throw new AssertionError(exception);}
        var pos=h.absolutePos(new BlockPos(2,2,2));p.setPos(pos.getX(),pos.getY(),pos.getZ());h.getLevel().addNewPlayer(p);
        p.setGameMode(GameType.SURVIVAL);PathRewards.unlock(p,path);PathData.setLevel(p,path,100);
        PathData.setPathExp(p,path,10000);MainPathManager.select(p,path);
        PathData.setImaginaryEnergy(p,PathData.getMaxImaginaryEnergy(p));
        p.getAttribute(SrpsAttributes.ATTACK).removeModifiers();p.getAttribute(SrpsAttributes.ATTACK).setBaseValue(1);
        p.getAttribute(SrpsAttributes.DEFENSE).removeModifiers();p.getAttribute(SrpsAttributes.DEFENSE).setBaseValue(0);
        p.getAttribute(SrpsAttributes.ENERGY_RECOVERY).removeModifiers();p.getAttribute(SrpsAttributes.ENERGY_RECOVERY).setBaseValue(0);
        p.setHealth(p.getMaxHealth());return p;
    }
    private static void install(ServerPlayer p,PathType path,int slot,AffixType affix,int level) {
        for(int tier=PathDetectorTalents.unlockedTier(p,path,affix)+1;tier<level;tier++)PathDetectorTalents.purchase(p,path,affix,tier);
        PathDetectorTalents.install(p,path,slot,affix,level-1);
    }
    private static void hurt(LivingEntity target,DamageSource source,float damage) {
        target.invulnerableTime=0;float before=target.getHealth();
        if(!target.hurt(source,damage) || target.getHealth()>=before)throw new AssertionError("Hit did not cause actual health loss");
    }
    private static void neutralCombat(ServerPlayer player) {
        player.getAttribute(SrpsAttributes.ATTACK).removeModifiers();player.getAttribute(SrpsAttributes.ATTACK).setBaseValue(1);
        player.getAttribute(SrpsAttributes.DEFENSE).removeModifiers();player.getAttribute(SrpsAttributes.DEFENSE).setBaseValue(0);
    }
    @GameTest(template="empty") public static void independentDefenseRepairsArmorAndBothShields(GameTestHelper h) {
        var p=player(h,PathType.PRESERVATION);
        install(p,PathType.PRESERVATION,0,AffixType.ARMOR_BURST,1);install(p,PathType.PRESERVATION,1,AffixType.SHIELD_BURST,1);
        var helmet=new ItemStack(Items.DIAMOND_HELMET);helmet.setDamageValue(200);p.setItemSlot(EquipmentSlot.HEAD,helmet);
        var shield=new ItemStack(Items.SHIELD);shield.setDamageValue(200);p.setItemInHand(InteractionHand.MAIN_HAND,shield);
        var offhand=new ItemStack(Items.SHIELD);offhand.setDamageValue(200);p.setItemInHand(InteractionHand.OFF_HAND,offhand);
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,3));cow.setNoAi(true);
        neutralCombat(p);double before=PathData.getImaginaryEnergy(p);
        h.assertTrue(p.getAttributeValue(SrpsAttributes.DEFENSE)==0,"Zero-defense fixture retained growth modifier");
        hurt(p,p.damageSources().mobAttack(cow),1);
        h.assertTrue(shield.getDamageValue()==200 && offhand.getDamageValue()==200 && PathData.getImaginaryEnergy(p)==before,
            "Vanilla armor reduction triggered independent defense repair: shields="+shield.getDamageValue()+"/"+offhand.getDamageValue()+", energy="+before+" -> "+PathData.getImaginaryEnergy(p));
        p.getAttribute(SrpsAttributes.DEFENSE).setBaseValue(1000);double energy=PathData.getImaginaryEnergy(p);
        hurt(p,p.damageSources().mobAttack(cow),1);
        h.assertTrue(helmet.getDamageValue()<200 && shield.getDamageValue()==167 && offhand.getDamageValue()==167,
            "Actual independent defense failed to repair armor and both shields: helmet="+helmet.getDamageValue()+", shields="+shield.getDamageValue()+"/"+offhand.getDamageValue());
        h.assertTrue(PathData.getImaginaryEnergy(p)<energy,"Successful instant repairs consumed no energy");h.succeed();
    }
    @GameTest(template="empty") public static void actualMeleeRepairsOnlyUsedWeaponAndNeedsEnergy(GameTestHelper h) {
        var p=player(h,PathType.HUNT);install(p,PathType.HUNT,0,AffixType.WEAPON_BURST,1);
        var used=new ItemStack(Items.DIAMOND_SWORD);used.setDamageValue(300);p.setItemInHand(InteractionHand.MAIN_HAND,used);
        var other=new ItemStack(Items.DIAMOND_AXE);other.setDamageValue(300);p.setItemInHand(InteractionHand.OFF_HAND,other);
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,3));cow.setNoAi(true);
        hurt(cow,p.damageSources().playerAttack(p),1);
        h.assertTrue(used.getDamageValue()==144 && other.getDamageValue()==300,"Melee repaired the wrong weapon or wrong percentage");
        PathData.setImaginaryEnergy(p,0);hurt(cow,p.damageSources().playerAttack(p),1);
        h.assertTrue(used.getDamageValue()==144,"Insufficient energy still repaired a weapon");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=40) public static void firedBowSurvivesHandSwitchAndRefundsTippedAmmo(GameTestHelper h) {
        var p=player(h,PathType.HUNT);install(p,PathType.HUNT,0,AffixType.WEAPON_BURST,1);
        install(p,PathType.HUNT,1,AffixType.ARROW_REFUND,1);
        var bow=new ItemStack(Items.BOW);bow.setDamageValue(200);p.setItemInHand(InteractionHand.MAIN_HAND,bow);
        var ammo=new ItemStack(Items.TIPPED_ARROW,2);ammo.set(DataComponents.POTION_CONTENTS,new PotionContents(Potions.POISON));p.getInventory().add(ammo);
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,4));cow.setNoAi(true);
        ((BowItem)Items.BOW).releaseUsing(bow,h.getLevel(),p,71980);
        var arrows=h.getLevel().getEntitiesOfClass(AbstractArrow.class,p.getBoundingBox().inflate(10),a -> a.getOwner()==p);
        h.assertTrue(arrows.size()==1 && p.getInventory().countItem(Items.TIPPED_ARROW)==1,"Real bow launch did not consume exactly one arrow");
        var arrow=arrows.getFirst();arrow.setNoGravity(true);arrow.setPos(cow.getX(),cow.getY()+.6,cow.getZ()-2);arrow.setDeltaMovement(0,0,1);
        var swapped=new ItemStack(Items.DIAMOND_SWORD);swapped.setDamageValue(100);p.setItemInHand(InteractionHand.MAIN_HAND,swapped);
        h.runAfterDelay(5,() -> {
            h.assertTrue(cow.getHealth()<cow.getMaxHealth(),"Projectile failed to hit a real target");
            h.assertTrue(bow.getDamageValue()==163 && swapped.getDamageValue()==100,"Delayed hit repaired the switched weapon instead of fired bow");
            h.assertTrue(p.getInventory().countItem(Items.TIPPED_ARROW)==2 && arrow.pickup==AbstractArrow.Pickup.DISALLOWED,
                "First consumed-arrow hit did not refund exactly once and disable pickup");
            int poison=0;for(var stack:p.getInventory().items)if(stack.is(Items.TIPPED_ARROW) && stack.get(DataComponents.POTION_CONTENTS).equals(new PotionContents(Potions.POISON)))poison+=stack.getCount();
            h.assertTrue(poison==2,"Returned tipped arrow lost potion component data");h.succeed();
        });
    }
    @GameTest(template="empty") public static void actualHealthLossReflectsWithoutRecursing(GameTestHelper h) {
        var p=player(h,PathType.DESTRUCTION);install(p,PathType.DESTRUCTION,0,AffixType.THORNS,5);
        var other=player(h,PathType.DESTRUCTION);install(other,PathType.DESTRUCTION,0,AffixType.THORNS,5);
        neutralCombat(p);neutralCombat(other);
        float before=p.getHealth(),enemyBefore=other.getHealth();
        hurt(p,p.damageSources().playerAttack(other),2);
        float actualLoss=before-p.getHealth(),reflectedLoss=enemyBefore-other.getHealth();
        h.assertTrue(Math.abs(actualLoss-2)<.001 && Math.abs(reflectedLoss-actualLoss*.5f)<.001,
            "Reflection used incoming damage incorrectly, was attack-amplified, or recursively reflected again: victim loss="+actualLoss+", attacker loss="+reflectedLoss);
        var absorbing=player(h,PathType.DESTRUCTION);install(absorbing,PathType.DESTRUCTION,0,AffixType.THORNS,5);neutralCombat(absorbing);
        absorbing.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(10);absorbing.setAbsorptionAmount(10);
        h.assertTrue(absorbing.getAbsorptionAmount()==10,"Absorption fixture failed to grant ten absorption points");
        float enemy=other.getHealth(),absorbingHealth=absorbing.getHealth();
        absorbing.invulnerableTime=0;absorbing.hurt(absorbing.damageSources().playerAttack(other),2);
        h.assertTrue(absorbing.getHealth()==absorbingHealth && absorbing.getAbsorptionAmount()<10 && other.getHealth()==enemy,
            "Absorption-only hit reflected despite no health loss: victim="+absorbingHealth+" -> "+absorbing.getHealth()+", attacker="+enemy+" -> "+other.getHealth());h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=40) public static void creativeAmmoDoesNotProduceARefund(GameTestHelper h) {
        var p=player(h,PathType.HUNT);install(p,PathType.HUNT,0,AffixType.ARROW_REFUND,1);p.setGameMode(GameType.CREATIVE);
        var bow=new ItemStack(Items.BOW);p.setItemInHand(InteractionHand.MAIN_HAND,bow);p.getInventory().add(new ItemStack(Items.ARROW,2));
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,4));cow.setNoAi(true);
        ((BowItem)Items.BOW).releaseUsing(bow,h.getLevel(),p,71980);
        var arrows=h.getLevel().getEntitiesOfClass(AbstractArrow.class,p.getBoundingBox().inflate(10),a -> a.getOwner()==p);
        h.assertTrue(arrows.size()==1 && p.getInventory().countItem(Items.ARROW)==2,"Creative bow unexpectedly consumed ammunition");
        var arrow=arrows.getFirst();arrow.setNoGravity(true);arrow.setPos(cow.getX(),cow.getY()+.6,cow.getZ()-2);arrow.setDeltaMovement(0,0,1);
        h.runAfterDelay(5,() -> {
            h.assertTrue(cow.getHealth()<cow.getMaxHealth(),"Creative arrow did not actually hit");
            h.assertTrue(p.getInventory().countItem(Items.ARROW)==2,"Unconsumed creative ammunition generated a refund");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=40) public static void infinityAmmoDoesNotProduceARefund(GameTestHelper h) {
        var p=player(h,PathType.HUNT);install(p,PathType.HUNT,0,AffixType.ARROW_REFUND,1);
        var bow=new ItemStack(Items.BOW);bow.enchant(h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.INFINITY),1);
        p.setItemInHand(InteractionHand.MAIN_HAND,bow);p.getInventory().add(new ItemStack(Items.ARROW,2));
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,4));cow.setNoAi(true);
        ((BowItem)Items.BOW).releaseUsing(bow,h.getLevel(),p,71980);
        var arrows=h.getLevel().getEntitiesOfClass(AbstractArrow.class,p.getBoundingBox().inflate(10),a -> a.getOwner()==p);
        h.assertTrue(arrows.size()==1 && p.getInventory().countItem(Items.ARROW)==2,"Infinity bow unexpectedly consumed ammunition");
        var arrow=arrows.getFirst();arrow.setNoGravity(true);arrow.setPos(cow.getX(),cow.getY()+.6,cow.getZ()-2);arrow.setDeltaMovement(0,0,1);
        h.runAfterDelay(5,() -> {
            h.assertTrue(cow.getHealth()<cow.getMaxHealth(),"Infinity arrow did not actually hit");
            h.assertTrue(p.getInventory().countItem(Items.ARROW)==2,"Unconsumed Infinity ammunition generated a refund");h.succeed();
        });
    }
    @GameTest(template="empty") public static void turningPreservesSpeedAndBoundsAngle(GameTestHelper h) {
        var velocity=new Vec3(0,0,3);var turned=HuntExclusiveTalents.turn(velocity,new Vec3(1,0,0),Math.toRadians(10));
        h.assertTrue(Math.abs(turned.length()-3)<1e-9 && Math.abs(Math.toDegrees(Math.acos(turned.normalize().dot(velocity.normalize())))-10)<1e-7,
            "Homing accelerated a projectile or exceeded its turn limit");
        var opposite=HuntExclusiveTalents.turn(velocity,new Vec3(0,0,-1),Math.toRadians(2));
        h.assertTrue(Double.isFinite(opposite.x) && Math.abs(opposite.length()-3)<1e-9,"Opposite target created a nonfinite velocity");h.succeed();
    }
    @GameTest(template="empty") public static void spreadReflectsToAttackerAndEnemiesButNotNeutralAnimals(GameTestHelper h) {
        var p=player(h,PathType.DESTRUCTION);install(p,PathType.DESTRUCTION,0,AffixType.THORNS_SPREAD,3);
        var attacker=h.spawn(EntityType.COW,new BlockPos(3,2,3));attacker.setNoAi(true);
        var neutral=h.spawn(EntityType.COW,new BlockPos(4,2,3));neutral.setNoAi(true);
        var enemy=h.spawn(EntityType.ZOMBIE,new BlockPos(5,2,3));enemy.setNoAi(true);
        enemy.getAttribute(Attributes.ARMOR).setBaseValue(0);enemy.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        enemy.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);enemy.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        enemy.setItemSlot(EquipmentSlot.LEGS,ItemStack.EMPTY);enemy.setItemSlot(EquipmentSlot.FEET,ItemStack.EMPTY);
        float before=p.getHealth(),attackerBefore=attacker.getHealth(),neutralBefore=neutral.getHealth(),enemyBefore=enemy.getHealth();
        hurt(p,p.damageSources().mobAttack(attacker),2);
        float actualLoss=before-p.getHealth(),fraction=actualLoss*.15f,attackerLoss=attackerBefore-attacker.getHealth(),enemyLoss=enemyBefore-enemy.getHealth();
        h.assertTrue(Math.abs(attackerLoss-fraction)<.001 && Math.abs(enemyLoss-fraction)<.001,
            "Spread did not give the same actual-health-loss fraction to attacker and hostile targets: victim loss="+actualLoss+", expected="+fraction+", attacker="+attackerLoss+", hostile="+enemyLoss);
        h.assertTrue(neutral.getHealth()==neutralBefore,"Spread damaged an uninvolved neutral animal");h.succeed();
    }
    @GameTest(template="empty") public static void woundedDestructionCanHealAfterARealHit(GameTestHelper h) {
        var p=player(h,PathType.DESTRUCTION);install(p,PathType.DESTRUCTION,0,AffixType.DESTRUCTION_HEAL,3);
        p.setHealth(p.getMaxHealth()/2);float before=p.getHealth();p.getRandom().setSeed(4096);
        p.invulnerableTime=0;h.assertTrue(p.hurt(p.damageSources().generic(),1),"Real damage was rejected");
        h.assertTrue(p.getHealth()>before,"Seeded successful heal roll did not restore a wounded player after actual damage");
        float healed=p.getHealth();p.invulnerableTime=0;p.hurt(p.damageSources().generic(),0);
        h.assertTrue(p.getHealth()==healed,"Zero-damage event triggered probability healing");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=40) public static void snowballTracksMarkedTargetsAndStopsAtOcclusion(GameTestHelper h) {
        var p=player(h,PathType.HUNT);install(p,PathType.HUNT,0,AffixType.HOMING,5);
        var cow=h.spawn(EntityType.COW,new BlockPos(6,2,4));cow.setNoAi(true);
        for(int i=0;i<3;i++)hurt(cow,p.damageSources().playerAttack(p),.1f);
        var snowball=h.spawn(EntityType.SNOWBALL,new BlockPos(2,3,2));snowball.setOwner(p);snowball.setNoGravity(true);snowball.setDeltaMovement(0,0,.3);
        double energy=PathData.getImaginaryEnergy(p);
        h.runAfterDelay(3,() -> {
            var moving=snowball.getDeltaMovement();
            h.assertTrue(moving.x>0 && moving.length()<=.300001,"Non-arrow projectile did not track, or accelerated");
            h.assertTrue(Math.abs(PathData.getImaginaryEnergy(p)-(energy-6))<.001,"First tracking lock cost was not six or was charged repeatedly");
            var midpoint=snowball.position().add(cow.getBoundingBox().getCenter()).scale(.5);
            var wall=BlockPos.containing(midpoint);
            h.getLevel().setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
            h.getLevel().setBlockAndUpdate(wall.above(),Blocks.STONE.defaultBlockState());
            var direction=moving.normalize();
            h.runAfterDelay(2,() -> {
                h.assertTrue(snowball.isRemoved() || snowball.getDeltaMovement().normalize().distanceTo(direction)<1e-7,
                    "Occluded target continued turning a projectile through a wall");
                h.assertTrue(Math.abs(PathData.getImaginaryEnergy(p)-(energy-6))<.001,"Continuing tracking charged another lock fee");h.succeed();
            });
        });
    }
}

