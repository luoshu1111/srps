package net.luoshu.srps.neoforge.initial;

import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.path.general.progression.WeatheringCurseEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 集中注册命途药水效果。
public final class SrpsEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, SrpsNeoForge.MOD_ID);
    public static final DeferredHolder<MobEffect, WeatheringCurseEffect> WEATHERING_CURSE = EFFECTS.register("weathering_curse", WeatheringCurseEffect::new);
    public static final DeferredHolder<MobEffect, net.luoshu.srps.neoforge.path.preservation.PreservationWillEffect> PRESERVATION_WILL =
        EFFECTS.register("preservation_will", net.luoshu.srps.neoforge.path.preservation.PreservationWillEffect::new);
    private SrpsEffects() {}
}
