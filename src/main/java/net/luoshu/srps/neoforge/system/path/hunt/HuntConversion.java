package net.luoshu.srps.neoforge.system.path.hunt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Supplier;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.*;

@EventBusSubscriber(modid="srps")
public record HuntConversion(int stacks,long decayAt) {
    public static final HuntConversion EMPTY=new HuntConversion(0,0);
    public static final Codec<HuntConversion> CODEC=RecordCodecBuilder.create(i -> i.group(
        Codec.intRange(0,100).fieldOf("stacks").forGetter(HuntConversion::stacks),
        Codec.LONG.fieldOf("decay_at").forGetter(HuntConversion::decayAt)
    ).apply(i,HuntConversion::new));

    public int stacksAt(long now) {
        if(now<decayAt)return stacks;
        return (int)Math.max(0,stacks-1-(now-decayAt)/100);
    }

    private static int current(LivingEntity target,Supplier<AttachmentType<HuntConversion>> type) {
        if(!target.hasData(type))return 0;
        var saved=target.getData(type);
        long now=target.level().getGameTime();
        if(now<saved.decayAt)return saved.stacks;
        int remaining=saved.stacksAt(now);
        if(remaining==0) {
            target.removeData(type);
            return 0;
        }
        target.setData(type,new HuntConversion(remaining,saved.decayAt+(saved.stacks-remaining)*100L));
        return remaining;
    }
    public static int convert(LivingEntity target,int limit,boolean vulnerable) {
        var mark=HuntMark.current(target);
        if(mark.stacks()==0)return 0;
        var type=vulnerable?SrpsPathData.HUNT_VULNERABILITY:SrpsPathData.HUNT_HEAL_REDUCTION;
        int existing=current(target,type);
        int moved=Math.min(Math.min(limit,mark.stacks()),100-existing);
        if(moved==0)return 0;
        if(moved==mark.stacks())target.removeData(SrpsPathData.HUNT_MARK);
        else target.setData(SrpsPathData.HUNT_MARK,new HuntMark(mark.stacks()-moved,mark.decayAt(),mark.lastPulse()));
        target.setData(type,new HuntConversion(existing+moved,target.level().getGameTime()+100));
        return moved;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void heal(LivingHealEvent event) {
        if(event.getEntity().level().isClientSide())return;
        int stacks=current(event.getEntity(),SrpsPathData.HUNT_HEAL_REDUCTION);
        if(stacks>0)event.setAmount(event.getAmount()*((100-stacks)/100f));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void damage(LivingDamageEvent.Pre event) {
        if(event.getEntity().level().isClientSide())return;
        int stacks=current(event.getEntity(),SrpsPathData.HUNT_VULNERABILITY);
        if(stacks>0)event.setNewDamage(event.getNewDamage()*((100+stacks)/100f));
    }
}
