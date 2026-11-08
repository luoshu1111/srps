package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector2f;
import org.joml.Vector3f;
import java.util.function.Consumer;

// 真实鼠标回归树内购买、时长分支、跨页面同步及右键返回。
@EventBusSubscriber(modid=SrpsNeoForge.MOD_ID,value=Dist.CLIENT)
public final class BranchUISmokeTest {
    private static int stage,ticks,pathIndex,guiScale,panAttempts;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(Boolean.getBoolean("srps.holdPurchaseSmoke"))return;
        if(Boolean.getBoolean("srps.exclusiveSmoke"))return;
        if(Boolean.getBoolean("srps.earlyPathsSmoke"))return;
        if(!Boolean.getBoolean("srps.branchSmoke"))return;
        var mc=Minecraft.getInstance();
        if(++ticks>1800)throw new IllegalStateException("Branch UI timeout "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:stage==4 || stage==10 || stage==13 || stage==24?80:25))return;
        if(stage==0) {guiScale=mc.options.guiScale().get();setup();next();return;}
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        if(!visiblePurchase(screen)) {ticks=0;return;}
        System.out.println("Branch UI stage "+stage+" path "+path());
        switch(stage) {
            case 1 -> canvas(screen).focusLevel(20);
            case 2 -> {
                shot("merged");require(screen.getMenu().getModularUI().select("#tree-duration-hub-20").findAny().isEmpty(),"Duplicate duration hub retained");
                var scroll=screen.getMenu().getModularUI().select(".tree-sidebar-details",com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView.class).findFirst().orElseThrow();
                float x=scroll.viewPort.getContentX()+scroll.viewPort.getContentWidth()/2,y=scroll.viewPort.getContentY()+scroll.viewPort.getContentHeight()/2;
                var ui=screen.getMenu().getModularUI();
                var mouse=new org.joml.Matrix4f(ui.getLastDrawPose()).invert().transformPosition(new Vector3f(x,y,0));
                ui.refreshHoveredElement(mouse.x,mouse.y);screen.mouseMoved(x,y);screen.mouseScrolled(x,y,0,-8);
                click(screen,"tree-specialty-affix");
            }
            case 3 -> {
                var scroll=screen.getMenu().getModularUI().select(".tree-sidebar-details",com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView.class).findFirst().orElseThrow();
                if(scroll.getContainerHeight()>scroll.viewPort.getContentHeight()+1)require(scroll.verticalScroller.getValue()>0,"Sidebar overflow cannot scroll");
                shot("sidebar-scrolled");require(canvas(screen).isDisplayed(),"Opening affix hid canvas");click(screen,"tree-buy-"+base()+"-1");
            }
            case 4 -> {require(points()==490,"Inline specialty purchase failed");shot("specialty");back(screen);}
            case 5 -> click(screen,"tree-buy-duration-20");
            case 6 -> {require(points()==480 && seconds()==15,"Direct duration purchase failed");shot("duration");server(p -> PathData.setLevel(p,path(),30));canvas(screen).focusLevel(30);}
            case 7 -> click(screen,"tree-common-library");
            case 8 -> {
                for(var affix:PathTalentRules.availableAffixes(path()))require(element(screen,"tree-affix-"+affix.getSerializedName()).getParent().isDisplayed(),"Common affix missing");
                require(screen.getMenu().getModularUI().select("#tree-common-combat").findAny().isEmpty(),"Category intermediary retained");
                shot("library");click(screen,"tree-affix-damage");
            }
            case 9 -> click(screen,"tree-buy-damage-0");
            case 10 -> {require(points()==470,"Inline common purchase failed");shot("damage");back(screen);back(screen);click(screen,"skill-tree-ability-editor");}
            case 11 -> click(screen,"affix-toggle-"+base());
            case 12 -> click(screen,"affix-buy-"+base()+"-2");
            case 13 -> {require(points()==450,"Editor purchase failed");shot("editor-navigation");click(screen,"ability-skill-tree");}
            case 14 -> canvas(screen).focusLevel(20);
            case 15 -> click(screen,"tree-specialty-affix");
            case 16 -> {require(!element(screen,"tree-buy-"+base()+"-2").isActive(),"Shared unlock lost");back(screen);canvas(screen).focusLevel(30);}
            case 17 -> click(screen,"tree-buy-duration-30");
            case 18 -> {require(points()==430 && seconds()==20,"Second duration failed");Minecraft.getInstance().options.guiScale().set(2);Minecraft.getInstance().resizeDisplay();}
            case 19 -> canvas(screen).focusLevel(30);
            case 20 -> click(screen,"tree-common-library");
            case 21 -> {canvas(screen).panTo(canvas(screen).getOffsetX(),-140);shot("scale-2");}
            case 22 -> {shot("library-full");click(screen,"tree-affix-armor_repair");}
            case 23 -> click(screen,"tree-buy-armor_repair-0");
            case 24 -> {require(points()==420,"Recovery affix purchase failed");require(element(screen,"tree-buy-armor_repair-9").isActive() && PathDetectorTalents.unlockedTier(Minecraft.getInstance().player,path(),AffixType.ARMOR_REPAIR)==0,"High repair tier must allow cumulative purchase without granting ownership");shot("repair");back(screen);back(screen);canvas(screen).focusLevel(100);}
            case 25 -> {require(!element(screen,"tree-buy-duration-100").isActive(),"Locked duration selectable");shot("level-100");back(screen);}
            case 26 -> {
                require(screen.getMenu().getModularUI().select("#path-page-"+path().getSerializedName()).findAny().isPresent(),"Right-click did not return detail");
                mc.options.guiScale().set(guiScale);mc.resizeDisplay();
                if(++pathIndex<2) {setup();stage=1;ticks=0;return;}
                System.out.println("Branch UI smoke completed: inline purchases, merged nodes, eight affixes, recovery tiers, shared records, pan, right-click and scales 2/3.");mc.stop();return;
            }
        }
        next();
    }
    private static void next() {stage++;ticks=0;panAttempts=0;}
    private static PathType path() {return pathIndex==0?PathType.TRAILBLAZE:PathType.PRESERVATION;}
    private static String base() {return PathTalentRules.baseAffix(path()).getSerializedName();}
    private static double points() {return PathData.getPathExp(Minecraft.getInstance().player,path());}
    private static int seconds() {return PathTalentDurationUpgrades.seconds(Minecraft.getInstance().player,path());}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException("Branch stage "+stage+": "+message);}
    private static void setup() {server(p -> {
        p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);p.setData(SrpsPathData.TALENT_DURATIONS,PathTalentDurations.EMPTY);
        PathRewards.unlock(p,path());PathData.setLevel(p,path(),20);PathData.setPathExp(p,path(),500);MainPathManager.select(p,path());PathSkillTreeMenu.open(p,path());
    });}
    private static void server(Consumer<ServerPlayer> action) {var mc=Minecraft.getInstance();var id=mc.player.getUUID();mc.getSingleplayerServer().execute(() -> action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)));}
    private static UIElement element(ModularUIContainerScreen screen,String id) {return screen.getMenu().getModularUI().select("#"+id).findFirst().orElseThrow();}
    private static PathTreeCanvas canvas(ModularUIContainerScreen screen) {return (PathTreeCanvas)element(screen,"path-tree-canvas");}
    private static boolean visiblePurchase(ModularUIContainerScreen screen) {
        String id=switch(stage) {
            case 2,15 -> "tree-specialty-affix";
            case 3 -> "tree-buy-"+base()+"-1";
            case 5 -> "tree-buy-duration-20";
            case 7,20 -> "tree-common-library";
            case 8 -> "tree-affix-damage";
            case 9 -> "tree-buy-damage-0";
            case 17 -> "tree-buy-duration-30";
            case 22 -> "tree-affix-armor_repair";
            case 23 -> "tree-buy-armor_repair-0";
            case 24 -> "tree-buy-armor_repair-9";
            case 25 -> "tree-buy-duration-100";
            default -> null;
        };
        if(id==null)return true;
        var target=element(screen,id);var canvas=canvas(screen);var ui=screen.getMenu().getModularUI();
        var center=target.localToWorld(new Vector2f(target.getPositionX()+9,target.getPositionY()+9));
        float left=canvas.getContentX()+12,top=canvas.getContentY()+12;
        float right=left+canvas.getContentWidth()-24,bottom=top+canvas.getContentHeight()-24;
        if(center.x>=left-.5f && center.x<=right+.5f && center.y>=top-.5f && center.y<=bottom+.5f)return true;
        require(++panAttempts<=12,"Cannot pan to "+id+" at "+center+" within "+left+","+top+","+right+","+bottom);
        float dx=center.x<left?left-center.x:center.x>right?right-center.x:0;
        float dy=center.y<top?top-center.y:center.y>bottom?bottom-center.y:0;
        dx=Math.clamp(dx,-50,50);dy=Math.clamp(dy,-50,50);
        float x=(left+right)/2,y=(top+bottom)/2;
        var from=ui.getLastDrawPose().transformPosition(new Vector3f(x,y,0));
        var to=ui.getLastDrawPose().transformPosition(new Vector3f(x+dx,y+dy,0));
        ui.refreshHoveredElement(x,y);screen.mouseClicked(from.x,from.y,2);
        for(int i=1;i<=8;i++) {
            float t=i/8f,px=from.x+(to.x-from.x)*t,py=from.y+(to.y-from.y)*t;
            ui.refreshHoveredElement(x+dx*t,y+dy*t);screen.mouseMoved(px,py);
            screen.mouseDragged(px,py,2,(to.x-from.x)/8,(to.y-from.y)/8);
        }
        screen.mouseReleased(to.x,to.y,2);return false;
    }
    private static void click(ModularUIContainerScreen screen,String id) {
        var element=element(screen,id);var ui=screen.getMenu().getModularUI();
        var world=element.localToWorld(new Vector2f(element.getPositionX()+element.getSizeWidth()/2,element.getPositionY()+element.getSizeHeight()/2));
        var point=ui.getLastDrawPose().transformPosition(new Vector3f(world.x,world.y,0));
        screen.mouseMoved(point.x,point.y);ui.refreshHoveredElement(world.x,world.y);
        screen.mouseClicked(point.x,point.y,0);screen.mouseReleased(point.x,point.y,0);
    }
    private static void back(ModularUIContainerScreen screen) {
        var event=new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(screen,10,10,1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);require(event.isCanceled(),"Right-click not handled");
    }
    private static void shot(String name) {var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"branch-"+path().getSerializedName()+"-"+name+".png",mc.getMainRenderTarget(),message -> {});}
}
