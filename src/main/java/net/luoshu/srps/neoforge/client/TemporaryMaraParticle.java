package net.luoshu.srps.neoforge.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

// 临时借用 aPGCZ 丰饶粒子的原始动画，后续连同 temporary_mara 贴图删除。
public class TemporaryMaraParticle extends TextureSheetParticle {
    private static final float SIZE = 0.2F;
    private static final float SPEED_FACTOR = 0.2F;
    private static final float GRAVITY = 0.01F;
    private static final int BASE_LIFETIME = 8;
    private static final int LIFETIME_VARIANCE = 3;
    private static final int FRAME_TICKS = 5;
    private static final int FRAME_COUNT = 10;
    private static final int ROLL_START = 1;
    private static final float ANGULAR_VELOCITY = 0.05F;
    private static final float ANGULAR_ACCELERATION = 0.01F;
    private static final int FULL_BRIGHT = 15728880;

    private int frame;
    private float angularVelocity = ANGULAR_VELOCITY;

    private TemporaryMaraParticle(ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, SpriteSet sprites) {
        super(level, x, y, z);
        setSize(SIZE, SIZE);
        lifetime = Math.max(1, BASE_LIFETIME + random.nextInt(LIFETIME_VARIANCE * 2) - LIFETIME_VARIANCE);
        gravity = GRAVITY;
        hasPhysics = true;
        xd = xSpeed * SPEED_FACTOR;
        yd = ySpeed * SPEED_FACTOR;
        zd = zSpeed * SPEED_FACTOR;
        setSprite(sprites.get(0, 1));
    }

    public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, xSpeed, ySpeed, zSpeed) -> new TemporaryMaraParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, sprites);
    }

    @Override
    public int getLightColor(float partialTick) {
        return FULL_BRIGHT;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    @Override
    protected float getU0() {
        return sprite.getU((float) frame / FRAME_COUNT);
    }

    @Override
    protected float getU1() {
        return sprite.getU((float) (frame + 1) / FRAME_COUNT);
    }

    @Override
    public void tick() {
        super.tick();
        oRoll = roll;
        roll += angularVelocity;
        angularVelocity += ANGULAR_ACCELERATION;
        if (!removed) frame = (age / FRAME_TICKS % FRAME_COUNT + ROLL_START) * (FRAME_COUNT - 1) / FRAME_COUNT;
    }
}
