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

// 统一播放本地玩家分类的页面与按钮声音。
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
