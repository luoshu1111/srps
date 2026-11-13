package net.luoshu.srps.neoforge.registry;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 临时注册从 aPGCZ 借用的丰饶粒子，后续连同贴图和播放逻辑删除。
public final class SrpsParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES=DeferredRegister.create(Registries.PARTICLE_TYPE,"srps");
    public static final DeferredHolder<ParticleType<?>,SimpleParticleType> TEMPORARY_MARA=PARTICLES.register("temporary_mara",() -> new SimpleParticleType(true));
    private SrpsParticles() {}
}
