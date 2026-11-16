package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import net.luoshu.srps.neoforge.client.ui.MainPageTransition;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid="srps", value=Dist.CLIENT)
public final class MainNavigationUISmokeTest {
    private static int ticks, stage=-1, wait, captures;
    private static long started;
    private static Object source;
    private static volatile Throwable failure;
    private MainNavigationUISmokeTest() {}

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("srps.mainNavigationSmoke")) return;
        var mc=Minecraft.getInstance();
        if (failure!=null) throw new IllegalStateException(failure);
        if (++ticks>1200) throw new IllegalStateException("main_navigation_timeout_"+stage);
        if (mc.player==null || mc.getSingleplayerServer()==null || ticks<100) return;
        if (stage<0) {
            stage=0;
            mc.options.pauseOnLostFocus=false;
            mc.getSingleplayerServer().execute(() -> {
                try { PathMenu.open(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())); }
                catch (Throwable error) { failure=error; }
            });
            return;
        }
        if (!(mc.screen instanceof ModularUIContainerScreen screen) || MainPageTransition.active()) return;
        if (++wait<12) return;
        if (stage>0) {
            if (screen==source || captures<2) throw new IllegalStateException("main_navigation_missing_transition_"+stage);
            String shell=stage%2==1 ? "imaginary-energy-shell" : "paths-shell";
            UiTestInteractions.element(screen,shell);
        }
        if (stage==4) {
            System.out.println("main_navigation_smoke_passed_four_switches_with_transition_frames");
            mc.stop();
            return;
        }
        UiTestInteractions.click(screen,"main-navigation-toggle");
        if (!UiTestInteractions.element(screen,"main-navigation-choices").isVisible())
            throw new IllegalStateException("main_navigation_toggle_not_immediate");
        source=screen;
        UiTestInteractions.click(screen,stage%2==0 ? "main-navigation-energy" : "main-navigation-paths");
        if (!MainPageTransition.active()) throw new IllegalStateException("main_navigation_not_started_"+stage);
        stage++;
        captures=0;
        started=0;
        wait=0;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void render(ScreenEvent.Render.Post event) {
        if (!Boolean.getBoolean("srps.mainNavigationSmoke") || !MainPageTransition.active() || event.getScreen()==source) return;
        if (started==0) started=System.nanoTime();
        if (captures<3 && System.nanoTime()-started>=captures*200_000_000L) {
            event.getGuiGraphics().flush();
            var mc=Minecraft.getInstance();
            Screenshot.grab(mc.gameDirectory,"main-navigation-"+stage+"-"+captures+".png",mc.getMainRenderTarget(),message -> {});
            captures++;
        }
    }
}
