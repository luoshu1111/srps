package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector2f;
import org.joml.Vector3f;
import static net.luoshu.srps.neoforge.ExclusiveUISmokeTest.*;

// 真实鼠标验证快速平移、长按框选、整组移动删除与原版缩放。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class SelectionUISmokeTest {
    private static int stage,ticks,original;
    private static volatile Throwable failure;
    private static Vector2f start;
    private static float offset;
    private static float fittedWidth;
    private static float baselineWidth,baselineHeight;
    private static Vector2f beforeScroll;
    private static float originalLayoutWidth,originalLayoutHeight,titlePixels;
    private static double firstGuiScale;
    private static final PathType PATH=PathType.TRAILBLAZE;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.selectionSmoke"))return;
        var mc=Minecraft.getInstance();if(failure!=null)throw new IllegalStateException(failure);
        if(++ticks>1200)throw new IllegalStateException("Selection timeout "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:15))return;
        if(stage==0) {
            PathUiConfig.SCALE.set(1.0);
            original=mc.options.guiScale().get();mc.options.guiScale().set(2);mc.resizeDisplay();
            mc.getSingleplayerServer().execute(() -> {try {
                var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());PathRewards.unlock(p,PATH);PathData.setLevel(p,PATH,40);
                p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);p.setData(SrpsPathData.ABILITY_DESIGNS,PathAbilityDesign.EMPTY);
                PathData.setPathExp(p,PATH,1000);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
                var effect=new PathAbilityDesign.Node("effect.speed",PathAbilityDesign.Kind.AFFIX,AffixType.SPEED,2,PathAbilityRule.Modifier.LOW_HEALTH,540,100);
                PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(PathAbilityDesign.Node.module("one",PathAbilityDesign.Kind.COUNT,300,100),PathAbilityDesign.Node.module("two",PathAbilityDesign.Kind.RATIO,420,100),effect),List.of()));
                PathAbilityMenu.open(p,PATH);
            }catch(Throwable t) {failure=t;}});next();return;
        }
        if(stage==12 && mc.screen instanceof me.shedaniel.clothconfig2.gui.ClothConfigScreen config) {
            shot("cloth-config");
            var entry=(me.shedaniel.clothconfig2.gui.entries.IntegerSliderEntry)config.getCategorizedEntries().values().iterator().next().getFirst();
            entry.setValue(200);config.saveAll(false);
            require(Math.abs(PathUiConfig.SCALE.get()-2)<.001,"Cloth Config did not apply 200%");
            try {
                require(java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("config/srps-client.toml")).contains("pathUiScale = 2.0"),"Cloth Config did not persist 200%");
            } catch(java.io.IOException error) {throw new IllegalStateException(error);}
            mc.setScreen(null);mc.resizeDisplay();
            mc.getSingleplayerServer().execute(() -> PathAbilityMenu.open(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()),PATH));
            next();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        var canvas=(PathAbilityCanvas)element(screen,"ability-canvas");
        System.out.println("Selection UI stage "+stage);
        switch(stage) {
            case 1 -> {
                var shell=element(screen,"ability-shell");originalLayoutWidth=shell.getSizeWidth();originalLayoutHeight=shell.getSizeHeight();
                titlePixels=titlePixels(screen);firstGuiScale=mc.getWindow().getGuiScale();
                offset=canvas.getOffsetX();start=point(screen,canvas,280,230);hover(screen,start);screen.mouseClicked(start.x,start.y,0);
                var end=new Vector2f(start).add(25,0);hover(screen,end);screen.mouseDragged(end.x,end.y,0,25,0);screen.mouseReleased(end.x,end.y,0);
                require(canvas.getOffsetX()!=offset,"Fast drag did not pan immediately");canvas.resetView();
            }
            case 2 -> {start=point(screen,canvas,280,85);hover(screen,start);screen.mouseClicked(start.x,start.y,0);}
            case 3 -> {
                var end=point(screen,canvas,790,175);hover(screen,end);screen.mouseDragged(end.x,end.y,0,end.x-start.x,end.y-start.y);screen.mouseReleased(end.x,end.y,0);
            }
            case 4 -> {
                require(element(screen,"graph-selection-toolbar").isDisplayed(),"Hold drag failed to select");
                require(((com.lowdragmc.lowdraglib2.gui.ui.elements.Button)element(screen,"graph-selection-delete")).text.getText().getString().contains("3"),"Mixed selection missed skill");shot("selected");
                start=center(screen,element(screen,"graph-title-one"));var end=new Vector2f(start).add(18,12);
                hover(screen,start);screen.mouseClicked(start.x,start.y,0);hover(screen,end);screen.mouseDragged(end.x,end.y,0,18,12);screen.mouseReleased(end.x,end.y,0);
            }
            case 5 -> {
                var nodes=PathAbilityCircuits.graph(mc.player,PATH).nodes();require(nodes.get(0).x()>300 && nodes.get(1).x()-nodes.get(0).x()==120,"Group move failed or changed spacing");
                mc.options.guiScale().set(3);mc.resizeDisplay();
            }
            case 6 -> {
                var shell=element(screen,"ability-shell");
                require(shell.getSizeWidth()==originalLayoutWidth && shell.getSizeHeight()==originalLayoutHeight,"Vanilla scale reflowed the layout");
                require(Math.abs(titlePixels(screen)/titlePixels-mc.getWindow().getGuiScale()/firstGuiScale)<.01,"Vanilla scale did not resize title pixels");shot("scale3");
                fittedWidth=screen.getMenu().getModularUI().ui.rootElement.getSizeWidth();
                click(screen,"graph-selection-delete");
            }
            case 7 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().isEmpty(),"Batch deletion failed");
                require(PathDetectorTalents.unlockedTier(mc.player,PATH,AffixType.SPEED)==2,"Group deletion lost unlocked tier");
                PathUiConfig.SCALE.set(0.7);mc.resizeDisplay();
            }
            case 8 -> {
                require(Math.abs(screen.getMenu().getModularUI().ui.rootElement.getSizeWidth()-fittedWidth*.7f)<=1,"Config shrink was swallowed by window fit");
                shot("config-small");PathUiConfig.SCALE.set(1.5);mc.options.guiScale().set(1);mc.resizeDisplay();
            }
            case 9 -> {
                require(Math.abs(screen.getMenu().getModularUI().ui.rootElement.getSizeWidth()-originalLayoutWidth*1.5f)<=1,"Config enlargement did not apply with available space");
                shot("config-large");PathUiConfig.SCALE.set(1.0);mc.resizeDisplay();
            }
            case 10 -> {
                require(Math.abs(titlePixels(screen)/titlePixels-1/firstGuiScale)<.01,"Native GUI 1 did not shrink the complete interface");
                shot("scale1");
                if(Boolean.getBoolean("srps.scale5Smoke"))org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),2560,1440);
                mc.options.guiScale().set(Boolean.getBoolean("srps.scale5Smoke")?5:0);mc.resizeDisplay();
            }
            case 11 -> {
                shot(Boolean.getBoolean("srps.scale5Smoke")?"scale5":"scale-auto");
                if(Boolean.getBoolean("srps.scale5Smoke"))require(mc.getWindow().getGuiScale()==5,"Actual GUI scale 5 was unavailable");
                baselineWidth=Math.min(640,mc.getWindow().getGuiScaledWidth()-16);baselineHeight=Math.min(360,mc.getWindow().getGuiScaledHeight()-16);
                var root=element(screen,"ability-shell");
                require(root.getSizeWidth()==baselineWidth && root.getSizeHeight()==baselineHeight,"GUI 5 no longer uses original logical layout");
                require(Math.abs(titlePixels(screen)/titlePixels-mc.getWindow().getGuiScale()/firstGuiScale)<.01,"Native GUI 5 was cancelled by layout adaptation");
                require(Math.abs(root.localToWorld(new Vector2f(1,0)).distance(root.localToWorld(new Vector2f(0,0)))-1)<.001,"Default GUI 5 changed original component scale");
                var viewport=(com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView)screen.getMenu().getModularUI().ui.rootElement;
                require(!viewport.horizontalScroller.isDisplayed() && !viewport.verticalScroller.isDisplayed(),"Default layout added outer scrollbars");
                var container=net.neoforged.fml.ModList.get().getModContainerById("srps").orElseThrow();
                var factory=container.getCustomExtension(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class).orElseThrow();
                mc.setScreen(factory.createScreen(container,null));
            }
            case 13 -> {
                var root=element(screen,"ability-shell");
                require(root.getSizeWidth()==baselineWidth && root.getSizeHeight()==baselineHeight,"200% changed original arrangement");
                require(Math.abs(root.localToWorld(new Vector2f(1,0)).distance(root.localToWorld(new Vector2f(0,0)))-2)<.001,"Saved 200% was capped to default size");
                var viewport=(com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView)screen.getMenu().getModularUI().ui.rootElement;
                require(viewport.horizontalScroller.isDisplayed() && viewport.verticalScroller.isDisplayed(),"Oversize controls cannot be reached");shot("config-200-scale5");
                var at=point(screen,canvas,100,80);hover(screen,at);float zoom=canvas.getScale();
                screen.mouseScrolled(at.x,at.y,0,1);
                require(canvas.getScale()>zoom,"Outer viewport intercepted canvas wheel");
                require(viewport.horizontalScroller.getNormalizedValue()==0 && viewport.verticalScroller.getNormalizedValue()==0,"Canvas wheel scrolled outer viewport");
                beforeScroll=root.localToWorld(new Vector2f(root.getPositionX(),root.getPositionY()));
                viewport.horizontalScroller.setNormalizedValue(1);viewport.verticalScroller.setNormalizedValue(1);
            }
            case 14 -> {
                var root=element(screen,"ability-shell");var moved=root.localToWorld(new Vector2f(root.getPositionX(),root.getPositionY()));
                require(moved.x<beforeScroll.x && moved.y<beforeScroll.y,"Outer scrolling failed to reveal oversized UI");shot("config-200-scrolled");
                mc.options.guiScale().set(1);mc.resizeDisplay();
            }
            case 15 -> {
                require(PathUiConfig.SCALE.get()==2 && Math.abs(titlePixels(screen)/titlePixels-2/firstGuiScale)<.01,"Native GUI 1 and 200% did not compose");shot("config-200-scale1");
                mc.options.guiScale().set(3);mc.resizeDisplay();
            }
            case 16 -> {
                require(PathUiConfig.SCALE.get()==2 && Math.abs(titlePixels(screen)/titlePixels-6/firstGuiScale)<.01,"Native GUI 3 and 200% did not compose");shot("config-200-scale3");
                var viewport=(com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView)screen.getMenu().getModularUI().ui.rootElement;
                var at=center(screen,viewport.viewPort);hover(screen,at);float zoom=canvas.getScale();screen.mouseScrolled(at.x,at.y,0,1);
                require(canvas.getScale()>zoom,"Scaled interface lost mouse wheel hit testing");
                PathUiConfig.SCALE.set(1.0);PathUiConfig.SPEC.save();mc.options.guiScale().set(original);mc.resizeDisplay();
                System.out.println("Selection UI passed: vanilla scales 1/2/3/5 preserve layout and resize pixels, 100%/200% compose with native scaling, GUI 5 matches old layout, native scrolling and canvas hit testing");mc.stop();return;
            }
        }
        next();
    }
    private static Vector2f point(ModularUIContainerScreen screen,PathAbilityCanvas canvas,float x,float y) {
        var local=canvas.contentRoot.localToWorld(new Vector2f(canvas.contentRoot.getPositionX()+x,canvas.contentRoot.getPositionY()+y));
        var at=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x,local.y,0));return new Vector2f(at.x,at.y);
    }
    private static void next() {stage++;ticks=0;}
    private static float titlePixels(ModularUIContainerScreen screen) {
        var title=element(screen,"ability-shell").select(".tree-heading").findFirst().orElseThrow();
        return title.localToWorld(new Vector2f(0,title.getSizeHeight())).distance(title.localToWorld(new Vector2f(0,0)))*(float)Minecraft.getInstance().getWindow().getGuiScale();
    }
    private static void require(boolean ok,String message) {if(!ok)throw new IllegalStateException(message);}
    private static void shot(String name) {var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"selection-"+name+".png",mc.getMainRenderTarget(),m -> {});}
}
