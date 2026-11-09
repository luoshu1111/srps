package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.path.general.talent.PathTalentRules;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentLoadout;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentRuntime;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityRule;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityRuntime;
import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.general.PathType;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.path.nihility.NihilityConversion;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 在独立服务端测试世界验证命途交互与实际实体事件。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PathGameplayTests {
    @GameTest(template="empty")
    public static void adminUnlockAndLockAll(GameTestHelper helper) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p=player(helper);var other=player(helper);var path=PathType.TRAILBLAZE;
        PathData.setPathExp(p,path,100);
        var dispatcher=p.getServer().getCommands().getDispatcher();var source=p.createCommandSourceStack();
        try {
            dispatcher.execute("srps unlock_all",source.withPermission(0));
            helper.fail("Unprivileged player could unlock all");
        } catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected) {}
        dispatcher.execute("srps unlock_all @s",source.withPermission(2));
        for(var enabled:PathType.ENABLED) {
            helper.assertTrue(PathData.getLevel(p,enabled)==100 && PathData.get(p).selection().unlocked().contains(enabled),"Unlock all missed enabled path");
            if(!PathTalentRules.supported(enabled))continue;
            for(var affix:PathTalentRules.configurableAffixes(enabled))
                helper.assertTrue(PathDetectorTalents.unlockedTier(p,enabled,affix)==PathTalentRules.maxTier(enabled,affix),"Unlock all missed affix tier");
        }
        helper.assertTrue(p.getData(SrpsPathData.TALENT_DURATIONS).purchased().get(path)==9,"Unlock all missed duration");
        helper.assertTrue(net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.capacity(p,path,4)
            ==net.luoshu.srps.neoforge.path.general.talent.PathAbilityConfig.interfaceCapacityLimit(),"Unlock all missed final interface growth");
        helper.assertTrue(PathData.getPathExp(p,path)==100 && PathData.get(other).equals(net.luoshu.srps.neoforge.path.general.data.PathState.EMPTY),"Unlock all affected balance or another player");
        PathDetectorTalents.install(p,path,0,2);p.setSprinting(true);
        PathDetectorTalents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        dispatcher.execute("srps lock_all",source.withPermission(2));
        helper.assertTrue(PathData.get(p).selection().unlocked().isEmpty() && PathData.get(p).selection().primary().isEmpty(),"Lock all retained path selection");
        helper.assertTrue(PathData.getLevel(p,path)==0 && PathData.getPathExp(p,path)==0,"Lock all retained unlock thresholds");
        helper.assertTrue(p.getData(SrpsPathData.INTERFACE_PROGRESS).equals(net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.EMPTY),"Lock all retained purchased growth");
        helper.assertTrue(p.getData(SrpsPathData.TALENT_RUNTIME).equals(PathTalentRuntime.EMPTY)
            && p.getData(SrpsPathData.ABILITY_RUNTIME).equals(PathAbilityRuntime.EMPTY),"Lock all retained runtime effects");
        helper.assertTrue(p.getData(SrpsPathData.TALENTS).entry(path).connections().stream().allMatch(PathTalentLoadout.Slot::isEmpty),"Lock all retained installed skills");
        helper.succeed();
    }
    @GameTest(template="empty")
    public static void connectionRuleAndEffectCommitTogether(GameTestHelper helper) {
        var p=player(helper);var path=PathType.TRAILBLAZE;activate(p,path);PathData.setLevel(p,path,40);PathData.setPathExp(p,path,100);
        PathDetectorTalents.install(p,path,0,0);
        var before=p.getData(SrpsPathData.TALENTS);var rule=new PathAbilityRule(PathAbilityRule.Trigger.HIT,java.util.List.of(PathAbilityRule.Modifier.SNEAKING));
        rejectsTalent(helper,() -> PathDetectorTalents.install(p,path,0,AffixType.DAMAGE,2,rule));
        helper.assertTrue(p.getData(SrpsPathData.TALENTS).equals(before),"Failed connection partially changed rule");
        PathDetectorTalents.purchaseBulk(p,path,AffixType.SPEED,1);
        PathDetectorTalents.install(p,path,0,AffixType.SPEED,1,rule);
        p.setSprinting(false);p.setShiftKeyDown(true);PathAbilityRuntime.trigger(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.refresh(p);
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,AffixType.SPEED)==1,"Movement speed still requires sprinting");
        helper.assertTrue(PathDetectorTalents.slot(p,path,0).rule().equals(rule),"Connection lost modifier rule");
        helper.succeed();
    }
    @GameTest(template="empty")
    public static void abilityConditionsControlAttributeWindows(GameTestHelper helper) {
        var p=player(helper);var path=PathType.TRAILBLAZE;activate(p,path);
        PathData.setLevel(p,path,20);PathData.setPathExp(p,path,100);
        PathDetectorTalents.purchaseBulk(p,path,AffixType.SPEED,2);PathDetectorTalents.install(p,path,0,2);
        PathDetectorTalents.configureRule(p,path,0,new PathAbilityRule(PathAbilityRule.Trigger.PATH,java.util.List.of(PathAbilityRule.Modifier.LOW_HEALTH)));
        p.setHealth(p.getMaxHealth());p.setSprinting(true);
        var attribute=p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);double base=attribute.getValue();
        PathDetectorTalents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        helper.assertTrue(Math.abs(attribute.getValue()-base)<1e-6,"Condition failed to block path trigger");
        p.setHealth(p.getMaxHealth()*.5f);PathDetectorTalents.refresh(p);
        helper.assertTrue(Math.abs(attribute.getValue()-base)<1e-6,"Unmatched trigger leaked shared path window");
        PathDetectorTalents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        helper.assertTrue(Math.abs(attribute.getValue()-base*1.2)<1e-6,"Matched branch did not apply attribute");
        p.setHealth(p.getMaxHealth());PathDetectorTalents.refresh(p);
        helper.assertTrue(Math.abs(attribute.getValue()-base)<1e-6,"Changing condition retained attribute");
        MainPathManager.abandon(p,path);
        helper.assertTrue(p.getData(SrpsPathData.ABILITY_RUNTIME).untils().isEmpty(),"Abandon retained branch windows");
        helper.succeed();
    }
    @GameTest(template="empty")
    public static void dynamicAbilityBranchesAreIndependent(GameTestHelper helper) {
        var p=player(helper);var path=PathType.TRAILBLAZE;activate(p,path);
        PathData.setLevel(p,path,60);PathData.setPathExp(p,path,500);
        var damage=AffixType.DAMAGE;
        var food=AffixType.FOOD;
        var hit=PathAbilityRule.Trigger.HIT;
        var hurt=PathAbilityRule.Trigger.HURT;
        var low=PathAbilityRule.Modifier.LOW_HEALTH;
        PathDetectorTalents.purchaseBulk(p,path,damage,1);PathDetectorTalents.purchaseBulk(p,path,food,0);
        PathDetectorTalents.install(p,path,0,damage,1);PathDetectorTalents.install(p,path,1,food,0);
        PathDetectorTalents.configureRule(p,path,0,new PathAbilityRule(hit,java.util.List.of(low)));
        PathDetectorTalents.configureRule(p,path,1,new PathAbilityRule(hurt,java.util.List.of()));
        double balance=PathData.getPathExp(p,path);
        rejectsTalent(helper,() -> PathDetectorTalents.configureRule(p,path,3,PathAbilityRule.DEFAULT));
        p.setHealth(p.getMaxHealth());
        PathAbilityRuntime.trigger(p,hit);
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,damage)==-1,"Unmet condition activated branch");
        p.setHealth(p.getMaxHealth()*.5f);
        var victim=cow(helper);victim.setHealth(victim.getMaxHealth());victim.hurt(p.damageSources().playerAttack(p),1);
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,damage)==1,"Actual hit did not activate selected branch");
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,food)==-1,"Hit activated hurt branch");
        p.setHealth(p.getMaxHealth());PathDetectorTalents.refresh(p);
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,damage)==-1,"Live condition did not disable branch");
        p.setHealth(p.getMaxHealth()*.5f);
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,damage)==1,"Condition did not resume within window");
        p.getFoodData().setFoodLevel(10);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(p,
            new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().generic(),1)));
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,food)==0,"Final damage event did not activate hurt branch");
        verifyAbilityPulse(p,path,food,helper);
        helper.assertTrue(PathData.getPathExp(p,path)==balance,"Rule editing or triggering spent unlock points");
        PathAbilityRuntime.trigger(p,hurt);
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,food)==0,"Hurt branch did not retrigger");
        PathDetectorTalents.uninstall(p,path,0);
        helper.assertTrue(p.getData(SrpsPathData.ABILITY_RUNTIME).untils().isEmpty(),"Editing left stale branch windows");
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,food)==-1,"Editing retained active branch effect");
        PathAbilityRuntime.trigger(p,hurt);MainPathManager.abandon(p,path);
        helper.assertTrue(p.getData(SrpsPathData.ABILITY_RUNTIME).untils().isEmpty(),"Abandon retained active branch windows");
        helper.succeed();
    }
    private static void verifyAbilityPulse(ServerPlayer p,PathType path,AffixType food,GameTestHelper helper) {
        long now=PathRewards.time(p);
        var old=p.getData(SrpsPathData.TALENT_RUNTIME);
        p.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(0,0,0,java.util.Map.of(path,now),old.foodRemainders(),old.repairs()));
        net.luoshu.srps.neoforge.path.general.talent.PathTalentEffects.pulse(p);
        helper.assertTrue(p.getFoodData().getFoodLevel()==10 && Math.abs(p.getData(SrpsPathData.TALENT_RUNTIME).foodRemainders().getOrDefault(path,0.0)-.1)<.00001,"Custom trigger did not accumulate balanced periodic effect");
        p.setData(SrpsPathData.ABILITY_RUNTIME,new PathAbilityRuntime(java.util.Map.of("trailblaze/1",now)));
        helper.assertTrue(PathDetectorTalents.activeTier(p,path,food)==-1,"Expired branch stayed active");
    }
    private static ServerPlayer player(GameTestHelper helper) {
        var player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "PathTest"));
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        player.setPos(pos.getX(), pos.getY(), pos.getZ());
        helper.getLevel().addNewPlayer(player);
        return player;
    }

    private static Cow cow(GameTestHelper helper) {
        var cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        cow.setNoAi(true);
        return cow;
    }

    private static void interact(ServerPlayer player, Cow cow) {
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, cow));
    }

    private static void activate(ServerPlayer player, PathType path) {
        PathRewards.unlock(player,path);
        MainPathManager.select(player,path);
    }

    private static void rejectsTalent(GameTestHelper helper,Runnable action) {
        try {action.run();throw new AssertionError("Invalid talent request was accepted");}
        catch(IllegalArgumentException expected) {helper.assertTrue(expected.getMessage()!=null,"Missing validation message");}
    }

    @GameTest(template="empty")
    public static void detectorPurchasesAndSlotsAreValidated(GameTestHelper helper) {
        var p=player(helper);var path=PathType.TRAILBLAZE;activate(p,path);PathData.setPathExp(p,path,100);
        PathData.setLevel(p,path,19);
        rejectsTalent(helper,() -> PathDetectorTalents.purchase(p,path,1));
        PathData.setLevel(p,path,20);
        rejectsTalent(helper,() -> PathDetectorTalents.purchase(p,path,2));
        PathDetectorTalents.purchase(p,path,1);PathDetectorTalents.purchase(p,path,2);
        helper.assertTrue(PathData.getPathExp(p,path)==70,"Tier prices should be ten then twenty");
        rejectsTalent(helper,() -> PathDetectorTalents.purchase(p,path,2));
        rejectsTalent(helper,() -> PathDetectorTalents.install(p,path,1,1));
        rejectsTalent(helper,() -> PathDetectorTalents.install(p,path,0,3));
        PathDetectorTalents.install(p,path,0,2);PathDetectorTalents.install(p,path,0,1);
        helper.assertTrue(PathData.getPathExp(p,path)==70 && PathDetectorTalents.installedTier(p,path)==1,"Lower tier selection charged points");
        PathData.setLevel(p,path,40);
        rejectsTalent(helper,() -> PathDetectorTalents.install(p,path,1,1));
        PathDetectorTalents.install(p,path,0,-1);PathDetectorTalents.install(p,path,1,1);
        helper.assertTrue(p.getData(SrpsPathData.TALENTS).entry(path).slots().get(1)==1,"Second slot did not unlock at forty");
        PathData.setLevel(p,path,20);
        helper.assertTrue(PathDetectorTalents.installedTier(p,path)==1,"Previously unlocked interface was lost on downgrade");
        PathData.setLevel(p,path,100);PathData.setPathExp(p,path,0);
        rejectsTalent(helper,() -> PathDetectorTalents.purchase(p,path,3));
        helper.assertTrue(p.getData(SrpsPathData.TALENTS).entry(path).unlocked()==2 && PathData.getPathExp(p,path)==0,"Failed purchase changed state");
        rejectsTalent(helper,() -> PathDetectorTalents.install(p,PathType.HUNT,0,0));
        helper.succeed();
    }

    @GameTest(template="empty")
    public static void sprintDetectorRefreshesAndExpires(GameTestHelper helper) {
        var p=player(helper);var path=PathType.TRAILBLAZE;activate(p,path);PathData.setLevel(p,path,20);PathData.setPathExp(p,path,100);
        PathDetectorTalents.purchase(p,path,1);PathDetectorTalents.purchase(p,path,2);PathDetectorTalents.install(p,path,0,2);
        var speed=p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);double base=speed.getValue();
        p.setSprinting(true);double sprintBase=speed.getValue();
        PathDetectorTalents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        helper.assertTrue(Math.abs(speed.getValue()-sprintBase*1.2)<0.000001,"Sprint multiplier did not apply");
        long now=PathRewards.time(p);helper.assertTrue(PathDetectorTalents.remainingTicks(p,path)==200,"Sprint did not refresh ten seconds");
        p.setSprinting(false);PathDetectorTalents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        helper.assertTrue(Math.abs(speed.getValue()-base*1.2)<0.000001,"Walking lost active movement speed window");
        helper.assertTrue(PathDetectorTalents.remainingTicks(p,path)>0,"Speed cleanup incorrectly removed the detector window for other affixes");
        p.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(now,0,0));PathDetectorTalents.refresh(p);
        helper.assertTrue(Math.abs(speed.getValue()-base)<0.000001,"Expired sprint buff remained");
        p.setSprinting(true);PathDetectorTalents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        PathDetectorTalents.install(p,path,0,1);
        PathDetectorTalents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        helper.assertTrue(Math.abs(speed.getValue()-sprintBase*1.1)<0.000001,"Selected lower tier was ignored");
        MainPathManager.abandon(p,path);
        helper.assertTrue(Math.abs(speed.getValue()-sprintBase)<0.000001 && PathDetectorTalents.remainingTicks(p,path)==0,"Abandoned path kept sprint buff");
        helper.succeed();
    }

    // @GameTest(template="empty")
    public static void defenseDetectorUsesIndependentReductionAndCaps(GameTestHelper helper) {
        var p=player(helper);var path=PathType.PRESERVATION;activate(p,path);PathData.setLevel(p,path,100);PathData.setPathExp(p,path,100);
        for(int i=1;i<=4;i++)PathDetectorTalents.purchase(p,path,i);
        PathDetectorTalents.install(p,path,0,4);
        var defense=p.getAttribute(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE);
        helper.assertTrue(defense.getValue()==6000,"Unexpected base defense");
        var container=new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().generic(),10);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre(p,container));
        helper.assertTrue(Math.abs(container.getNewDamage()-4)<0.00001,"Triggering hit should use original sixty percent reduction");
        helper.assertTrue(defense.getValue()==9000 && PathDetectorTalents.remainingTicks(p,path)==200,"Defense detector did not cap boosted defense at nine thousand");
        helper.assertTrue(Math.abs(p.getData(SrpsPathData.TALENT_RUNTIME).blockedDamage()-6)<0.00001,"Detector did not record actual independent reduction");
        var second=new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().generic(),10);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre(p,second));
        helper.assertTrue(Math.abs(second.getNewDamage()-1)<0.00001,"Following hit should use ninety percent reduction");
        PathDetectorTalents.install(p,path,0,-1);
        helper.assertTrue(defense.getValue()==6000 && PathDetectorTalents.remainingTicks(p,path)==0,"Uninstall did not remove defense source");
        PathDetectorTalents.install(p,path,0,1);
        var zero=new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().generic(),0);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre(p,zero));
        helper.assertTrue(PathDetectorTalents.remainingTicks(p,path)==0,"Zero damage triggered defense boost");
        MainPathManager.abandon(p,path);
        var inactive=new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().generic(),10);
        defense.setBaseValue(1000);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre(p,inactive));
        helper.assertTrue(PathDetectorTalents.remainingTicks(p,path)==0,"Inactive path triggered defense buff");
        helper.succeed();
    }

    // @GameTest(template="empty")
    public static void defenseDetectorDoesNotTreatAbsorptionAsDefense(GameTestHelper helper) {
        var p=player(helper);var path=PathType.PRESERVATION;activate(p,path);PathData.setLevel(p,path,20);
        PathDetectorTalents.install(p,path,0,0);
        p.getAttribute(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE).setBaseValue(-PathGrowth.total(path,20).defense());
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.ABSORPTION,200,1));
        var damage=new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().generic(),2);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre(p,damage));
        helper.assertTrue(damage.getNewDamage()==2 && PathDetectorTalents.remainingTicks(p,path)==0,"Yellow absorption or zero defense triggered detector");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void trailblazeSproutOnlyRemovesSprintExhaustion(GameTestHelper helper) {
        var player=player(helper);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        activate(player,PathType.TRAILBLAZE);
        PathData.setLevel(player,PathType.TRAILBLAZE,9);
        player.setOnGround(true);player.setSprinting(true);
        player.getFoodData().setExhaustion(0);
        player.checkMovementStatistics(1,0,0);
        helper.assertTrue(player.getFoodData().getExhaustionLevel()>0,"Level nine unexpectedly exempted sprinting");
        PathData.setLevel(player,PathType.TRAILBLAZE,10);
        player.getFoodData().setExhaustion(0);
        player.checkMovementStatistics(1,0,0);
        helper.assertTrue(player.getFoodData().getExhaustionLevel()==0,"Sprout did not exempt sprint movement");
        player.jumpFromGround();
        helper.assertTrue(player.getFoodData().getExhaustionLevel()==0,"Sprout did not exempt sprint jumping");
        player.causeFoodExhaustion(0.5F);
        helper.assertTrue(player.getFoodData().getExhaustionLevel()==0.5F,"Unrelated exhaustion was exempted");
        player.setSprinting(false);player.getFoodData().setExhaustion(0);
        player.jumpFromGround();
        helper.assertTrue(Math.abs(player.getFoodData().getExhaustionLevel()-0.05F)<0.00001,"Normal jumping exhaustion changed");
        MainPathManager.abandon(player,PathType.TRAILBLAZE);
        player.setOnGround(true);player.setSprinting(true);player.getFoodData().setExhaustion(0);
        player.checkMovementStatistics(1,0,0);
        helper.assertTrue(player.getFoodData().getExhaustionLevel()>0,"Inactive sprout remained active");
        helper.succeed();
    }

    // @GameTest(template = "empty")
    public static void preservationWillRefillsWithoutStacking(GameTestHelper helper) {
        var player=player(helper);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var effect=net.luoshu.srps.neoforge.initial.SrpsEffects.PRESERVATION_WILL;
        var counter=net.luoshu.srps.neoforge.path.preservation.PreservationTalents.READY_COUNTER;
        PathData.setLevel(player,PathType.PRESERVATION,10);
        activate(player,PathType.PRESERVATION);
        long now=PathRewards.time(player);
        helper.assertTrue(player.getAbsorptionAmount()==0 && player.getData(SrpsPathData.HISTORY).counter(counter)==now+200,
            "Shield should wait ten seconds on first activation");
        player.setData(SrpsPathData.HISTORY,player.getData(SrpsPathData.HISTORY).withCounter(counter,now+1));
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        helper.assertTrue(player.getAbsorptionAmount()==0,"Shield was granted before its timer");
        player.setData(SrpsPathData.HISTORY,player.getData(SrpsPathData.HISTORY).withCounter(counter,now));
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        helper.assertTrue(player.getAbsorptionAmount()==2 && player.hasEffect(effect),"Will did not grant two absorption points");
        var shielded=cow(helper);
        shielded.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect,200,0));
        shielded.hurt(player.damageSources().generic(),1);
        helper.assertTrue(shielded.getHealth()==10 && shielded.getAbsorptionAmount()==1,"Will shield did not absorb actual damage");
        player.setAbsorptionAmount(1);
        for(int i=0;i<3;i++) {
            player.setData(SrpsPathData.HISTORY,player.getData(SrpsPathData.HISTORY).withCounter(counter,now));
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
            helper.assertTrue(player.getAbsorptionAmount()==2,"Will shield stacked or failed to refill");
        }
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.ABSORPTION,1200,0));
        player.setData(SrpsPathData.HISTORY,player.getData(SrpsPathData.HISTORY).withCounter(counter,now));
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        helper.assertTrue(player.getAbsorptionAmount()==4,"Will overwrote a stronger absorption shield");
        MainPathManager.abandon(player,PathType.PRESERVATION);
        helper.assertTrue(!player.hasEffect(effect) && player.hasEffect(net.minecraft.world.effect.MobEffects.ABSORPTION)
            && player.getAbsorptionAmount()==4,"Abandon removed foreign absorption or retained will");
        helper.succeed();
    }

    // @GameTest(template = "empty")
    public static void retiredAbilityInputsDoNothing(GameTestHelper helper) {
        var player=player(helper);
        PathData.setLevel(player,PathType.VORACITY,100);activate(player,PathType.VORACITY);
        var target=cow(helper);player.getFoodData().setFoodLevel(10);
        interact(player,target);
        helper.assertTrue(target.getHealth()==10 && player.getFoodData().getFoodLevel()==10,"Retired bite is still active");
        PathData.setLevel(player,PathType.PROPAGATION,100);activate(player,PathType.PROPAGATION);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT,2));
        interact(player,target);
        helper.assertTrue(target.getAge()==0 && player.getMainHandItem().getCount()==2,"Retired single breeding is still active");
        helper.assertTrue(player.server.getCommands().getDispatcher().getRoot().getChild("srps").getChild("summon_bug")==null,
            "Retired summon command remains registered");
        helper.succeed();
    }

    // @GameTest(template = "empty")
    public static void normalBreedingStillRewardsFivePoints(GameTestHelper helper) {
        var player=player(helper);var first=cow(helper);var second=cow(helper);
        first.setInLove(player);second.setInLove(player);
        first.spawnChildFromBreeding(player.serverLevel(),second);
        helper.runAfterDelay(2,() -> {
            helper.assertTrue(PathData.getPathExp(player,PathType.PROPAGATION)==5,"Normal breeding reward changed during cleanup");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void defenseCapsAtNinetyPercent(GameTestHelper helper) {
        var player=player(helper);var target=cow(helper);
        var defense=target.getAttribute(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE);
        defense.setBaseValue(18000);
        helper.assertTrue(target.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE)==9000,"Defense overflow was not clamped");
        target.hurt(player.damageSources().playerAttack(player),10);
        helper.assertTrue(Math.abs(target.getHealth()-9)<0.001,"Defense cap did not reduce damage by ninety percent");
        helper.succeed();
    }

    // @GameTest(template = "empty")
    public static void pointBasedUnlocks(GameTestHelper helper) {
        var destruction=player(helper);
        PathData.setLevel(destruction,PathType.DESTRUCTION,100);
        var first=cow(helper);
        first.hurt(destruction.damageSources().playerAttack(destruction),100);
        var pointsOnly=player(helper);
        PathData.setPathExp(pointsOnly,PathType.DESTRUCTION,25);
        helper.assertTrue(!PathData.get(pointsOnly).selection().unlocked().contains(PathType.DESTRUCTION),"Destruction points alone unlocked without action");
        var second=cow(helper);
        second.hurt(pointsOnly.damageSources().playerAttack(pointsOnly),100);
        var elation=player(helper);
        PathData.setLevel(elation,PathType.ELATION,100);
        PathData.setPathExp(elation,PathType.ELATION,224.99);
        helper.assertTrue(!PathData.get(elation).selection().unlocked().contains(PathType.ELATION),"Elation level or low points unlocked");
        PathData.setPathExp(elation,PathType.ELATION,225);
        helper.assertTrue(PathData.get(elation).selection().unlocked().contains(PathType.ELATION),"Elation 225-point threshold failed");
        PathData.setPathExp(elation,PathType.ELATION,0);
        helper.assertTrue(PathData.get(elation).selection().unlocked().contains(PathType.ELATION),"Spending removed Elation unlock");
        var nihility=player(helper);
        PathData.setPathExp(nihility,PathType.NIHILITY,10000);
        helper.assertTrue(!PathData.get(nihility).selection().unlocked().contains(PathType.NIHILITY),"Nihility still has point fallback");
        net.luoshu.srps.neoforge.path.nihility.NihilityRewards.panaceaConsumed(nihility);
        helper.assertTrue(PathData.get(nihility).selection().unlocked().contains(PathType.NIHILITY),"Nihility special unlock broken");
        helper.runAfterDelay(2,() -> {
            helper.assertTrue(!PathData.get(destruction).selection().unlocked().contains(PathType.DESTRUCTION),"Destruction still used level instead of points");
            helper.assertTrue(PathData.get(pointsOnly).selection().unlocked().contains(PathType.DESTRUCTION)
                && PathData.getLevel(pointsOnly,PathType.DESTRUCTION)==0,"Destruction required level after point threshold");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void newDimensionUnlocksTrailblaze(GameTestHelper helper) {
        var player=player(helper);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent(
            player, net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER));
        helper.assertTrue(PathData.getPathExp(player,PathType.TRAILBLAZE)==600,"First dimension reward incorrect");
        helper.assertTrue(PathData.get(player).selection().unlocked().contains(PathType.TRAILBLAZE),"New dimension failed to unlock below 625");
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent(
            player, net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER));
        helper.assertTrue(PathData.getPathExp(player,PathType.TRAILBLAZE)==600,"Repeated dimension rewarded twice");
        helper.succeed();
    }

    // @GameTest(template = "empty")
    public static void growthRefreshAndOtherSources(GameTestHelper helper) {
        var player=player(helper);
        var health=player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        var external=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("srps","test_external_health");
        health.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(external,7,
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        PathData.setMaxImaginaryEnergy(player,750);
        PathData.setLevel(player,PathType.PRESERVATION,100);
        helper.assertTrue(player.getMaxHealth()==27 && PathData.getMaxImaginaryEnergy(player)==750,"Inactive growth applied");
        activate(player,PathType.PRESERVATION);
        helper.assertTrue(player.getMaxHealth()==47 && PathData.getMaxImaginaryEnergy(player)==1350,"Preservation growth missing");
        helper.assertTrue(player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE)==6000,"Preservation defense incorrect");
        helper.assertTrue(player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.ATTACK)==1,"Old milestone attack remains");
        helper.assertTrue(player.getHealth()==20,"Growth unexpectedly healed player");
        for(int i=0;i<5;i++) {
            PathData.set(player,PathData.get(player));
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
        }
        helper.assertTrue(player.getMaxHealth()==47 && PathData.getMaxImaginaryEnergy(player)==1350,"Repeated refresh stacked growth");
        var growthId=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("srps","path_growth/preservation");
        health.removeModifier(growthId);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
        helper.assertTrue(player.getMaxHealth()==47,"Login failed to rebuild transient growth");
        player.setHealth(47);
        PathData.setImaginaryEnergy(player,1300);
        PathData.setLevel(player,PathType.ELATION,100);
        activate(player,PathType.ELATION);
        helper.assertTrue(player.getMaxHealth()==27 && player.getHealth()==27,"Switch failed to remove health or clamp current health");
        helper.assertTrue(PathData.getMaxImaginaryEnergy(player)==1200 && PathData.getImaginaryEnergy(player)==1200,"Switch capacity incorrect");
        helper.assertTrue(player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE)==0,"Old defense modifier remains");
        helper.assertTrue(player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.ENERGY_RECOVERY)==23.5,"Recovery growth incorrect");
        PathData.setLevel(player,PathType.ELATION,0);
        helper.assertTrue(player.getMaxHealth()==27 && player.getHealth()==27 && PathData.getMaxImaginaryEnergy(player)==750,"Admin downgrade failed");
        PathData.setLevel(player,PathType.ELATION,100);
        MainPathManager.abandon(player,PathType.ELATION);
        helper.assertTrue(player.getMaxHealth()==27 && health.getModifier(external)!=null,"Abandon damaged other health source");
        helper.assertTrue(PathData.getMaxImaginaryEnergy(player)==750,"Abandon damaged independent capacity");
        helper.assertTrue(player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.ATTACK)==1
            && player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE)==0
            && player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.ENERGY_RECOVERY)==1,"Abandon left growth behind");
        helper.succeed();
    }

    // @GameTest(template = "empty")
    public static void milestonesDoNotGrantOldBonuses(GameTestHelper helper) {
        var player=player(helper);
        activate(player,PathType.HUNT);
        for(int level : new int[] {9,49}) {
            PathData.setLevel(player,PathType.HUNT,level);
            PathData.setPathExp(player,PathType.HUNT,10000);
            double health=player.getMaxHealth();
            double attack=player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.ATTACK);
            double defense=player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE);
            PathLeveling.upgrade(player,PathType.HUNT);
            helper.assertTrue(player.getMaxHealth()==health,"Retired milestone health bonus remains");
            helper.assertTrue(player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.ATTACK)==attack
                && player.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE)==defense,"Retired milestone combat bonus remains");
            helper.assertTrue(PathData.getPathExp(player,PathType.HUNT)==10000-(2*level+1),"Milestone charged additional points");
        }
        PathData.setLevel(player,PathType.HUNT,100);
        var before=PathData.get(player);
        boolean refused=false;
        try { PathLeveling.upgrade(player,PathType.HUNT); } catch(IllegalArgumentException expected) {refused=true;}
        helper.assertTrue(refused && before.equals(PathData.get(player)),"Level 101 accepted or charged points");
        helper.succeed();
    }



    // @GameTest(template = "empty")
    public static void growthRecoveryAndRespawn(GameTestHelper helper) {
        var player=player(helper);
        PathData.setLevel(player,PathType.ELATION,100);
        activate(player,PathType.ELATION);
        player.tickCount=19;
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        helper.assertTrue(PathData.getImaginaryEnergy(player)==0,"Recovery ran before twenty ticks");
        player.tickCount=20;
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        helper.assertTrue(PathData.getImaginaryEnergy(player)==23.5,"Recovery did not use growth attribute");
        PathData.setImaginaryEnergy(player,949);
        player.tickCount=40;
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        helper.assertTrue(PathData.getImaginaryEnergy(player)==950,"Recovery exceeded effective capacity");
        player.setHealth(0);
        var reborn=player(helper);
        reborn.restoreFrom(player,false);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(reborn,false));
        helper.assertTrue(PathData.getImaginaryEnergy(reborn)==0 && PathData.getMaxImaginaryEnergy(reborn)==950,"Death energy reset or capacity failed");
        helper.assertTrue(reborn.getMaxHealth()==20 && reborn.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.ENERGY_RECOVERY)==23.5,
            "Death respawn lost or duplicated growth");
        var returned=player(helper);
        returned.restoreFrom(reborn,true);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(returned,true));
        helper.assertTrue(returned.getMaxHealth()==20 && returned.getAttributeValue(net.luoshu.srps.neoforge.initial.SrpsAttributes.ENERGY_RECOVERY)==23.5,
            "Non-death respawn lost growth");
        helper.succeed();
    }









    // @GameTest(template = "empty")
    public static void actualKillRewards(GameTestHelper helper) {
        var player = player(helper);
        var cow = cow(helper);
        cow.hurt(player.damageSources().playerAttack(player), 100);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(PathData.getPathExp(player, PathType.DESTRUCTION) == 2, "Actual passive mob death must award two destruction XP");
            helper.assertTrue(PathData.getPathExp(player, PathType.HUNT) == 0, "Passive mob death unexpectedly awarded hunt XP");
            helper.succeed();
        });
    }

    // @GameTest(template = "empty")
    public static void canceledDeathRewards(GameTestHelper helper) {
        var player = player(helper);
        var cow = cow(helper);
        Consumer<LivingDeathEvent> cancel = event -> {
            if (event.getEntity() == cow) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancel);
        try {
            cow.hurt(player.damageSources().playerAttack(player), 100);
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(PathData.getPathExp(player, PathType.DESTRUCTION) == 0, "Canceled death awarded destruction XP");
            helper.assertTrue(PathData.getPathExp(player, PathType.HUNT) == 0, "Canceled death awarded hunt XP");
            helper.succeed();
        });
    }

    // @GameTest(template = "empty")
    public static void effectiveHealing(GameTestHelper helper) {
        var player = player(helper);
        player.setHealth(18);
        player.heal(10);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(player.getHealth() == 20, "Healing did not reach max health");
            helper.assertTrue(Math.abs(PathData.getPathExp(player, PathType.ABUNDANCE) - 0.1) < 0.000001,
                "Overhealing awarded more than two effective health points");
            helper.succeed();
        });
    }

    // @GameTest(template = "empty")
    public static void canceledHealing(GameTestHelper helper) {
        var player = player(helper);
        player.setHealth(10);
        Consumer<LivingHealEvent> cancel = event -> {
            if (event.getEntity() == player) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancel);
        try {
            player.heal(5);
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(player.getHealth() == 10, "Canceled healing restored health");
            helper.assertTrue(PathData.getPathExp(player, PathType.ABUNDANCE) == 0, "Canceled healing awarded XP");
            helper.succeed();
        });
    }

    // @GameTest(template = "empty", timeoutTicks = 200)
    public static void deathClonePreservesProgress(GameTestHelper helper) {
        var player = player(helper);
        var talents=PathTalentLoadout.EMPTY.with(PathType.TRAILBLAZE,new PathTalentLoadout.Entry(2,java.util.List.of(1,-1,-1,-1,-1)));
        player.setData(SrpsPathData.TALENTS,talents);
        player.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(PathRewards.time(player)+200,0,0));
        PathData.setLevel(player, PathType.HUNT, 30);
        PathRewards.unlock(player, PathType.HUNT);
        PathData.setMaxImaginaryEnergy(player, 750);
        PathData.setImaginaryEnergy(player, 300);
        PathRewards.first(player, "test/first", "persistent");
        PathData.set(player, PathData.get(player).withSelection(PathData.get(player).selection().select(PathType.HUNT)));
        player.setHealth(0);
        var reborn = player(helper);
        reborn.restoreFrom(player, false);
        helper.assertTrue(PathData.getImaginaryEnergy(reborn) == 0, "Death respawn must clear energy");
        helper.assertTrue(PathData.getMaxImaginaryEnergy(reborn) == 750, "Death respawn lost energy cap");
        helper.assertTrue(PathData.getLevel(reborn, PathType.HUNT) == 30, "Death respawn lost path progress");
        helper.assertTrue(PathData.get(reborn).selection().primary().orElseThrow() == PathType.HUNT,
            "Death respawn lost primary path");
        helper.assertTrue(reborn.getData(SrpsPathData.HISTORY).contains("test/first", "persistent"), "Death respawn lost first-discovery history");
        helper.assertTrue(reborn.getData(SrpsPathData.TALENTS).equals(talents),"Death lost owned tiers or selected lower-tier slot");
        helper.assertTrue(reborn.getData(SrpsPathData.TALENT_RUNTIME).equals(PathTalentRuntime.EMPTY),"Death copied an active detector timer");
        helper.succeed();
    }

    // @GameTest(template = "empty")
    public static void conversionAndRejectedConversion(GameTestHelper helper) {
        var player = player(helper);
        PathData.setLevel(player, PathType.HUNT, 10);
        PathData.setPathExp(player, PathType.HUNT, 200);
        PathRewards.unlock(player, PathType.NIHILITY);
        NihilityConversion.convert(player, PathType.HUNT, 100);
        helper.assertTrue(PathData.getPathExp(player, PathType.HUNT) == 100 && PathData.getLevel(player, PathType.HUNT) == 10,
            "Conversion did not consume source XP and preserve level");
        helper.assertTrue(PathData.getPathExp(player, PathType.NIHILITY) == 50 && player.getHealth() == 10,
            "Conversion output or health cost was incorrect");
        var before = PathData.get(player);
        boolean refused = false;
        try {
            NihilityConversion.convert(player, PathType.HUNT, 1000);
        } catch (IllegalArgumentException expected) {
            refused = true;
        }
        helper.assertTrue(refused && before.equals(PathData.get(player)) && player.getHealth() == 10,
            "Rejected conversion partially changed health or progress");
        helper.succeed();
    }

    // @GameTest(template = "empty")
    public static void manualLeveling(GameTestHelper helper) {
        var player = player(helper);
        PathData.setPathExp(player, PathType.HUNT, 100);
        helper.assertTrue(PathData.getLevel(player, PathType.HUNT) == 0, "Balance automatically increased level");
        PathLeveling.upgrade(player, PathType.HUNT);
        helper.assertTrue(PathData.getLevel(player, PathType.HUNT) == 1 && PathData.getPathExp(player, PathType.HUNT) == 99,
            "First upgrade cost was not one point");
        PathData.setPathExp(player, PathType.HUNT, 0);
        var before = PathData.get(player);
        boolean refused = false;
        try { PathLeveling.upgrade(player, PathType.HUNT); } catch (IllegalArgumentException expected) { refused = true; }
        helper.assertTrue(refused && PathData.get(player).equals(before), "Rejected upgrade changed data");
        helper.succeed();
    }

    // @GameTest(template = "empty")
    public static void primaryPathCurse(GameTestHelper helper) {
        var player = player(helper);
        PathRewards.unlock(player, PathType.HUNT);
        PathRewards.unlock(player, PathType.DESTRUCTION);
        MainPathManager.select(player, PathType.HUNT);
        var curse = net.luoshu.srps.neoforge.initial.SrpsEffects.WEATHERING_CURSE;
        helper.assertTrue(!player.hasEffect(curse), "First selection applied curse");
        MainPathManager.select(player, PathType.DESTRUCTION);
        helper.assertTrue(player.getEffect(curse).getDuration() == 1200, "Switch did not apply 60 second curse");
        net.luoshu.srps.neoforge.path.general.progression.WeatheringCurseEffect.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.WITHER), "Curse did not sustain wither");
        MainPathManager.abandon(player, PathType.DESTRUCTION);
        helper.assertTrue(PathData.get(player).selection().primary().isEmpty(), "Abandon did not clear primary path");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void independentCombatAttributes(GameTestHelper helper) {
        var player = player(helper);
        var attrs = net.luoshu.srps.neoforge.initial.SrpsAttributes.ATTACK;
        player.getAttribute(attrs).setBaseValue(5000);
        var target = cow(helper);
        target.hurt(player.damageSources().playerAttack(player), 1);
        helper.assertTrue(target.getHealth() == 5, "Attack 5000 did not produce 500 percent damage");
        var defended = cow(helper);
        defended.getAttribute(net.luoshu.srps.neoforge.initial.SrpsAttributes.DEFENSE).setBaseValue(8000);
        player.getAttribute(attrs).setBaseValue(1);
        defended.hurt(player.damageSources().playerAttack(player), 10);
        helper.assertTrue(Math.abs(defended.getHealth() - 8) < 0.001, "Defense 8000 did not reduce damage by 80 percent");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void disabledPathsCannotRewardSelectOrApplyGrowth(GameTestHelper helper) {
        var p = player(helper);
        for (var path : PathType.values()) {
            if (path.enabled()) continue;
            var saved = PathData.get(p).withProgress(path, new PathProgress(1000, 100))
                .withSelection(net.luoshu.srps.neoforge.path.general.data.PathSelection.EMPTY.unlock(path).select(path));
            PathData.set(p, saved);
            helper.assertTrue(PathGrowth.activePaths(PathData.get(p).selection()).isEmpty(), "Disabled saved primary still active");
            helper.assertTrue(!PathDetectorTalents.eligible(p, path), "Disabled detector eligible");
            helper.assertTrue(p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).getValue() == 20,
                "Disabled saved primary grants health");
            PathRewards.grant(p, path, 100);
            helper.assertTrue(PathData.getPathExp(p, path) == 1000, "Disabled path received points");
            rejectsTalent(helper, () -> MainPathManager.select(p, path));
            rejectsTalent(helper, () -> PathLeveling.upgrade(p, path));
            rejectsTalent(helper, () -> net.luoshu.srps.neoforge.ui.PathMenu.open(p, path));
            rejectsTalent(helper, () -> NihilityConversion.convert(p, PathType.TRAILBLAZE, 100));
        }
        PathRewards.unlock(p, PathType.TRAILBLAZE);
        MainPathManager.select(p, PathType.TRAILBLAZE);
        MainPathManager.abandon(p, PathType.TRAILBLAZE);
        helper.assertTrue(!p.hasEffect(net.luoshu.srps.neoforge.initial.SrpsEffects.WEATHERING_CURSE), "Disabled curse applied");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void playerMenuConstructsOnServer(GameTestHelper helper) {
        var player = player(helper);
        var menu = net.luoshu.srps.neoforge.ui.PathMenu.create(player);
        helper.assertTrue(menu.ui.rootElement.select(".skill-tree").findAny().isEmpty(), "Skill tree is still embedded in path management");
        var tree = net.luoshu.srps.neoforge.ui.PathSkillTreeMenu.create(player, PathType.TRAILBLAZE);
        helper.assertTrue(tree.ui.rootElement.select(".skill-tree").count() == 1, "Standalone skill tree missing");
        helper.assertTrue(net.luoshu.srps.neoforge.ui.PathMenu.create(player, PathType.TRAILBLAZE).ui.rootElement.select("#open-skill-tree-trailblaze").count() == 1, "Skill tree button missing");
        for(var path : PathType.ENABLED) {
            var dossier=net.luoshu.srps.neoforge.ui.PathMenu.create(player,path).ui.rootElement;
            var ability=net.luoshu.srps.neoforge.ui.PathAbilityMenu.create(player,path).ui.rootElement;
            helper.assertTrue(ability.select("#ability-back").count()==1,"Ability menu cannot construct on server for "+path);
            if(net.luoshu.srps.neoforge.path.general.talent.PathTalentRules.supported(path))
                helper.assertTrue(ability.select(".ability-port").count()==5+2*net.luoshu.srps.neoforge.path.general.talent.PathTalentRules.configurableAffixes(path).size(),"Interface or affix ports missing for "+path);
            helper.assertTrue(dossier.select(".path-info-tab").count()==2,"Two information buttons missing for "+path);
            helper.assertTrue(dossier.select(".point-source").count()==net.luoshu.srps.neoforge.ui.PathPointSources.entries(path).size(),
                "Point source entries missing for "+path);
        }
        helper.succeed();
    }


}


