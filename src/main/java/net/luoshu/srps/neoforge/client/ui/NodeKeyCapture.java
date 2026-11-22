package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.BitSet;
import net.luoshu.srps.neoforge.client.input.AbilityKeyInput;
import java.util.function.*;
import net.minecraft.client.Minecraft;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.content.KeyHeldNode;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid="srps", value=Dist.CLIENT)
public final class NodeKeyCapture {
    private static final BitSet alreadyDown = new BitSet();
    private static final BitSet capturedMouse = new BitSet();
    private static Button listening;
    private static IntConsumer bind;
    private NodeKeyCapture() {}
    public static void install(Button button, IntSupplier key, IntConsumer changed, boolean start) {
        Runnable display = () -> button.setText(Texts.component("srps.media.bound_key",
            (KeyHeldNode.isMouse(key.getAsInt()) ? InputConstants.Type.MOUSE : InputConstants.Type.KEYSYM)
                .getOrCreate(key.getAsInt()).getDisplayName()));
        Runnable capture = () -> {
            alreadyDown.clear();
            long window = Minecraft.getInstance().getWindow().getWindow();
            for (int code = 0; code <= KeyHeldNode.LAST_KEY; code++)
                if ((code >= 32 || KeyHeldNode.isMouse(code)) && AbilityKeyInput.down(window,code)) alreadyDown.set(code);
            listening = button;
            bind = code -> { changed.accept(code); display.run(); };
            button.setText(Texts.component("srps.media.press_key"));
        };
        button.setOnClick(e -> { if (e.button == 0) capture.run(); });
        if (start) capture.run(); else display.run();
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void pressed(ScreenEvent.KeyPressed.Pre event) {
        if (event.getKeyCode() >= 32 && capture(event.getKeyCode())) event.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void mouse(ScreenEvent.MouseButtonPressed.Pre event) {
        int code = event.getButton();
        if (KeyHeldNode.isMouse(code) && capture(code)) {
            capturedMouse.set(code);
            event.setCanceled(true);
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void mouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        int code = event.getButton();
        if (!KeyHeldNode.isMouse(code)) return;
        alreadyDown.clear(code);
        if (capturedMouse.get(code)) {
            capturedMouse.clear(code);
            event.setCanceled(true);
        }
    }
    private static boolean capture(int code) {
        if (listening == null || code < 0 || code > KeyHeldNode.LAST_KEY) return false;
        if (listening.getModularUI() == null) { clear(); return false; }
        for (UIElement parent = listening; parent != null; parent = parent.getParent())
            if (!parent.isDisplayed() || !parent.isVisible()) { clear(); return false; }
        if (!alreadyDown.get(code)) {
            var callback = bind;
            clear();
            callback.accept(code);
        }
        return true;
    }
    @SubscribeEvent public static void released(ScreenEvent.KeyReleased.Pre event) {
        int code = event.getKeyCode();
        if (listening == null || code < 0) return;
        if (alreadyDown.get(code)) { alreadyDown.clear(code); return; }
        var options = Minecraft.getInstance().options;
        if (options.keyFullscreen.matches(code,event.getScanCode()) || options.keyScreenshot.matches(code,event.getScanCode()))
            capture(code);
    }
    @SubscribeEvent public static void closed(ScreenEvent.Closing event) { clear(); capturedMouse.clear(); }
    private static void clear() { listening = null; bind = null; }
}
