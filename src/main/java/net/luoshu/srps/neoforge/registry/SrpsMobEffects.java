package net.luoshu.srps.neoforge.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 注册原版状态栏显示的命途效果。
public final class SrpsMobEffects {
    public static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(Registries.MOB_EFFECT,"srps");
    public static final DeferredHolder<MobEffect,MobEffect> LAST_REPRIEVE=EFFECTS.register("last_reprieve",
        () -> new MobEffect(MobEffectCategory.BENEFICIAL,0xD5B77B) {});
    private SrpsMobEffects() {}
}
