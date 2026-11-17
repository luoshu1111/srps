package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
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
    private static Charge charge;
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
    public static void startCharge() {
        stopCharge();var mc=Minecraft.getInstance();if(!mc.isWindowActive() || !pathScreen(mc.screen))return;
        charge=new Charge(mc.screen);charge.pulse();
    }
    public static void stopCharge() {
        if(charge!=null) {charge.finish();charge=null;}
    }
    @SubscribeEvent public static void suppressDefaultClick(PlaySoundEvent event) {
        var sound=event.getSound();
        if(sound!=null && sound.getLocation().equals(SrpsSounds.CHARGING_END.get().getLocation()))stopCharge();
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
        if(!mc.isWindowActive())stopCharge();
        if(charge!=null)charge.tick();
    }
    private static final class Charge {
        private final Screen screen;
        private final java.util.List<SoundInstance> voices=new java.util.ArrayList<>();
        private int elapsed;
        Charge(Screen screen) {this.screen=screen;}
        void pulse() {
            var sound=new SimpleSoundInstance(SrpsSounds.CHARGING.get().getLocation(),SoundSource.PLAYERS,1,
                1+.8f*Math.clamp(elapsed/30f,0,1),SoundInstance.createUnseededRandom(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true);
            voices.add(sound);Minecraft.getInstance().getSoundManager().play(sound);
        }
        void finish() {var manager=Minecraft.getInstance().getSoundManager();voices.forEach(manager::stop);voices.clear();}
        void tick() {
            var mc=Minecraft.getInstance();if(mc.screen!=screen || !mc.isWindowActive()) {stopCharge();return;}
            if(++elapsed%2==0)pulse();
        }
    }
}