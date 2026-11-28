package net.luoshu.srps.neoforge.system.path.hunt;

import com.lowdragmc.photon.client.fx.EntityEffectExecutor;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityEffects;
import net.luoshu.srps.neoforge.tools.PhotonExecuter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid="srps")
public record HuntMark(int stacks, long decayAt, long lastPulse) {
    public static final HuntMark EMPTY=new HuntMark(0,0,0);
    public static final Codec<HuntMark> CODEC=RecordCodecBuilder.create(i -> i.group(
        Codec.intRange(0,100).fieldOf("stacks").forGetter(HuntMark::stacks),
        Codec.LONG.fieldOf("decay_at").forGetter(HuntMark::decayAt),
        Codec.LONG.fieldOf("last_pulse").forGetter(HuntMark::lastPulse)
    ).apply(i,HuntMark::new));
    private static final ResourceLocation FX=ResourceLocation.parse("eff_hunt_mark:eff_hunt_mark");
    private static final ResourceKey<DamageType> DAMAGE=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.parse("srps:hunt_detonation"));

    public HuntMark at(long now) {
        if(now<decayAt || stacks==0)return this;
        long lost=(now-decayAt)/100+1;
        return lost>=stacks?EMPTY:new HuntMark(stacks-(int)lost,decayAt+lost*100,lastPulse);
    }
    public int interval() {return 100-20*((stacks-1)/25);}
    public static HuntMark current(LivingEntity target) {
        if(!target.hasData(SrpsPathData.HUNT_MARK))return EMPTY;
        var saved=target.getData(SrpsPathData.HUNT_MARK);
        var mark=saved.at(target.level().getGameTime());
        if(mark.stacks==0)target.removeData(SrpsPathData.HUNT_MARK);
        else if(mark!=saved)target.setData(SrpsPathData.HUNT_MARK,mark);
        return mark;
    }
    public static int apply(LivingEntity target,int amount) {
        var mark=current(target);
        long now=target.level().getGameTime();
        if(target.hasData(SrpsPathData.HUNT_APPLY_READY) && now<target.getData(SrpsPathData.HUNT_APPLY_READY))return 0;
        target.setData(SrpsPathData.HUNT_APPLY_READY,now+20);
        int stacks=Math.min(100,mark.stacks+amount);
        target.setData(SrpsPathData.HUNT_MARK,new HuntMark(stacks,now+100,mark.stacks==0?now:mark.lastPulse));
        if(mark.stacks==0)pulse(target);
        return stacks-mark.stacks;
    }
    public static double detonate(ServerPlayer player,LivingEntity target) {
        int stacks=current(target).stacks;
        if(stacks==0)return 0;
        float before=target.getHealth();
        DamageSource source=target.damageSources().source(DAMAGE,player);
        PathAbilityEffects.secondary(() -> target.hurt(source,target.getMaxHealth()*(stacks/100f)));
        double dealt=Math.max(0,before-target.getHealth());
        if(dealt>0)target.removeData(SrpsPathData.HUNT_MARK);
        return dealt;
    }
    @SubscribeEvent public static void tick(EntityTickEvent.Post event) {
        if(!(event.getEntity() instanceof LivingEntity target) || target.level().isClientSide() || !target.hasData(SrpsPathData.HUNT_MARK))return;
        var mark=current(target);
        long now=target.level().getGameTime();
        if(mark.stacks>0 && target.isAlive() && now-mark.lastPulse>=mark.interval()) {
            target.setData(SrpsPathData.HUNT_MARK,new HuntMark(mark.stacks,mark.decayAt,now));
            pulse(target);
        }
    }
    private static void pulse(LivingEntity target) {
        double scale=0.5*Math.max(target.getBbWidth()/0.6f,target.getBbHeight()/1.8f);
        PhotonExecuter.EntityFx.execute(target,FX,new Vec3(0,target.getBbHeight()/2,0),Vec3.ZERO,new Vec3(scale,scale,scale),
            0,true,true,EntityEffectExecutor.AutoRotate.NONE);
    }
}
