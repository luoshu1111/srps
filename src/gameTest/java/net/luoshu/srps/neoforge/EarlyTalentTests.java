package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.path.abundance.AbundanceTalents;
import net.luoshu.srps.neoforge.path.destruction.DestructionTalents;
import net.luoshu.srps.neoforge.path.propagation.PropagationTalents;
import net.luoshu.srps.neoforge.path.voracity.VoracityTalents;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stat;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 验证新命途前置天赋与繁殖饮食治疗检测的关键边界。
// @GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EarlyTalentTests {
    private static final class StatPlayer extends FakePlayer {
        StatPlayer(ServerLevel level,GameProfile profile) {super(level,profile);}
        @Override public void awardStat(Stat<?> stat,int amount) {getStats().increment(this,stat,amount);}
    }
    private static ServerPlayer player(GameTestHelper helper,PathType path,int level) {
        var p=new StatPlayer(helper.getLevel(),new GameProfile(UUID.randomUUID(),"EarlyTalent"));
        var pos=helper.absolutePos(new BlockPos(2,2,2));p.setPos(pos.getX(),pos.getY(),pos.getZ());
        helper.getLevel().addNewPlayer(p);PathRewards.unlock(p,path);PathData.setLevel(p,path,level);MainPathManager.select(p,path);
        p.getFoodData().setFoodLevel(6);p.setHealth(p.getMaxHealth());return p;
    }
    @GameTest(template="empty",timeoutTicks=460)
    public static void abundanceWaitsTenAndTwentySeconds(GameTestHelper helper) {
        var p=player(helper,PathType.ABUNDANCE,10);p.setHealth(1);AbundanceTalents.attacked(p);
        AbundanceTalents.refresh(p);helper.assertTrue(!p.hasEffect(MobEffects.REGENERATION),"Early regeneration");
        helper.runAtTickTime(201,() -> {
            AbundanceTalents.refresh(p);
            helper.assertTrue(p.hasEffect(MobEffects.REGENERATION) && p.getEffect(MobEffects.REGENERATION).getAmplifier()==0,"Ten-second regeneration I missing");
        });
        helper.runAtTickTime(402,() -> {
            AbundanceTalents.refresh(p);
            helper.assertTrue(p.hasEffect(MobEffects.REGENERATION) && p.getEffect(MobEffects.REGENERATION).getAmplifier()==1,"Twenty-second regeneration II missing");
            p.setHealth(p.getMaxHealth());AbundanceTalents.refresh(p);
            helper.assertTrue(p.hasEffect(MobEffects.REGENERATION),"Full health removed short residual regeneration");
            AbundanceTalents.attacked(p);p.removeEffect(MobEffects.REGENERATION);p.setHealth(2);AbundanceTalents.refresh(p);
            helper.assertTrue(!p.hasEffect(MobEffects.REGENERATION),"New hit failed to reset regeneration timer");helper.succeed();
        });
    }
    @GameTest(template="empty")
    public static void abundanceRejectsFullHealthAndCanceledHealing(GameTestHelper helper) {
        var p=player(helper,PathType.ABUNDANCE,20);PathDetectorTalents.install(p,PathType.ABUNDANCE,0,AffixType.HEALING,0);
        p.heal(2);
        helper.runAfterDelay(2,() -> {
            helper.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.ABUNDANCE)==0,"Full-health healing triggered detection");
            p.setHealth(2);p.heal(2);
        });
        helper.runAfterDelay(4,() -> {
            helper.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.ABUNDANCE)>0,"Actual healing did not trigger");
            p.setData(SrpsPathData.TALENT_RUNTIME,PathTalentRuntime.EMPTY);
            Consumer<LivingHealEvent> cancel=e -> {if(e.getEntity()==p)e.setCanceled(true);};
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,cancel);
            try {p.heal(2);} finally {NeoForge.EVENT_BUS.unregister(cancel);}
        });
        helper.runAfterDelay(6,() -> {
            helper.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.ABUNDANCE)==0,"Canceled healing triggered detection");helper.succeed();
        });
    }
    @GameTest(template="empty")
    public static void destructionThresholdsPreserveStrongerResistance(GameTestHelper helper) {
        helper.assertTrue(DestructionTalents.resistanceAmplifier(70,100)==-1,"Seventy percent is not below threshold");
        helper.assertTrue(DestructionTalents.resistanceAmplifier(69,100)==0 && DestructionTalents.resistanceAmplifier(49,100)==1
            && DestructionTalents.resistanceAmplifier(29,100)==2,"Resistance tiers incorrect");
        var p=player(helper,PathType.DESTRUCTION,10);p.setHealth(p.getMaxHealth()*.2f);DestructionTalents.refresh(p);
        helper.assertTrue(p.getEffect(MobEffects.DAMAGE_RESISTANCE).getAmplifier()==2,"Low-health resistance III missing");
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,200,4));DestructionTalents.refresh(p);
        helper.assertTrue(p.getEffect(MobEffects.DAMAGE_RESISTANCE).getAmplifier()==4
            && p.getEffect(MobEffects.DAMAGE_RESISTANCE).getDuration()==200,"External stronger resistance overwritten");helper.succeed();
    }
    @GameTest(template="empty")
    public static void propagationUsesMaximumHealthAndRejectsZeroRemainder(GameTestHelper helper) {
        var p=player(helper,PathType.PROPAGATION,20);PathDetectorTalents.install(p,PathType.PROPAGATION,0,AffixType.HEALING,0);
        var cow=helper.spawn(EntityType.COW,new BlockPos(3,2,3));cow.setNoAi(true);cow.setHealth(1);
        float cost=cow.getMaxHealth()*.5f;p.setHealth(cost);
        helper.assertTrue(!PropagationTalents.breed(p,cow) && cow.getAge()==0 && p.getHealth()==cost,"Breeding allowed lethal payment");
        p.setHealth(cost+2);
        helper.assertTrue(PropagationTalents.breed(p,cow),"Valid breeding failed");
        helper.assertTrue(p.getHealth()==2 && cow.getAge()==6000,"Payment or parent cooldown incorrect");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(Cow.class,cow.getBoundingBox().inflate(2)).stream().anyMatch(Cow::isBaby),"Non-player baby cow missing");
        helper.assertTrue(!PropagationTalents.breed(p,cow),"Cooldown accepted repeated breeding");
        helper.runAfterDelay(2,() -> {helper.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.PROPAGATION)>0,"Birth detection missing");helper.succeed();});
    }
    @GameTest(template="empty")
    public static void propagationPreservesFrogAndTurtleEggRoutes(GameTestHelper helper) {
        var p=player(helper,PathType.PROPAGATION,20);PathDetectorTalents.install(p,PathType.PROPAGATION,0,AffixType.HEALING,0);
        var frog=helper.spawn(EntityType.FROG,new BlockPos(3,2,3));frog.setNoAi(true);
        helper.assertTrue(PropagationTalents.breed(p,frog) && frog.getBrain().hasMemoryValue(MemoryModuleType.IS_PREGNANT),"Frog did not enter normal pregnancy");
        frog.setAge(0);helper.assertTrue(!PropagationTalents.breed(p,frog),"Pregnant frog bred twice");
        var turtle=helper.spawn(EntityType.TURTLE,new BlockPos(4,2,3));turtle.setNoAi(true);p.setHealth(p.getMaxHealth());
        helper.assertTrue(PropagationTalents.breed(p,turtle) && turtle.hasEgg(),"Turtle did not enter normal egg route");
        turtle.setAge(0);helper.assertTrue(!PropagationTalents.breed(p,turtle),"Turtle with egg bred twice");
        helper.succeed();
    }
    @GameTest(template="empty")
    public static void propagationDetectsFedFrogBreeding(GameTestHelper helper) {
        var p=player(helper,PathType.PROPAGATION,20);PathDetectorTalents.install(p,PathType.PROPAGATION,0,AffixType.HEALING,0);
        var a=helper.spawn(EntityType.FROG,new BlockPos(3,2,3));var b=helper.spawn(EntityType.FROG,new BlockPos(4,2,3));
        a.setNoAi(true);b.setNoAi(true);PropagationTalents.tick(new PlayerTickEvent.Post(p));
        a.setInLove(p);b.setInLove(p);a.spawnChildFromBreeding(helper.getLevel(),b);
        helper.assertTrue(a.getBrain().hasMemoryValue(MemoryModuleType.IS_PREGNANT),"Fed frog did not become pregnant");
        helper.assertTrue(p.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.ANIMALS_BRED))>0,"Breeding did not record player credit");
        PropagationTalents.tick(new PlayerTickEvent.Post(p));
        helper.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.PROPAGATION)>0,"Fed egg-laying animal did not trigger detection");helper.succeed();
    }
    @GameTest(template="empty")
    public static void voracityAllowsFullHungerAndRecognizesDrinks(GameTestHelper helper) {
        var p=player(helper,PathType.VORACITY,9);p.getFoodData().setFoodLevel(20);
        helper.assertTrue(!p.canEat(false),"Below-level player bypassed food gate");PathData.setLevel(p,PathType.VORACITY,20);
        helper.assertTrue(p.canEat(false),"Voracity did not bypass full hunger");
        PathDetectorTalents.install(p,PathType.VORACITY,0,AffixType.HEALING,0);
        VoracityTalents.consumed(new LivingEntityUseItemEvent.Finish(p,new ItemStack(Items.MILK_BUCKET),0,new ItemStack(Items.BUCKET)));
        helper.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.VORACITY)>0,"Milk consumption did not trigger");
        p.setData(SrpsPathData.TALENT_RUNTIME,PathTalentRuntime.EMPTY);
        VoracityTalents.consumed(new LivingEntityUseItemEvent.Finish(p,new ItemStack(Items.BOW),0,new ItemStack(Items.BOW)));
        helper.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.VORACITY)==0,"Bow use triggered food detector");helper.succeed();
    }
}
