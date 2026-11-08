package net.luoshu.srps.neoforge.client.particle;

import net.luoshu.srps.neoforge.initial.SrpsParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

// 治疗图标缓慢上浮并淡出，使用独立治疗贴图精灵。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class HealParticle extends TextureSheetParticle {
    private HealParticle(ClientLevel level,double x,double y,double z,double dx,double dy,double dz,SpriteSet sprites) {
        super(level,x,y,z,dx,dy,dz);
        xd=dx;yd=0.025+Math.abs(dy)*0.3;zd=dz;lifetime=24;quadSize=0.12f;hasPhysics=false;pickSprite(sprites);
    }
    @Override public ParticleRenderType getRenderType() {return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;}
    @Override public void tick() {super.tick();alpha=1-(float)age/lifetime;}
    @SubscribeEvent public static void register(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(SrpsParticles.HEAL.get(),Provider::new);
    }
    private record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override public Particle createParticle(SimpleParticleType type,ClientLevel level,double x,double y,double z,double dx,double dy,double dz) {
            return new HealParticle(level,x,y,z,dx,dy,dz,sprites);
        }
    }
}
