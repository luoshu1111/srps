package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import java.util.List;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.ui.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.PathAbilityCanvas;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import static net.luoshu.srps.neoforge.ExclusiveUISmokeTest.*;

// 在真实菜单回归删除接口、重新配置触发器和删除技能节点。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class AbilityDeletionUISmokeTest {
    private static final PathType PATH=PathType.TRAILBLAZE;
    private static int stage,ticks;
    private static volatile Throwable failure;
    private AbilityDeletionUISmokeTest() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.abilityDeletionSmoke"))return;
        var mc=Minecraft.getInstance();
        if(failure!=null)throw new IllegalStateException("Deletion server assertion",failure);
        if(++ticks>1200)throw new IllegalStateException("Deletion UI timeout "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:30))return;
        if(stage==0) {
            var id=mc.player.getUUID();mc.getSingleplayerServer().execute(() -> {
                try {
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                    PathRewards.unlock(p,PATH);PathData.setLevel(p,PATH,40);MainPathManager.select(p,PATH);
                    p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);p.setData(SrpsPathData.ABILITY_DESIGNS,PathAbilityDesign.EMPTY);
                    PathData.setPathExp(p,PATH,1000);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
                    PathDetectorTalents.configureRule(p,PATH,0,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));
                    PathAbilityCircuits.place(p,PATH,"root.0",new PathAbilityDesign.Node("delete-count",PathAbilityDesign.Kind.COUNT,AffixType.SPEED,0,PathAbilityRule.Modifier.LOW_HEALTH,250,160));
                    PathAbilityCircuits.place(p,PATH,"delete-count",new PathAbilityDesign.Node("effect.speed",PathAbilityDesign.Kind.AFFIX,AffixType.SPEED,2,PathAbilityRule.Modifier.LOW_HEALTH,360,40));
                    PathAbilityMenu.open(p,PATH);
                } catch(Throwable error) {failure=error;}
            });
        } else if(mc.screen instanceof ModularUIContainerScreen screen) {
            System.out.println("Deletion UI stage "+stage);
            switch(stage) {
                case 1 -> {click(screen,"ability-conditions-0");stage=100;ticks=0;return;}
                case 100 -> click(screen,"ability-link-modifier-sneaking");
                case 101 -> {
                    click(screen,"ability-interface-0");
                    require(!element(screen,"ability-trigger-sprint").isDisplayed(),"Sneaking allowed sprint");
                }
                case 102 -> {click(screen,"ability-link-cancel");click(screen,"ability-interface-1");}
                case 103 -> {
                    require(element(screen,"ability-trigger-sprint").isDisplayed(),"Switching interface did not restore hidden trigger");
                    click(screen,"ability-trigger-sprint");click(screen,"ability-conditions-1");
                }
                case 104 -> {
                    require(!element(screen,"ability-link-modifier-sneaking").isDisplayed(),"Sprint allowed sneaking");
                    click(screen,"ability-link-cancel");click(screen,"ability-conditions-0");
                }
                case 105 -> {
                    require(element(screen,"ability-link-modifier-sneaking").isDisplayed(),"Switching interface did not restore hidden condition");
                    click(screen,"ability-link-modifier-grounded");
                }
                case 106 -> {
                    require(!element(screen,"ability-link-modifier-airborne").isDisplayed(),"Mutually exclusive condition remained visible");
                    click(screen,"ability-link-modifier-grounded");
                }
                case 107 -> {
                    require(element(screen,"ability-link-modifier-airborne").isDisplayed(),"Removing condition did not restore hidden alternative");
                    if(Boolean.getBoolean("srps.ruleChoicesSmoke")) {
                        System.out.println("Rule choices UI passed: hidden triggers and conditions recover across interfaces and draft changes");
                        mc.stop();return;
                    }
                    click(screen,"ability-link-cancel");click(screen,"ability-unlink-0");stage=2;ticks=0;return;
                }
                case 2 -> {
                    require(element(screen,"ability-interface-row-0").isDisplayed(),"Deleting connection hid interface");
                    click(screen,"ability-interface-0");
                }
                case 3 -> {
                    require(element(screen,"ability-trigger-hit").isDisplayed(),"Replacement trigger unavailable");
                    click(screen,"ability-trigger-hit");click(screen,"ability-link-confirm");
                }
                case 4 -> {
                    require(PathDetectorTalents.slot(mc.player,PATH,0).rule().trigger()==PathAbilityRule.Trigger.HIT,"Replacement trigger was not saved");
                    click(screen,"graph-remove-delete-count");
                }
                case 5 -> {
                    require(PathAbilityCircuits.graph(mc.player,PATH).nodes().stream().noneMatch(n -> n.id().equals("delete-count")),"Module cross did not delete node");
                    click(screen,"graph-disconnect-speed");
                }
                case 6 -> {
                    require(!element(screen,"affix-card-speed").isDisplayed(),"Skill cross left card visible");
                    require(PathAbilityCircuits.graph(mc.player,PATH).nodes().stream().noneMatch(n -> n.id().equals("effect.speed")),"Skill cross left saved node");
                    click(screen,"ability-port-0");
                }
                case 7 -> {
                    require(element(screen,"graph-add-effect-speed").isDisplayed(),"Deleted skill cannot be added again");
                    require(PathDetectorTalents.unlockedTier(mc.player,PATH,AffixType.SPEED)==2,"Deleting skill lost purchased tier");
                    click(screen,"graph-category-skill");stage=70;ticks=0;return;
                }
                case 70 -> {click(screen,"graph-add-effect-speed");stage=8;ticks=0;return;}
                case 8 -> {
                    require(element(screen,"graph-placement-preview").isDisplayed(),"Reinstall did not start placement");
                    var canvas=(PathAbilityCanvas)element(screen,"ability-canvas");
                    var local=canvas.contentRoot.localToWorld(new org.joml.Vector2f(canvas.contentRoot.getPositionX()+470,canvas.contentRoot.getPositionY()+73));
                    var at=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new org.joml.Vector3f(local.x,local.y,0));
                    hover(screen,new org.joml.Vector2f(at.x,at.y));screen.mouseClicked(at.x,at.y,0);screen.mouseReleased(at.x,at.y,0);
                }
                case 9 -> {
                    require(PathAbilityCircuits.installedTier(mc.player,PATH,AffixType.SPEED)==2,"Reinstall did not restore owned skill");
                    click(screen,"graph-disconnect-speed");
                }
                case 10 -> {
                    require(!element(screen,"affix-card-speed").isDisplayed(),"Second deletion left skill visible");
                    require(PathAbilityCircuits.installedTier(mc.player,PATH,AffixType.SPEED)<0,"Deleted skill still executes");
                    click(screen,"ability-unlink-0");
                }
                case 11 -> click(screen,"ability-interface-0");
                case 12 -> {click(screen,"ability-trigger-hurt");click(screen,"ability-link-confirm");}
                case 13 -> {
                    require(PathDetectorTalents.slot(mc.player,PATH,0).rule().trigger()==PathAbilityRule.Trigger.HURT,"Second replacement trigger was not saved");
                    var id=mc.player.getUUID();mc.getSingleplayerServer().execute(() -> PathAbilityMenu.open(mc.getSingleplayerServer().getPlayerList().getPlayer(id),PATH));
                }
                case 14 -> {
                    require(!element(screen,"affix-card-speed").isDisplayed(),"Reopening restored deleted skill");
                    require(PathAbilityCircuits.graph(mc.player,PATH).nodes().isEmpty(),"Reopening restored deleted nodes");
                    click(screen,"ability-port-0");
                }
                case 15 -> {
                    require(element(screen,"graph-add-effect-speed").isDisplayed(),"Reopening blocked deleted skill");
                    System.out.println("Ability deletion UI passed: trigger replacement, module deletion, repeated skill deletion/reinstall and persistence");mc.stop();return;
                }
                default -> throw new IllegalStateException("Deletion stage "+stage);
            }
            System.out.println("Deletion status: "+((Label)element(screen,"ability-status")).getText().getString());
        } else return;
        stage++;ticks=0;
    }
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
}
