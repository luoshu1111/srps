package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.luoshu.srps.neoforge.registry.SrpsSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.sounds.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class UiSounds {
    private static Screen page;
    private static int absentTicks;
    private UiSounds() {}
    private static void play(SoundEvent sound) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound.getLocation(),SoundSource.PLAYERS,1,1,SoundInstance.createUnseededRandom(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true));
    }
    private static boolean pathScreen(Screen screen) {
        if(!(screen instanceof ModularUIContainerScreen menu))return false;
        var ui=menu.getMenu().getModularUI();
        return ui.select("#imaginary-energy-shell").findAny().isPresent() || ui.select("#paths-shell").findAny().isPresent() || ui.select("#skill-tree-shell").findAny().isPresent() || ui.select("#ability-shell").findAny().isPresent();
    }
    public static void attach(UIElement root) {
        if(root.hasClass("path-sounds-attached"))return;
        root.addClass("path-sounds-attached");
        UIElement[] hovered={null};
        root.addEventListener(UIEvents.MOUSE_ENTER,event -> {
            var button=control(event.target);
            if(button==null || button==hovered[0])return;
            hovered[0]=button;
            if(enabled(button) && !iconListOption(button))play(SrpsSounds.MOUSE_HOVER.get());
        },true);
        root.addEventListener(UIEvents.MOUSE_LEAVE,event -> {
            if(event.target==root || event.target==hovered[0])hovered[0]=null;
        },true);
        root.addEventListener(UIEvents.MOUSE_DOWN,event -> {
            var button=control(event.target);
            if(event.button==0 && button!=null && enabled(button))play(SrpsSounds.CLICK.get());
        },true);
    }
    private static UIElement control(UIElement element) {
        for(var current=element;current!=null;current=current.getParent())if(current instanceof Button || current instanceof Selector<?>)return current;
        return null;
    }
    private static boolean enabled(UIElement element) {
        for(var current=element;current!=null;current=current.getParent())if(!current.isActive() || !current.isDisplayed() || !current.isVisible())return false;
        return true;
    }
    private static boolean iconListOption(UIElement element) {
        if(element.hasClass("graph-setting-choice"))return false;
        for(var current=element;current!=null;current=current.getParent())if(current.hasClass("tooltip-icon-list"))return true;
        return false;
    }
    @SubscribeEvent public static void suppressDefaultClick(PlaySoundEvent event) {
        var sound=event.getSound();
        if(sound!=null && sound.getLocation().equals(SoundEvents.UI_BUTTON_CLICK.value().getLocation()) && pathScreen(Minecraft.getInstance().screen))event.setSound(null);
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();var current=mc.screen;
        if(pathScreen(current)) {
            absentTicks=0;
            if(page!=current) {page=current;play(SrpsSounds.OPEN.get());}
        } else {
            if(page!=null && ++absentTicks>=3) {page=null;absentTicks=0;play(SrpsSounds.CLOSE.get());}
        }
    }
}
