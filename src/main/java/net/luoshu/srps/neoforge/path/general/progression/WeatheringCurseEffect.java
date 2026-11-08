package net.luoshu.srps.neoforge.path.general.progression;

import java.util.List;
import net.minecraft.world.effect.*;

// 背离主命途的一分钟内持续凋零并每三秒随机施加负面效果。
public final class WeatheringCurseEffect extends MobEffect {
    private static final List<net.minecraft.core.Holder<MobEffect>> DEBUFFS = List.of(MobEffects.MOVEMENT_SLOWDOWN,
        MobEffects.DIG_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.BLINDNESS, MobEffects.CONFUSION,
        MobEffects.HUNGER, MobEffects.POISON, MobEffects.DARKNESS);
    public WeatheringCurseEffect() { super(MobEffectCategory.HARMFUL, 0x8A7C66); }
    public static void tick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        var entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        var curse = entity.getEffect(net.luoshu.srps.neoforge.initial.SrpsEffects.WEATHERING_CURSE);
        if (curse == null) return;
        if (!entity.hasEffect(MobEffects.WITHER)) entity.addEffect(new MobEffectInstance(MobEffects.WITHER, curse.getDuration(), 0));
        if ((1200 - curse.getDuration()) % 60 == 0)
            entity.addEffect(new MobEffectInstance(DEBUFFS.get(entity.getRandom().nextInt(DEBUFFS.size())), Math.min(60, curse.getDuration()), 0));
    }
}
