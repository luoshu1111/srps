package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import java.util.IdentityHashMap;
import java.util.Map;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// 捕获多个菜单打开后的连续帧，验证首帧与稳定画面之间没有跳变。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class OpeningUISmokeTest {
    private static int ticks,stage=-1,frames,paletteCycle,paletteWait;
    private static Object current;
    private static boolean awaiting;
    private static int originalScale;
    private static final Map<UIElement,float[]> geometry=new IdentityHashMap<>();
    private static volatile Throwable failure;
    private OpeningUISmokeTest() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.openingSmoke"))return;
        var mc=Minecraft.getInstance();
        if(failure!=null)throw new IllegalStateException(failure);
        if(++ticks>1200)throw new IllegalStateException("Opening UI timeout");
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<100)return;
        if(frames>=30 && stage%4==3 && paletteCycle<2 && mc.screen instanceof ModularUIContainerScreen screen) {
            if(paletteWait++==0)movePointer(screen,"ability-add-node");
            if(paletteWait<3)return;
            if(paletteCycle>0)press(screen,"graph-palette-close");
            UiTestInteractions.click(screen,"ability-add-node");
            paletteCycle++;frames=0;paletteWait=0;geometry.clear();return;
        }
        if(stage<0 || frames>=30) {
            if(stage<0)originalScale=mc.options.guiScale().get();
            if(++stage==8) {
                mc.options.guiScale().set(originalScale);
                System.out.println("Opening UI smoke completed: four menus, GUI scales 2/3, first-frame visibility, text and stable geometry");
                mc.stop();return;
            }
            frames=0;paletteCycle=0;awaiting=true;
            mc.options.guiScale().set(stage<4?2:3);mc.resizeDisplay();
            org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),1,mc.getWindow().getScreenHeight()-1);
            int menu=stage%4;
            mc.getSingleplayerServer().execute(() -> {try {
                var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                PathRewards.unlock(p,SrpsPaths.TRAILBLAZE);
                switch(menu) {
                    case 0 -> PathMenu.open(p);
                    case 1 -> PathMenu.open(p,SrpsPaths.TRAILBLAZE);
                    case 2 -> PathSkillTreeMenu.open(p,SrpsPaths.TRAILBLAZE);
                    case 3 -> PathAbilityMenu.open(p,SrpsPaths.TRAILBLAZE);
                }
            }catch(Throwable error) {failure=error;}});
        }
    }
    @SubscribeEvent public static void render(ScreenEvent.Render.Post event) {
        if(!Boolean.getBoolean("srps.openingSmoke") || !(event.getScreen() instanceof ModularUIContainerScreen screen))return;
        var mui=screen.getMenu().getModularUI();
        if(awaiting && current==mui)return;
        if(current!=mui) {current=mui;frames=0;awaiting=false;geometry.clear();}
        ++frames;
        if(paletteCycle>0)require(mui.select("#ability-node-palette").findFirst().orElseThrow().isDisplayed(),"Palette closed after opening");
        java.util.stream.Stream.of(".path-card",".dossier",".path-actions button",".tree-toolbar button",".ability-toolbar button","#ability-node-palette","#graph-palette-scroll",".graph-choice")
            .flatMap(mui::select).filter(OpeningUISmokeTest::displayed).forEach(element -> {
                require(element.isVisible() && element.getStyle().opacity()==1 && element.getStyle().color()>>>24==255,
                    "Opening content hidden or faded at "+stage+"/"+frames);
                var first=geometry.computeIfAbsent(element,key -> new float[]{key.getLayoutX(),key.getLayoutY(),key.getSizeWidth(),key.getSizeHeight()});
                require(Math.abs(first[0]-element.getLayoutX())<1 && Math.abs(first[1]-element.getLayoutY())<1
                    && Math.abs(first[2]-element.getSizeWidth())<1 && Math.abs(first[3]-element.getSizeHeight())<1,
                    "Opening content moved after first frame at "+stage+"/"+frames);
            });
        mui.select("label",Label.class).filter(OpeningUISmokeTest::displayed)
            .forEach(label -> require(!label.getText().getString().equals("Label"),"Placeholder rendered at "+stage+"/"+frames+": "+label.getId()+" "+label.getClasses()));
        if(frames==1 || frames==2 || frames==4 || frames==10 || frames==30) {
            event.getGuiGraphics().flush();
            var mc=Minecraft.getInstance();
            Screenshot.grab(mc.gameDirectory,"opening-"+stage+"-"+paletteCycle+"-"+frames+".png",mc.getMainRenderTarget(),message -> {});
            System.out.println("Opening UI frame "+stage+"/"+frames+" "+mui.getWidth()+"x"+mui.getHeight());
        }
    }
    private static boolean displayed(UIElement element) {
        for(var ancestor=element;ancestor!=null;ancestor=ancestor.getParent())if(!ancestor.isDisplayed())return false;
        return true;
    }
    private static void press(ModularUIContainerScreen screen,String id) {
        var event=com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent.create(com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents.MOUSE_DOWN);
        event.button=0;event.target=screen.getMenu().getModularUI().select("#"+id).findFirst().orElseThrow();
        com.lowdragmc.lowdraglib2.gui.ui.event.UIEventDispatcher.dispatchEvent(event);
    }
    private static void movePointer(ModularUIContainerScreen screen,String id) {
        var window=Minecraft.getInstance().getWindow();
        var point=UiTestInteractions.center(screen,screen.getMenu().getModularUI().select("#"+id).findFirst().orElseThrow());
        var nativeApi=com.sun.jna.NativeLibrary.getInstance("user32");
        var handle=new com.sun.jna.Pointer(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(window.getWindow()));
        nativeApi.getFunction("SetForegroundWindow").invokeInt(new Object[]{handle});
        var physical=new com.sun.jna.platform.win32.WinDef.POINT((int)Math.round(point.x*window.getGuiScale()),(int)Math.round(point.y*window.getGuiScale()));
        physical.write();
        require(nativeApi.getFunction("ClientToScreen").invokeInt(new Object[]{handle,physical})!=0,"Cannot locate palette button on screen");
        physical.read();
        require(nativeApi.getFunction("SetCursorPos").invokeInt(new Object[]{physical.x,physical.y})!=0,"Cannot move pointer to palette button");
        UiTestInteractions.hover(screen,point);
    }
    private static void require(boolean condition,String message) {if(!condition)throw new IllegalStateException(message);}
}
