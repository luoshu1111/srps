package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import java.util.List;
import net.minecraft.client.Minecraft;
import static net.luoshu.srps.neoforge.UiTestInteractions.*;
import com.sun.jna.*;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.win32.StdCallLibrary;
import org.lwjgl.glfw.GLFWNativeWin32;

public final class AbilityGraphUISmokeTest {
    private interface WindowsKeyboard extends StdCallLibrary {
        boolean SetForegroundWindow(Pointer window);
        boolean ClientToScreen(Pointer window,CursorPoint point);
        boolean SetCursorPos(int x,int y);
        boolean PostMessageW(Pointer window,int message,WinDef.WPARAM keys,WinDef.LPARAM position);
        void keybd_event(byte key,byte scan,int flags,Pointer extra);
    }
    public static class CursorPoint extends Structure {
        public int x,y;
        @Override protected List<String> getFieldOrder() {return List.of("x","y");}
    }
    private static WindowsKeyboard keyboard;
    private AbilityGraphUISmokeTest() {}
    static void tooltipHover(ModularUIContainerScreen screen,String id) {
        var point=center(screen,element(screen,id));var window=Minecraft.getInstance().getWindow();
        if(keyboard==null)keyboard=Native.load("user32",WindowsKeyboard.class);
        var handle=new Pointer(GLFWNativeWin32.glfwGetWin32Window(window.getWindow()));keyboard.SetForegroundWindow(handle);
        var physical=new CursorPoint();physical.x=(int)Math.round(point.x*window.getGuiScale());physical.y=(int)Math.round(point.y*window.getGuiScale());
        long packed=(physical.x&0xffffL)|((physical.y&0xffffL)<<16);
        require(keyboard.ClientToScreen(handle,physical) && keyboard.SetCursorPos(physical.x,physical.y),"could_not_move_native_pointer_to_tooltip_node");
        require(keyboard.PostMessageW(handle,0x0200,new WinDef.WPARAM(0),new WinDef.LPARAM(packed)),"could_not_post_tooltip_pointer_move");
        hover(screen,point);element(screen,"ability-shell").screenTick();
    }
    private static void require(boolean passed,String message) {if(!passed)throw new AssertionError(message);}
}
