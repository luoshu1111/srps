package net.luoshu.srps.neoforge.initial;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 集中注册丰饶实际治疗使用的自定义粒子。
public final class SrpsParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES=DeferredRegister.create(Registries.PARTICLE_TYPE,"srps");
    public static final DeferredHolder<ParticleType<?>,SimpleParticleType> HEAL=PARTICLES.register("heal",() -> new SimpleParticleType(false));
    private SrpsParticles() {}
}
