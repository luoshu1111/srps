package net.luoshu.srps.neoforge.path.hunt;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.general.talent.ExclusiveTalents;
import net.luoshu.srps.neoforge.path.preservation.PreservationExclusiveTalents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// 巡猎记录发射武器与实耗箭矢，并让弹射物在原速度下有限转向追猎标记。
// @EventBusSubscriber(modid="srps")
public final class HuntExclusiveTalents {
    private static final String ENDED="srps_hunt_ended";
    private static final String REFUNDED="srps_hunt_refunded";
    private static final String PAID="srps_hunt_homing_paid";
    private static final Map<Projectile,Shot> SHOTS=new WeakHashMap<>();
    private static final Map<Projectile,UUID> TARGETS=new WeakHashMap<>();
    private record Shot(ItemStack weapon,ItemStack ammo) {}
    private HuntExclusiveTalents() {}
    public static void fired(Projectile projectile,LivingEntity shooter,ItemStack weapon,ItemStack ammo) {
        if(shooter instanceof ServerPlayer && !projectile.level().isClientSide) {
            ItemStack consumed=projectile instanceof AbstractArrow && !(projectile instanceof ThrownTrident)
                && ammo.getItem() instanceof ArrowItem && !ammo.has(DataComponents.INTANGIBLE_PROJECTILE)
                && !shooter.hasInfiniteMaterials()?ammo.copyWithCount(1):ItemStack.EMPTY;
            SHOTS.put(projectile,new Shot(weapon,consumed));
        }
    }
    @SubscribeEvent public static void damage(LivingDamageEvent.Post event) {
        if(ExclusiveTalents.isSecondary() || !(event.getNewDamage()>0) || !Float.isFinite(event.getNewDamage())
            || !(event.getSource().getEntity() instanceof ServerPlayer player) || event.getEntity()==player)return;
        ItemStack weapon=ItemStack.EMPTY;
        if(event.getSource().getDirectEntity() instanceof Projectile projectile) {
            projectile.getPersistentData().putBoolean(ENDED,true);
            var shot=SHOTS.get(projectile);
            if(shot!=null) {
                weapon=shot.weapon();
                if(ExclusiveTalents.level(player,AffixType.ARROW_REFUND)>0 && !shot.ammo().isEmpty()
                    && !projectile.getPersistentData().getBoolean(REFUNDED)) {
                    projectile.getPersistentData().putBoolean(REFUNDED,true);
                    if(projectile instanceof AbstractArrow arrow)arrow.pickup=AbstractArrow.Pickup.DISALLOWED;
                    var returned=shot.ammo().copy();
                    if(!player.getInventory().add(returned))player.drop(returned,false);
                }
            } else if(projectile instanceof ThrownTrident trident)weapon=trident.getPickupItemStackOrigin();
        } else if(event.getSource().getDirectEntity()==player && event.getSource().is(DamageTypes.PLAYER_ATTACK))
            weapon=player.getMainHandItem();
        int level=ExclusiveTalents.level(player,AffixType.WEAPON_BURST);
        if(level>0 && isWeapon(weapon))PreservationExclusiveTalents.repair(player,weapon,level);
    }
    private static boolean isWeapon(ItemStack stack) {
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.getItem() instanceof ProjectileWeaponItem
            || stack.getItem() instanceof TridentItem || stack.getItem() instanceof MaceItem;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void impact(ProjectileImpactEvent event) {
        if(!event.isCanceled() && !event.getProjectile().level().isClientSide)
            event.getProjectile().getPersistentData().putBoolean(ENDED,true);
    }
    @SubscribeEvent public static void tick(EntityTickEvent.Pre event) {
        if(!(event.getEntity() instanceof Projectile projectile) || projectile.level().isClientSide
            || !(projectile.getOwner() instanceof ServerPlayer player) || projectile.isRemoved()
            || projectile.onGround() || projectile.getPersistentData().getBoolean(ENDED)
            || projectile instanceof AbstractArrow arrow && arrow.isNoPhysics())return;
        int level=ExclusiveTalents.activeLevel(player,AffixType.HOMING);
        if(level<=0)return;
        double radius=2.0*level;
        UUID id=TARGETS.get(projectile);
        LivingEntity target=id==null?null:player.serverLevel().getEntity(id) instanceof LivingEntity living?living:null;
        if(projectile.tickCount%5==0 || id==null) {
            target=null;double closest=radius*radius;
            for(var marked:HuntTalents.markedTargets(player).keySet()) {
                var candidate=player.serverLevel().getEntity(marked);
                if(candidate instanceof LivingEntity living && valid(projectile,player,living,radius)) {
                    double distance=projectile.distanceToSqr(living);
                    if(distance<=closest) {closest=distance;target=living;}
                }
            }
            if(target==null)TARGETS.remove(projectile);else TARGETS.put(projectile,target.getUUID());
        }
        if(target==null || !valid(projectile,player,target,radius))return;
        if(!projectile.getPersistentData().getBoolean(PAID)) {
            if(!ExclusiveTalents.spend(player,level+1))return;
            projectile.getPersistentData().putBoolean(PAID,true);
        }
        projectile.setDeltaMovement(turn(projectile.getDeltaMovement(),target.getBoundingBox().getCenter().subtract(projectile.position()),Math.toRadians(2.0*level)));
        projectile.hasImpulse=true;
    }
    private static boolean valid(Projectile projectile,ServerPlayer player,LivingEntity target,double radius) {
        return target.isAlive() && target!=player && !player.isAlliedTo(target)
            && HuntTalents.markedTargets(player).containsKey(target.getUUID()) && projectile.distanceToSqr(target)<=radius*radius
            && projectile.level().clip(new ClipContext(projectile.position(),target.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,projectile)).getType()==HitResult.Type.MISS;
    }
    public static Vec3 turn(Vec3 velocity,Vec3 desired,double maximumAngle) {
        double speed=velocity.length();
        if(speed<1e-9 || desired.lengthSqr()<1e-18)return velocity;
        Vec3 from=velocity.scale(1/speed),to=desired.normalize();
        double angle=Math.acos(Math.clamp(from.dot(to),-1,1));
        if(angle<=maximumAngle)return to.scale(speed);
        Vec3 axis=from.cross(to);
        if(axis.lengthSqr()<1e-12)axis=from.cross(Math.abs(from.y)<.9?new Vec3(0,1,0):new Vec3(1,0,0));
        axis=axis.normalize();
        return from.scale(Math.cos(maximumAngle)).add(axis.cross(from).scale(Math.sin(maximumAngle))).normalize().scale(speed);
    }
}
