package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import net.luoshu.srps.neoforge.client.ui.PathConstellationTransition;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// 在独立测试存档中逐帧记录两种命途的往返转场，不移动系统鼠标。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class TransitionUISmokeTest {
    private static int ticks,stage=-1,wait,shot;
    private static long since;
    private static Object previous;
    private static volatile Throwable failure;
    private static boolean fadedControl;
    private static String originalTheme;
    private static int headerPixel;
    private TransitionUISmokeTest() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.transitionSmoke"))return;
        var mc=Minecraft.getInstance();
        if(failure!=null)throw new IllegalStateException(failure);
        if(stage>=5)return;
        if(++ticks>1800)throw new IllegalStateException("Transition check timed out at "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<100)return;
        if(stage<0) {
            originalTheme=net.luoshu.srps.neoforge.config.PathUiConfig.THEME.get();
            net.luoshu.srps.neoforge.config.PathUiConfig.THEME.set(System.getProperty("srps.transitionTheme","srps:astral"));
            stage=0;mc.options.pauseOnLostFocus=false;mc.options.guiScale().set(2);mc.resizeDisplay();
            mc.getSingleplayerServer().execute(() -> {try {
                var player=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                for(var path:java.util.List.of(SrpsPaths.TRAILBLAZE,SrpsPaths.ABUNDANCE)) {
                    PathRewards.unlock(player,path);PathData.setLevel(player,path,40);PathData.setPathExp(player,path,2000);
                }
                player.getInventory().setItem(player.getInventory().selected,new ItemStack(Items.DIAMOND_SWORD));PathMenu.open(player);
            }catch(Throwable error) {failure=error;}});return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen) || PathConstellationTransition.active()) {wait=0;return;}
        ++wait;
        if(stage==0 && wait==8)UiTestInteractions.hover(screen,UiTestInteractions.center(screen,UiTestInteractions.element(screen,"path-card-"+SrpsPaths.TRAILBLAZE.elementId())));
        if(stage==0 && wait==20) {
            var tooltip=UiTestInteractions.element(screen,"ability-node-tooltip");
            if(!tooltip.isDisplayed())throw new IllegalStateException("Star tooltip did not appear");
            var title=UiTestInteractions.element(screen,"ability-tooltip-title");var header=title.getParent();
            if(title.getPositionY()<header.getPositionY()+2 || title.getPositionY()+title.getSizeHeight()>header.getPositionY()+header.getSizeHeight()-2)
                throw new IllegalStateException("Tooltip title has no vertical inset");
            capture("transition-tooltip");
        }
        if(wait<24)return;
        capture("transition-stable-"+stage);
        if(stage==4) {
            if(!fadedControl)throw new IllegalStateException("Galaxy control never faded during the text transition");
            net.luoshu.srps.neoforge.config.PathUiConfig.THEME.set(originalTheme);
            stage=5;System.out.println("TRANSITION CHECK: both paths entered and returned; square control toggled and faded; screenshots saved");mc.stop();return;
        }
        if(stage==0) {
            var control=UiTestInteractions.element(screen,"galaxy-rotation");
            if(control.getSizeWidth()!=control.getSizeHeight() || control.getChildren().stream().anyMatch(child -> child instanceof com.lowdragmc.lowdraglib2.gui.ui.elements.Label))
                throw new IllegalStateException("Galaxy control must be a square icon without text");
            boolean previousRotation=net.luoshu.srps.neoforge.config.PathUiConfig.GALAXY_ROTATION.get();
            UiTestInteractions.click(screen,"galaxy-rotation");
            if(net.luoshu.srps.neoforge.config.PathUiConfig.GALAXY_ROTATION.get()==previousRotation)throw new IllegalStateException("Square control did not toggle");
            UiTestInteractions.click(screen,"galaxy-rotation");
            if(net.luoshu.srps.neoforge.config.PathUiConfig.GALAXY_ROTATION.get()!=previousRotation)throw new IllegalStateException("Square control did not restore rotation");
            var overlay=control.getStyle().overlayTexture();
            control.getStyle().overlayTexture((graphics,mx,my,x,y,w,h,pt) -> {
                int opacity=control.getStyle().color()>>>24;
                if(PathConstellationTransition.active() && opacity>0 && opacity<255) {
                    var glyph=control.getChildren().stream().filter(child -> child.hasClass("path-action-glyph")).findFirst().orElseThrow();
                    if((glyph.getStyle().color()>>>24)!=opacity)throw new IllegalStateException("Control border and glyph faded separately");
                    fadedControl=true;
                }
                overlay.draw(graphics,mx,my,x,y,w,h,pt);
            });
        }
        previous=screen;stage++;shot=0;since=0;wait=0;
        UiTestInteractions.click(screen,stage%2==0?"path-back":"path-card-"+(stage==1?SrpsPaths.TRAILBLAZE:SrpsPaths.ABUNDANCE).elementId());
        if(!PathConstellationTransition.active())throw new IllegalStateException("Transition did not start at "+stage);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void render(ScreenEvent.Render.Post event) {
        if(Boolean.getBoolean("srps.transitionSmoke") && stage==0 && wait>=8 && wait<24 && event.getScreen() instanceof ModularUIContainerScreen screen) {
            UiTestInteractions.hover(screen,UiTestInteractions.center(screen,UiTestInteractions.element(screen,"path-card-"+SrpsPaths.TRAILBLAZE.elementId())));
            screen.getMenu().getModularUI().ui.rootElement.screenTick();
        }
        if(!Boolean.getBoolean("srps.transitionSmoke") || stage<1 || stage>4 || event.getScreen()==previous || !PathConstellationTransition.active())return;
        if(since==0)since=System.nanoTime();
        long elapsed=(System.nanoTime()-since)/1_000_000;
        if(shot<11 && elapsed>=shot*50) {
            event.getGuiGraphics().flush();capture("transition-"+stage+"-"+shot+"-"+elapsed);shot++;
        }
    }
    private static void capture(String name) {
        var mc=Minecraft.getInstance();
        if(System.getProperty("srps.transitionTheme","").equals("srps:vanilla") && mc.screen instanceof ModularUIContainerScreen screen
            && (name.equals("transition-stable-0") || (stage==1 || stage==3) && shot==3 && System.nanoTime()-since<200_000_000L)) {
            var header=screen.getMenu().getModularUI().select(".page-heading-row").findFirst().orElseThrow();
            var point=header.localToWorld(new org.joml.Vector2f(header.getPositionX()+header.getSizeWidth()*.8f,header.getPositionY()+header.getSizeHeight()*.5f));
            try(var pixels=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                int color=pixels.getPixelRGBA((int)(point.x*mc.getWindow().getGuiScale()),(int)(point.y*mc.getWindow().getGuiScale()));
                if(name.equals("transition-stable-0"))headerPixel=color;
                else for(int shift:new int[]{0,8,16})if(Math.abs(((color>>>shift)&255)-((headerPixel>>>shift)&255))>3)
                    throw new IllegalStateException("Header background moved or disappeared while zooming: "+name+" "+Integer.toHexString(color)+" != "+Integer.toHexString(headerPixel));
            }
        }
        if(PathConstellationTransition.active() && mc.screen instanceof ModularUIContainerScreen screen) {
            var root=screen.getMenu().getModularUI().select("#paths-shell").findFirst().orElseThrow();
            var first=root.localToWorld(new org.joml.Vector2f(root.getContentX(),root.getContentY()));
            var last=root.localToWorld(new org.joml.Vector2f(root.getContentX()+root.getContentWidth(),root.getContentY()+root.getContentHeight()));
            double scale=mc.getWindow().getGuiScale();int black=0,total=0;
            try(var pixels=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                for(int y=(int)(first.y*scale);y<Math.min(pixels.getHeight(),last.y*scale);y+=4)
                    for(int x=(int)(first.x*scale);x<Math.min(pixels.getWidth(),last.x*scale);x+=4) {
                        int color=pixels.getPixelRGBA(Math.max(0,x),Math.max(0,y));
                        if((color&255)<3 && ((color>>>8)&255)<3 && ((color>>>16)&255)<3)black++;
                        total++;
                    }
            }
            if(total==0 || black>total*.8)throw new IllegalStateException("Black transition content: "+name+" "+black+"/"+total);
        }
        Screenshot.grab(mc.gameDirectory,name+".png",mc.getMainRenderTarget(),message -> {});
        System.out.println("TRANSITION FRAME "+name);
    }
}
