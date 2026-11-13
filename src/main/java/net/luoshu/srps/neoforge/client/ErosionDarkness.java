package net.luoshu.srps.neoforge.client;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

// 以独立短期脉冲驱动原版黑暗光照与距离雾，不创建状态效果。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class ErosionDarkness {
    private record Pulse(long start,long end) {}
    private static final Map<Player,Pulse> PULSES=new WeakHashMap<>();
    private ErosionDarkness() {}
    public static void show(Player player,int ticks) {
        if(ticks==0) {PULSES.remove(player);return;}
        long now=player.tickCount;var previous=PULSES.get(player);
        PULSES.put(player,new Pulse(previous!=null && previous.end()>now?previous.start():now,now+ticks));
    }
    public static float blend(Player player,float partialTick) {
        if(player==null || !player.isAlive())return 0;
        if(net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion.terminal(player))return 1;
        var pulse=PULSES.get(player);if(pulse==null)return 0;
        double now=player.tickCount+partialTick;
        return (float)Math.clamp(Math.min((now-pulse.start())/10,(pulse.end()-now)/20),0,1);
    }
    private static float fogBlend(ViewportEvent event) {
        var player=Minecraft.getInstance().player;
        if(player==null || event.getCamera().getEntity()!=player || player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS))return 0;
        var fluid=event.getCamera().getFluidInCamera();
        if(fluid==FogType.LAVA || fluid==FogType.POWDER_SNOW)return 0;
        return blend(player,(float)event.getPartialTick())*Minecraft.getInstance().options.darknessEffectScale().get().floatValue();
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog event) {
        float blend=fogBlend(event);if(blend<=0)return;
        float far=Mth.lerp(blend,event.getFarPlaneDistance(),Math.min(15,event.getFarPlaneDistance()));
        event.setNearPlaneDistance(event.getMode()==FogRenderer.FogMode.FOG_SKY?0:Math.min(event.getNearPlaneDistance(),far*.75f));
        event.setFarPlaneDistance(far);event.setCanceled(true);
    }
    @SubscribeEvent public static void color(ViewportEvent.ComputeFogColor event) {
        float blend=fogBlend(event);if(blend<=0)return;
        float remaining=(1-blend)*(1-blend);
        event.setRed(event.getRed()*remaining);event.setGreen(event.getGreen()*remaining);event.setBlue(event.getBlue()*remaining);
    }
}
