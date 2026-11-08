package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.Structure;
import com.sun.jna.platform.win32.WinDef.WPARAM;
import com.sun.jna.platform.win32.WinDef.LPARAM;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.ui.PathSkillTreeMenu;
import net.luoshu.srps.neoforge.ui.PathTreeCanvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import static net.luoshu.srps.neoforge.ExclusiveUISmokeTest.*;

// 两页面通过真实按下、持续持有和松开验收累计购买及无扣款取消。
@EventBusSubscriber(modid=SrpsNeoForge.MOD_ID,value=Dist.CLIENT)
public final class HoldPurchaseUISmokeTest {
    private static int stage,ticks,totalTicks;
    private static WindowsMouse mouse;
    private static String heldId;
    private static Pointer heldWindow;
    private static LPARAM heldPosition;
    private static int pendingDown;
    private interface WindowsMouse extends StdCallLibrary {
        boolean SetCursorPos(int x,int y);
        boolean PostMessageW(Pointer window,int message,WPARAM keys,LPARAM position);
        boolean ClientToScreen(Pointer window,MousePoint point);
        boolean GetCursorPos(MousePoint point);
    }
    public static class MousePoint extends Structure {
        public int x,y;
        @Override protected java.util.List<String> getFieldOrder() {return java.util.List.of("x","y");}
    }
    private static final PathType PATH=PathType.PRESERVATION;
    private HoldPurchaseUISmokeTest() {}
    static void advanceInput() {
        if(pendingDown>0 && --pendingDown==0 && heldWindow!=null)
            if(!mouse().PostMessageW(heldWindow,0x0201,new WPARAM(1),heldPosition))throw new IllegalStateException("Could not post delayed purchase mouse down");
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.holdPurchaseSmoke"))return;
        advanceInput();
        var mc=Minecraft.getInstance();
        if(heldId!=null && mc.screen instanceof ModularUIContainerScreen heldScreen && (ticks<3 || ticks==10))diagnostic(heldScreen,heldId,"held-tick-"+ticks);
        if(++ticks>1500 || ++totalTicks>5000) {if(mouse!=null)release();throw new IllegalStateException("Hold purchase UI timeout stage "+stage);}
        int delay=switch(stage) {case 0 -> 100;case 5,7,10,13,15,18 -> 45;case 9,17 -> 30;default -> 12;};
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<delay)return;
        if(stage==0) {
            var id=mc.player.getUUID();mc.getSingleplayerServer().execute(() -> {
                var p=mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);PathRewards.unlock(p,PATH);
                PathData.setLevel(p,PATH,40);PathData.setPathExp(p,PATH,10000);MainPathManager.select(p,PATH);
                p.removeAllEffects();p.setHealth(p.getMaxHealth());PathSkillTreeMenu.open(p,PATH);
            });next();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        String target=switch(stage) {
            case 2 -> "tree-exclusive-library";
            case 3 -> "tree-affix-armor_burst";
            case 4 -> "tree-buy-armor_burst-9";
            case 11 -> "affix-toggle-shield_burst";
            case 12 -> "affix-buy-shield_burst-9";
            default -> null;
        };
        if(target!=null && !ensureVisible(screen,new String[]{target})) {ticks=0;return;}
        System.out.println("Hold purchase UI stage "+stage);
        switch(stage) {
            case 1 -> ((PathTreeCanvas)element(screen,"path-tree-canvas")).focusLevel(40);
            case 2 -> click(screen,"tree-exclusive-library");
            case 3 -> click(screen,"tree-affix-armor_burst");
            case 4 -> click(screen,buy());
            case 5 -> {unchanged(AffixType.ARMOR_BURST,10000);down(screen);}
            case 6 -> {progress(screen);unchanged(AffixType.ARMOR_BURST,10000);shot("tree-cancel-progress");up(screen);}
            case 7 -> {unchanged(AffixType.ARMOR_BURST,10000);down(screen);}
            case 8 -> {progress(screen);unchanged(AffixType.ARMOR_BURST,10000);shot("tree-full-progress");}
            case 9 -> {up(screen);complete(AffixType.ARMOR_BURST,9675);shot("tree-completed");}
            case 10 -> {complete(AffixType.ARMOR_BURST,9675);click(screen,"skill-tree-ability-editor");}
            case 11 -> click(screen,"affix-toggle-shield_burst");
            case 12 -> click(screen,buy());
            case 13 -> {unchanged(AffixType.SHIELD_BURST,9675);down(screen);}
            case 14 -> {progress(screen);unchanged(AffixType.SHIELD_BURST,9675);shot("ability-cancel-progress");up(screen);}
            case 15 -> {unchanged(AffixType.SHIELD_BURST,9675);down(screen);}
            case 16 -> {progress(screen);unchanged(AffixType.SHIELD_BURST,9675);shot("ability-full-progress");}
            case 17 -> {up(screen);complete(AffixType.SHIELD_BURST,9350);shot("ability-completed");}
            case 18 -> {
                complete(AffixType.SHIELD_BURST,9350);complete(AffixType.ARMOR_BURST,9350);
                System.out.println("Hold purchase UI smoke completed: tree and ability editor ordinary click canceled; early release canceled without points; 1.5-second hold bought ten cumulative tiers once; intermediate progress and completed screenshots saved.");
                mc.stop();return;
            }
            default -> throw new IllegalStateException("Unexpected hold UI stage "+stage);
        }
        next();
    }
    private static String buy() {return stage<=10?"tree-buy-armor_burst-9":"affix-buy-shield_burst-9";}
    private static void down(ModularUIContainerScreen screen) {
        press(screen,buy());
    }
    private static void up(ModularUIContainerScreen screen) {
        release();
    }
    static void press(ModularUIContainerScreen screen,String id) {
        var mc=Minecraft.getInstance();var window=mc.getWindow();var point=center(screen,element(screen,id));
        org.lwjgl.glfw.GLFW.glfwFocusWindow(window.getWindow());
        var physical=new MousePoint();physical.x=(int)Math.round(point.x*window.getGuiScale());physical.y=(int)Math.round(point.y*window.getGuiScale());
        var handle=new Pointer(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(window.getWindow()));
        heldPosition=new LPARAM((physical.x&0xffffL)|((physical.y&0xffffL)<<16));heldWindow=handle;
        if(!mouse().ClientToScreen(handle,physical))throw new IllegalStateException("Could not map client purchase coordinates to desktop");
        if(!mouse().SetCursorPos(physical.x,physical.y))
            throw new IllegalStateException("Native mouse could not move to purchase button");
        hover(screen,point);heldId=id;diagnostic(screen,id,"before-native-down");
        if(!mouse().PostMessageW(handle,0x0200,new WPARAM(0),heldPosition))throw new IllegalStateException("Could not post native purchase mouse move");
        pendingDown=2;
    }
    static void release() {
        if(heldWindow!=null)mouse().PostMessageW(heldWindow,0x0202,new WPARAM(0),heldPosition);
        pendingDown=0;heldId=null;heldWindow=null;heldPosition=null;
    }
    private static WindowsMouse mouse() {
        if(mouse==null)mouse=Native.load("user32",WindowsMouse.class);
        return mouse;
    }
    private static void progress(ModularUIContainerScreen screen) {
        var value=element(screen,buy()).getChildren().stream().filter(child -> child instanceof BindableValue<?>)
            .map(child -> (BindableValue<?>)child).findFirst().orElseThrow().getValue();
        if(!(value instanceof Integer progress && progress>0 && progress<1000)) {diagnostic(screen,buy(),"progress-failure");shot("stage-"+stage+"-progress-failure");}
        require(org.lwjgl.glfw.GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(),0)==org.lwjgl.glfw.GLFW.GLFW_PRESS,
            "Native window mouse down did not update GLFW button cache");
        require(value instanceof Integer progress && progress>0 && progress<1000,"Intermediate hold progress was not synchronized: "+value);
    }
    private static void diagnostic(ModularUIContainerScreen screen,String id,String reason) {
        var mc=Minecraft.getInstance();var target=element(screen,id);var point=center(screen,target);var cursor=new MousePoint();mouse().GetCursorPos(cursor);
        Object active;
        try {var field=net.luoshu.srps.neoforge.client.PurchaseHoldClient.class.getDeclaredField("active");field.setAccessible(true);active=field.get(null);}
        catch(ReflectiveOperationException error) {active=error.toString();}
        System.out.println("Hold input diagnostic "+reason+": id="+id+", glfw="+org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getWindow(),0)
            +", focused="+mc.isWindowActive()+", mouse="+mc.mouseHandler.xpos()+","+mc.mouseHandler.ypos()+", cursor="+cursor.x+","+cursor.y
            +", targetCenter="+point+", targetSize="+target.getSizeWidth()+"x"+target.getSizeHeight()+", hovered="+target.isSelfOrChildHover()
            +", displayed="+target.isDisplayed()+", active="+target.isActive()+", holdActive="+active+", matches="+(active==target));
    }
    private static void unchanged(AffixType affix,double points) {
        var p=Minecraft.getInstance().player;
        require(PathDetectorTalents.unlockedTier(p,PATH,affix)==-1 && PathData.getPathExp(p,PATH)==points,
            "Canceled/incomplete purchase changed tier or points: "+affix+", tier="+PathDetectorTalents.unlockedTier(p,PATH,affix)+", points="+PathData.getPathExp(p,PATH));
    }
    private static void complete(AffixType affix,double points) {
        var p=Minecraft.getInstance().player;
        require(PathDetectorTalents.unlockedTier(p,PATH,affix)==9 && PathData.getPathExp(p,PATH)==points,
            "Completed hold did not buy ten cumulative tiers exactly once: "+affix+", tier="+PathDetectorTalents.unlockedTier(p,PATH,affix)+", points="+PathData.getPathExp(p,PATH));
    }
    private static void require(boolean condition,String message) {if(!condition) {if(mouse!=null)release();throw new IllegalStateException("Hold UI stage "+stage+": "+message);}}
    private static void next() {stage++;ticks=0;resetPan();}
    private static void shot(String name) {
        var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"hold-purchase-"+name+".png",mc.getMainRenderTarget(),message -> {});
    }
}
