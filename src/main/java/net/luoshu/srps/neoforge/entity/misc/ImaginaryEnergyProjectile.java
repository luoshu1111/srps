package net.luoshu.srps.neoforge.entity.misc;

import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

public final class ImaginaryEnergyProjectile extends ThrowableProjectile {
    private static final double ENERGY_PER_FLIGHT_TICK = 0.1;
    private double initialEnergy = EnergyReleaseSettings.DEFAULT.energy();
    private double strength = EnergyReleaseSettings.DEFAULT.strength();
    private int flightTicks;

    public void setEnergy(double initialEnergy, double strength) {
        this.initialEnergy = initialEnergy;
        this.strength = strength;
    }

    public double remainingEnergy() {
        return Math.max(strength, initialEnergy - flightTicks * ENERGY_PER_FLIGHT_TICK);
    }

    public ImaginaryEnergyProjectile(EntityType<? extends ImaginaryEnergyProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() { return 0.0; }

    @Override
    public boolean canUsePortal(boolean allowPassengers) { return false; }

    @Override
    protected boolean canHitEntity(Entity target) {
        return !(target instanceof ImaginaryEnergyProjectile) && super.canHitEntity(target);
    }

    @Override
    public void tick() {
        Vec3 start = position();
        super.tick();
        if (isRemoved()) return;
        if (!level().isClientSide()) {
            flightTicks++;
            if (remainingEnergy() <= strength) {
                ImaginaryEnergyRelease.onEnergyThreshold(this, position(), remainingEnergy());
                finishHit(position());
            }
        } else {
            Vec3 step = position().subtract(start);
            int count = Math.max(1, (int) Math.ceil(step.length() / 0.2));
            for (int i = 0; i < count; i++) {
                Vec3 point = start.add(step.scale((double) i / count));
                level().addParticle(ParticleTypes.END_ROD, point.x, point.y, point.z, 0, 0, 0);
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (level().isClientSide()) return;
        ImaginaryEnergyRelease.onEntityHit(this, hit);
        finishHit(hit.getLocation());
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        if (level().isClientSide()) return;
        ImaginaryEnergyRelease.onBlockHit(this, hit);
        finishHit(hit.getLocation());
    }

    private void finishHit(Vec3 position) {
        ((ServerLevel) level()).sendParticles(ParticleTypes.END_ROD,
            position.x, position.y, position.z, 6, 0.08, 0.08, 0.08, 0.02);
        discard();
    }
}
