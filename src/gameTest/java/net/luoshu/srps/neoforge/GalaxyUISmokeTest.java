package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import net.luoshu.srps.neoforge.client.ui.PathConstellationTransition;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector2f;

// 在测试存档验证星系公转、固定、命中与缩放，截图且不操作系统输入。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class GalaxyUISmokeTest {
    private static int ticks, stage = -1, wait, originalScale;
    private static boolean originalRotation;
    private static Vector2f before;
    private static volatile Throwable failure;
    private GalaxyUISmokeTest() {}

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("srps.galaxySmoke")) return;
        var mc = Minecraft.getInstance();
        if (failure != null) throw new IllegalStateException(failure);
        if (stage == 9) return;
        if (++ticks > 1800) throw new IllegalStateException("Galaxy check timed out at " + stage);
        if (mc.player == null || mc.getSingleplayerServer() == null || ticks < 100) return;
        if (stage < 0) {
            originalScale = mc.options.guiScale().get();
            originalRotation = PathUiConfig.GALAXY_ROTATION.get();
            PathUiConfig.GALAXY_ROTATION.set(true);
            mc.options.pauseOnLostFocus = false;
            mc.options.guiScale().set(2);mc.resizeDisplay();
            stage = 0;open();return;
        }
        if (!(mc.screen instanceof ModularUIContainerScreen screen) || PathConstellationTransition.active()) {wait = 0;return;}
        if (++wait < (stage == 1 ? 120 : 40)) return;
        wait = 0;
        switch (stage) {
            case 0 -> {
                before = center(screen);capture("galaxy-01-start");
            }
            case 1 -> {
                require(before.distance(center(screen)) > 1, "Orbit did not move");
                capture("galaxy-02-rotating");
                UiTestInteractions.click(screen,"galaxy-rotation");
                require(!PathUiConfig.GALAXY_ROTATION.get(), "Fixed toggle did not respond");
                before = center(screen);
            }
            case 2 -> {
                require(before.distance(center(screen)) < .01, "Fixed orbit drifted");
                capture("galaxy-03-fixed");
                UiTestInteractions.click(screen,"galaxy-rotation");
                require(PathUiConfig.GALAXY_ROTATION.get(), "Rotation did not resume");
                UiTestInteractions.click(screen,"path-card-" + SrpsPaths.TRAILBLAZE.elementId());
                require(PathConstellationTransition.active(), "Moving path could not be clicked");
            }
            case 3 -> {
                require(screen.getMenu().getModularUI().select(".dossier").findAny().isPresent(), "Path dossier did not open");
                capture("galaxy-04-dossier");UiTestInteractions.click(screen,"path-back");
            }
            case 4 -> {
                require(screen.getMenu().getModularUI().select(".constellation").findAny().isPresent(), "Return to galaxy failed");
                capture("galaxy-05-return");
                UiTestInteractions.click(screen,"galaxy-rotation");
                mc.options.guiScale().set(3);mc.resizeDisplay();
            }
            case 5 -> {
                capture("galaxy-06-scale-3");
                require(!PathUiConfig.GALAXY_ROTATION.get(), "Resize changed fixed preference");
                open();
            }
            case 6 -> {
                require(!PathUiConfig.GALAXY_ROTATION.get(), "Reopening changed fixed preference");
                capture("galaxy-07-reopened");
                PathUiConfig.GALAXY_ROTATION.set(true);
                System.setProperty("srps.ui.reducedMotion", "true");open();
            }
            case 7 -> {
                require(!UiTestInteractions.element(screen,"galaxy-rotation").isActive(), "Reduced motion toggle is active");
                before = center(screen);
            }
            case 8 -> {
                require(before.distance(center(screen)) < .01, "Reduced motion orbit drifted");
                capture("galaxy-08-reduced-motion");
                System.clearProperty("srps.ui.reducedMotion");
                PathUiConfig.GALAXY_ROTATION.set(originalRotation);PathUiConfig.SPEC.save();
                mc.options.guiScale().set(originalScale);
                System.out.println("GALAXY CHECK PASSED: motion, fixed/resume, moving hit target, dossier/return, GUI scales 2/3, reopen, reduced motion");
                mc.stop();
            }
        }
        stage++;
    }

    private static void open() {
        var mc = Minecraft.getInstance();
        mc.getSingleplayerServer().execute(() -> {
            try {PathMenu.open(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));}
            catch (Throwable error) {failure = error;}
        });
    }

    private static Vector2f center(ModularUIContainerScreen screen) {
        return UiTestInteractions.center(screen, UiTestInteractions.element(screen,"path-card-" + SrpsPaths.TRAILBLAZE.elementId()));
    }

    private static void capture(String name) {
        var mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> {});
        System.out.println("GALAXY FRAME " + name);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
