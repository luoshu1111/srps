package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import java.util.List;
import net.minecraft.client.Minecraft;
import static net.luoshu.srps.neoforge.UiTestInteractions.*;

// 保留节点图界面检查共用的悬浮操作辅助。
public final class AbilityGraphUISmokeTest {
    private interface WindowsKeyboard extends com.sun.jna.win32.StdCallLibrary {
        boolean SetForegroundWindow(com.sun.jna.Pointer window);
        boolean ClientToScreen(com.sun.jna.Pointer window,CursorPoint point);
        boolean SetCursorPos(int x,int y);
        boolean PostMessageW(com.sun.jna.Pointer window,int message,com.sun.jna.platform.win32.WinDef.WPARAM keys,com.sun.jna.platform.win32.WinDef.LPARAM position);
        void keybd_event(byte key,byte scan,int flags,com.sun.jna.Pointer extra);
    }
    public static class CursorPoint extends com.sun.jna.Structure {
        public int x,y;
        @Override protected List<String> getFieldOrder() {return List.of("x","y");}
    }
    private static WindowsKeyboard keyboard;
    private AbilityGraphUISmokeTest() {}
    static void tooltipHover(ModularUIContainerScreen screen,String id) {
        var point=center(screen,element(screen,id));var window=Minecraft.getInstance().getWindow();
        if(keyboard==null)keyboard=com.sun.jna.Native.load("user32",WindowsKeyboard.class);
        var handle=new com.sun.jna.Pointer(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(window.getWindow()));keyboard.SetForegroundWindow(handle);
        var physical=new CursorPoint();physical.x=(int)Math.round(point.x*window.getGuiScale());physical.y=(int)Math.round(point.y*window.getGuiScale());
        long packed=(physical.x&0xffffL)|((physical.y&0xffffL)<<16);
        require(keyboard.ClientToScreen(handle,physical) && keyboard.SetCursorPos(physical.x,physical.y),"Could not move native pointer to tooltip node");
        require(keyboard.PostMessageW(handle,0x0200,new com.sun.jna.platform.win32.WinDef.WPARAM(0),new com.sun.jna.platform.win32.WinDef.LPARAM(packed)),"Could not post tooltip pointer move");
        hover(screen,point);element(screen,"ability-shell").screenTick();
    }
    private static void require(boolean passed,String message) {if(!passed)throw new AssertionError(message);}
}
