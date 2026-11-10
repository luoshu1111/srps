package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 在独立服务端测试世界验证命途交互与实际实体事件。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PathGameplayTests {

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

    @GameTest(template = "empty")
    public static void retiredSproutDoesNotAlterExhaustion(GameTestHelper helper) {
        var player=player(helper);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        activate(player,SrpsPaths.TRAILBLAZE);
        PathData.setLevel(player,SrpsPaths.TRAILBLAZE,9);
        player.setOnGround(true);player.setSprinting(true);
        player.getFoodData().setExhaustion(0);
        player.checkMovementStatistics(1,0,0);
        helper.assertTrue(player.getFoodData().getExhaustionLevel()>0,"Level nine unexpectedly exempted sprinting");
        PathData.setLevel(player,SrpsPaths.TRAILBLAZE,10);
        player.getFoodData().setExhaustion(0);
        player.checkMovementStatistics(1,0,0);
        helper.assertTrue(player.getFoodData().getExhaustionLevel()>0,"Retired sprout still exempts sprint movement");
        player.getFoodData().setExhaustion(0);player.jumpFromGround();
        helper.assertTrue(player.getFoodData().getExhaustionLevel()>0,"Retired sprout still exempts sprint jumping");
        player.getFoodData().setExhaustion(0);
        player.causeFoodExhaustion(0.5F);
        helper.assertTrue(player.getFoodData().getExhaustionLevel()==0.5F,"Unrelated exhaustion was exempted");
        player.setSprinting(false);player.getFoodData().setExhaustion(0);
        player.jumpFromGround();
        helper.assertTrue(Math.abs(player.getFoodData().getExhaustionLevel()-0.05F)<0.00001,"Normal jumping exhaustion changed");
        MainPathManager.abandon(player,SrpsPaths.TRAILBLAZE);
        player.setOnGround(true);player.setSprinting(true);player.getFoodData().setExhaustion(0);
        player.checkMovementStatistics(1,0,0);
        helper.assertTrue(player.getFoodData().getExhaustionLevel()>0,"Inactive sprout remained active");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void defenseCapsAtNinetyPercent(GameTestHelper helper) {
        var player=player(helper);var target=cow(helper);
        var defense=target.getAttribute(net.luoshu.srps.neoforge.registry.SrpsAttributes.DEFENSE);
        defense.setBaseValue(18000);
        helper.assertTrue(target.getAttributeValue(net.luoshu.srps.neoforge.registry.SrpsAttributes.DEFENSE)==9000,"Defense overflow was not clamped");
        target.hurt(player.damageSources().playerAttack(player),10);
        helper.assertTrue(Math.abs(target.getHealth()-9)<0.001,"Defense cap did not reduce damage by ninety percent");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void newDimensionUnlocksTrailblaze(GameTestHelper helper) {
        var player=player(helper);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent(
            player, net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER));
        helper.assertTrue(PathData.getPathExp(player,SrpsPaths.TRAILBLAZE)==600,"First dimension reward incorrect");
        helper.assertTrue(PathData.get(player).selection().unlocked().contains(SrpsPaths.TRAILBLAZE),"New dimension failed to unlock below 625");
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent(
            player, net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER));
        helper.assertTrue(PathData.getPathExp(player,SrpsPaths.TRAILBLAZE)==600,"Repeated dimension rewarded twice");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void independentCombatAttributes(GameTestHelper helper) {
        var player = player(helper);
        var attrs = net.luoshu.srps.neoforge.registry.SrpsAttributes.ATTACK;
        player.getAttribute(attrs).setBaseValue(5000);
        var target = cow(helper);
        target.hurt(player.damageSources().playerAttack(player), 1);
        helper.assertTrue(target.getHealth() == 5, "Attack 5000 did not produce 500 percent damage");
        var defended = cow(helper);
        defended.getAttribute(net.luoshu.srps.neoforge.registry.SrpsAttributes.DEFENSE).setBaseValue(8000);
        player.getAttribute(attrs).setBaseValue(1);
        defended.hurt(player.damageSources().playerAttack(player), 10);
        helper.assertTrue(Math.abs(defended.getHealth() - 8) < 0.001, "Defense 8000 did not reduce damage by 80 percent");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void playerMenuConstructsOnServer(GameTestHelper helper) {
        var player = player(helper);
        var menu = net.luoshu.srps.neoforge.ui.overview.PathMenu.create(player);
        helper.assertTrue(menu.ui.rootElement.select(".skill-tree").findAny().isEmpty(), "Skill tree is still embedded in path management");
        var tree = net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu.create(player, SrpsPaths.TRAILBLAZE);
        helper.assertTrue(tree.ui.rootElement.select(".skill-tree").count() == 1, "Standalone skill tree missing");
        var treeRoot=tree.ui.rootElement;
        helper.assertTrue(treeRoot.select(".level-node").count()==100,"Skill tree level trunk missing");
        for(int level=20;level<=100;level+=10)helper.assertTrue(treeRoot.select("#tree-buy-duration-"+level).findAny().isEmpty(),"Removed duration branch remains");
        helper.assertTrue(treeRoot.select("#tree-specialty-affix").count()==0,"Retired specialty branch remains");
        helper.assertTrue(treeRoot.select("#tree-common-library").count()==0 && treeRoot.select("#tree-exclusive-library").count()==0,"Retired library entrances remain");
        for(var branch:net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan.forPath(SrpsPaths.TRAILBLAZE).branches())
            helper.assertTrue(treeRoot.select("#tree-buy-interface-"+branch.id()).count()==1,"Interface growth branch missing");
        helper.assertTrue(treeRoot.select(".branch-affix-node").findAny().isEmpty() && treeRoot.select(".branch-rank-node").findAny().isEmpty(),"Removed internal skill nodes remain");
        helper.assertTrue(net.luoshu.srps.neoforge.ui.overview.PathMenu.create(player, SrpsPaths.TRAILBLAZE).ui.rootElement.select("#open-skill-tree-trailblaze").count() == 1, "Skill tree button missing");
        for(var path : PathType.enabledValues()) {
            var dossier=net.luoshu.srps.neoforge.ui.overview.PathMenu.create(player,path).ui.rootElement;
            var ability=net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu.create(player,path).ui.rootElement;
            helper.assertTrue(ability.select("#ability-back").count()==1,"Ability menu cannot construct on server for "+path);
            if(net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySources.supported(path))
                helper.assertTrue(ability.select(".ability-port").count()==5,"Interface or affix ports missing for "+path);
            helper.assertTrue(dossier.select(".path-info-tab").count()==2,"Two information buttons missing for "+path);
            helper.assertTrue(dossier.select(".point-source").count()==net.luoshu.srps.neoforge.ui.overview.PathPointSources.entries(path).size(),
                "Point source entries missing for "+path);
        }
        helper.succeed();
    }

}

