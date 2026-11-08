package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

// 命途菜单切换时保留光标位置，关闭菜单仍沿用原版鼠标行为。
@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class PathCursor {
    private static long deadline;
    private static double x, y;
    private static boolean captured;
    private static Screen restoreScreen;
    private PathCursor() {}
    public static void navigation(UIElement button) {
        button.addEventListener(UIEvents.MOUSE_DOWN, event -> {
            if (event.button == 0) { deadline = System.nanoTime() + 5_000_000_000L; captured = false; }
        });
    }
    private static boolean isPathScreen(Screen screen) {
        return screen instanceof ModularUIContainerScreen menu
            && (menu.getMenu().getModularUI().select("#paths-shell").findAny().isPresent()
                || menu.getMenu().getModularUI().select("#skill-tree-shell").findAny().isPresent()
                || menu.getMenu().getModularUI().select("#ability-shell").findAny().isPresent());
    }
    @SubscribeEvent
    public static void closing(ScreenEvent.Closing event) {
        if (!isPathScreen(event.getScreen()) || System.nanoTime() > deadline) return;
        double[] cursorX = {0}, cursorY = {0};
        GLFW.glfwGetCursorPos(Minecraft.getInstance().getWindow().getWindow(), cursorX, cursorY);
        x = cursorX[0]; y = cursorY[0]; captured = true;
    }
    @SubscribeEvent
    public static void initialized(ScreenEvent.Init.Post event) {
        restoreScreen = captured && System.nanoTime() <= deadline && isPathScreen(event.getScreen()) ? event.getScreen() : null;
        captured = false; deadline = 0;
    }
    @SubscribeEvent
    public static void render(ScreenEvent.Render.Pre event) {
        if (restoreScreen != event.getScreen()) return;
        var window = Minecraft.getInstance().getWindow();
        GLFW.glfwSetCursorPos(window.getWindow(), Math.clamp(x, 0, window.getScreenWidth()), Math.clamp(y, 0, window.getScreenHeight()));
        restoreScreen = null;
    }
    @SubscribeEvent
    public static void key(ScreenEvent.KeyPressed.Pre event) {
        if (event.getKeyCode() == GLFW.GLFW_KEY_ESCAPE) { captured = false; deadline = 0; restoreScreen = null; }
    }
}
