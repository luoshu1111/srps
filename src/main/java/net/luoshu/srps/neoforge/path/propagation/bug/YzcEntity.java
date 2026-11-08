package net.luoshu.srps.neoforge.path.propagation.bug;

import net.luoshu.srps.neoforge.initial.SrpsEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

// 走地繁育虫使用现有模型动画，基础战斗属性取铁傀儡的一半。
public final class YzcEntity extends TamableAnimal implements GeoEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    public YzcEntity(EntityType<? extends YzcEntity> type, Level level) { super(type, level); }
    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 50).add(Attributes.MOVEMENT_SPEED, 0.125)
            .add(Attributes.ATTACK_DAMAGE, 7.5).add(Attributes.KNOCKBACK_RESISTANCE, 0.5).add(Attributes.STEP_HEIGHT, 0.5);
    }
    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new LeapAtTargetGoal(this, 0.4F));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(3, new FollowOwnerGoal(this, 1.5, 8, 3));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
        targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
        targetSelector.addGoal(3, new HurtByTargetGoal(this));
    }
    @Override
    public boolean canAttack(LivingEntity target) {
        return target != getOwner() && !isAlliedTo(target) && super.canAttack(target);
    }
    @Override
    public boolean isFood(ItemStack stack) { return false; }
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        YzcEntity child = SrpsEntities.YZC.get().create(level);
        if (child != null && getOwnerUUID() != null) {
            child.setOwnerUUID(getOwnerUUID());
            child.setTame(true, true);
        }
        return child;
    }
    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("attack", "attack");
        return super.doHurtTarget(target);
    }
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "locomotion", 4, state -> state.setAndContinue(
            RawAnimation.begin().thenLoop(state.isMoving() ? "walk" : "idle"))));
        controllers.add(new AnimationController<>(this, "attack", 0, state -> PlayState.STOP)
            .triggerableAnim("attack", RawAnimation.begin().thenPlay("attack")));
    }
    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
