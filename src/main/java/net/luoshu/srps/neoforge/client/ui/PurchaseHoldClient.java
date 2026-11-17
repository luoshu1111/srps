package net.luoshu.srps.neoforge.client.ui;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class PurchaseHoldClient {
    private static Button active;
    private static Screen screen;
    private static String token;
    private static int ticks;
    private static BooleanSupplier eligible;
    private static boolean delayedSound;
    private PurchaseHoldClient() {}
    private static void send(String name) {if(active==null)return;var tag=new CompoundTag();tag.putString("token",token);active.sendMessage(name,tag);}
    public static void start(Button button,BooleanSupplier available,boolean delaySound) {
        cancel();active=button;screen=Minecraft.getInstance().screen;token=UUID.randomUUID().toString();ticks=0;send("purchase.begin");
        eligible=available;delayedSound=delaySound;
        if(!delaySound)UiSounds.startCharge();
    }
    public static void release(Button button) {if(active==button)cancel();}
    public static void cancel() {send("purchase.end");UiSounds.stopCharge();active=null;screen=null;token=null;eligible=null;}
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre event) {if(event.getButton()==0 && event.getAction()==GLFW.GLFW_RELEASE)cancel();}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(active==null)return;var mc=Minecraft.getInstance();
        if(mc.player==null || mc.screen!=screen || !mc.isWindowActive() || !active.isDisplayed() || !active.isActive() || !eligible.getAsBoolean() || !active.isSelfOrChildHover()
            || GLFW.glfwGetMouseButton(mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_LEFT)!=GLFW.GLFW_PRESS) {cancel();return;}
        ticks++;
        if(delayedSound && ticks==7)UiSounds.startCharge();
        if(ticks%4==0)send("purchase.heartbeat");
    }
}
