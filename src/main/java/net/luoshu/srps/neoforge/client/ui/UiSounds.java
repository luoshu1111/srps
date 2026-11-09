package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.luoshu.srps.neoforge.initial.SrpsSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.sounds.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

// 统一播放本地玩家分类的页面、按钮和持续蓄力声音。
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
        return ui.select("#paths-shell").findAny().isPresent() || ui.select("#skill-tree-shell").findAny().isPresent() || ui.select("#ability-shell").findAny().isPresent();
    }
    public static void attach(UIElement root) {
        root.select("button").forEach(button -> {
            boolean[] hovered={false};
            button.addEventListener(UIEvents.MOUSE_ENTER,event -> {
                if(!hovered[0]) {hovered[0]=true;if(enabled(button) && !iconListOption(button))play(SrpsSounds.MOUSE_HOVER.get());}
            });
            button.addEventListener(UIEvents.MOUSE_LEAVE,event -> hovered[0]=false);
            button.addEventListener(UIEvents.MOUSE_DOWN,event -> {if(event.button==0 && enabled(button))play(SrpsSounds.CLICK.get());});
        });
    }
    private static boolean enabled(UIElement element) {
        for(var current=element;current!=null;current=current.getParent())if(!current.isActive() || !current.isDisplayed())return false;
        return true;
    }
    private static boolean iconListOption(UIElement element) {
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
    public static void success() {stopCharge();play(SrpsSounds.CHARGING_END.get());}
    @SubscribeEvent public static void suppressDefaultClick(PlaySoundEvent event) {
        var sound=event.getSound();
        if(sound!=null && sound.getLocation().equals(SrpsSounds.CHARGING_END.get().getLocation()))stopCharge();
        if(sound!=null && sound.getLocation().equals(SoundEvents.UI_BUTTON_CLICK.value().getLocation()) && pathScreen(Minecraft.getInstance().screen))event.setSound(null);
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();var current=mc.screen;
        if(pathScreen(current)) {
            absentTicks=0;
            if(page!=current) {stopCharge();page=current;play(SrpsSounds.OPEN.get());}
        } else {
            stopCharge();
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
