package net.luoshu.srps.neoforge.system.path.abundance;

import java.util.Comparator;
import java.util.EnumSet;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// 非玩家侵蚀保存百点上限、属性增益、阶段攻击行为与复活冷却。
@EventBusSubscriber(modid="srps")
public final class MobErosion {
    public static final double MAX_POINTS=100;
    public static final int REVIVE_COOLDOWN=2400;
    public static final ResourceLocation MODIFIER=ResourceLocation.parse("srps:mob_erosion");
    private static final String POINTS="srps:mob_erosion",REVIVE="srps:mob_erosion_revive";
    private MobErosion() {}
    public static int stage(double points) {return points>=MAX_POINTS?4:points>=80?3:points>=20?2:points>0?1:0;}
    public static int stage(LivingEntity entity) {
        if(entity instanceof ServerPlayer player) {
            var state=AbundanceErosion.snapshot(player);
            return AbundanceErosion.stage(state.points(),state.terminal());
        }
        return ErosionPossession.isRemnant(entity)?4:stage(points(entity));
    }
    public static void syncVisualStage(LivingEntity entity) {
        int stage=stage(entity);
        int previous=entity.hasData(SrpsPathData.EROSION_STAGE)?entity.getData(SrpsPathData.EROSION_STAGE):0;
        if(previous!=stage)entity.setData(SrpsPathData.EROSION_STAGE,stage);
    }
    public static boolean canAttack(LivingEntity attacker,LivingEntity target) {
        if(attacker instanceof net.luoshu.srps.neoforge.entity.monster.CondensedZombie summon && !summon.isRemnant())return summon.acceptsTarget(target);
        if(attacker instanceof Player && target instanceof Player)return attacker!=target;
        int own=stage(attacker),other=stage(target);
        return other<own || other==own && attacker.getType()!=target.getType();
    }
    public static LivingEntity threat(LivingEntity entity) {
        int own=stage(entity);
        return entity.level().getEntitiesOfClass(LivingEntity.class,entity.getBoundingBox().inflate(16),other ->
            other!=entity && other.isAlive() && !other.isSpectator() && !(other instanceof Player player && player.isCreative())
                && !(entity instanceof Player && other instanceof Player)
                && stage(other)>own && entity.distanceToSqr(other)<=256 && entity.hasLineOfSight(other))
            .stream().min(Comparator.comparingDouble(entity::distanceToSqr)).orElse(null);
    }
    public static Vec3 escape(Mob navigator,LivingEntity threat) {
        Vec3 destination=navigator instanceof PathfinderMob pathfinder?DefaultRandomPos.getPosAway(pathfinder,16,7,threat.position()):
            navigator.position().add(navigator.position().subtract(threat.position()).normalize().scale(16));
        if(destination==null && navigator instanceof PathfinderMob pathfinder)destination=DefaultRandomPos.getPosAway(pathfinder,16,0,threat.position());
        return destination!=null && destination.distanceToSqr(threat.position())>navigator.distanceToSqr(threat)?destination:null;
    }
    public static double points(LivingEntity entity) {
        double value=entity.getPersistentData().getDouble(POINTS);
        return Double.isFinite(value)?Math.clamp(value,0,MAX_POINTS):0;
    }
    public static double add(LivingEntity entity,double amount) {
        if(entity instanceof Player || entity.level().isClientSide() || !Double.isFinite(amount) || amount<0)
            throw new IllegalArgumentException("生物侵蚀增量无效");
        double before=points(entity),after=Math.min(MAX_POINTS,before+amount);
        replace(entity,after);
        return after-before;
    }
    public static void replace(LivingEntity entity,double points) {
        if(entity instanceof Player || entity.level().isClientSide() || !Double.isFinite(points) || points<0 || points>MAX_POINTS)
            throw new IllegalArgumentException("生物侵蚀点数无效");
        entity.getPersistentData().putDouble(POINTS,points);refresh(entity);
        if(entity.getHealth()>entity.getMaxHealth())entity.setHealth(entity.getMaxHealth());
    }
    public static double speedModifier(double points) {return AbundanceErosion.curve(points).speedLoss()*(points>=80?1:-1);}
    public static int aggression(double points,boolean neutral,boolean hostile) {
        if(points>=80)return 2;
        if(points>=40 && (neutral || !hostile))return 1;
        if(points>=20 && !neutral && !hostile)return 3;
        return 0;
    }
    public static void refresh(LivingEntity entity) {
        syncVisualStage(entity);
        double points=points(entity);var curve=AbundanceErosion.curve(points);
        modifier(entity,Attributes.MAX_HEALTH,curve.attackBonus());
        modifier(entity,Attributes.ATTACK_DAMAGE,curve.attackBonus());
        modifier(entity,Attributes.MOVEMENT_SPEED,speedModifier(points));
        preventBreeding(entity);
        if(entity instanceof net.luoshu.srps.neoforge.entity.monster.CondensedZombie summon && !summon.isRemnant())return;
        if(entity instanceof Mob mob && points>=20 && mob.goalSelector.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof ErodedAttack))
            mob.goalSelector.addGoal(-1,new ErodedAttack(mob));
        if(entity instanceof Mob mob && points>0 && mob.goalSelector.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof ErodedAvoid))
            mob.goalSelector.addGoal(-2,new ErodedAvoid(mob));
    }
    private static void preventBreeding(LivingEntity entity) {
        if(points(entity)<40)return;
        if(entity instanceof Animal animal)animal.resetLove();
        if(entity instanceof AgeableMob mob && mob.getAge()>=0 && mob.getAge()<20)mob.setAge(20);
    }
    @SubscribeEvent public static void tick(EntityTickEvent.Pre event) {
        if(!event.getEntity().level().isClientSide() && event.getEntity() instanceof AgeableMob mob)preventBreeding(mob);
        if(!event.getEntity().level().isClientSide() && event.getEntity() instanceof Mob mob && stage(mob)>0) {
            if(mob.getTarget()!=null && !canAttack(mob,mob.getTarget())) {mob.setTarget(null);mob.getNavigation().stop();}
            var remembered=mob.getBrain().getMemoryInternal(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET);
            if(remembered!=null && remembered.isPresent() && !canAttack(mob,remembered.get())) {
                mob.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET);mob.getNavigation().stop();
            }
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void target(LivingChangeTargetEvent event) {
        var target=event.getNewAboutToBeSetTarget();
        if(!event.getEntity().level().isClientSide() && stage(event.getEntity())>0 && target!=null && !canAttack(event.getEntity(),target))
            event.setNewAboutToBeSetTarget(null);
    }
    @SubscribeEvent public static void particles(EntityTickEvent.Post event) {
        if(!event.getEntity().level().isClientSide() && event.getEntity() instanceof LivingEntity living && !(living instanceof Player))
            TemporaryAbundanceParticles.tick(living);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void breed(BabyEntitySpawnEvent event) {
        if(event.getParentA().level().isClientSide() || event.isCanceled())return;
        double first=points(event.getParentA()),second=points(event.getParentB());
        if(first>=40 || second>=40) {event.setCanceled(true);return;}
        if(event.getChild()!=null)replace(event.getChild(),(first+second)/2);
    }
    private static void modifier(LivingEntity entity,Holder<Attribute> type,double amount) {
        var attribute=entity.getAttribute(type);if(attribute==null)return;
        var previous=attribute.getModifier(MODIFIER);
        if(previous==null && amount==0 || previous!=null && previous.amount()==amount)return;
        attribute.removeModifier(MODIFIER);
        if(amount!=0)attribute.addTransientModifier(new AttributeModifier(MODIFIER,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    @SubscribeEvent public static void joined(EntityJoinLevelEvent event) {
        if(!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living && !(living instanceof Player)) {
            syncVisualStage(living);
            if(points(living)>0)refresh(living);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent event) {
        var entity=event.getEntity();
        if(entity instanceof Player || entity.level().isClientSide() || points(entity)<MAX_POINTS)return;
        long now=entity.getServer().overworld().getGameTime();
        if(!ErosionPossession.isRemnant(entity)) {
            var level=(net.minecraft.server.level.ServerLevel)entity.level();var position=entity.position();
            net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks.later(() -> {
                if(!event.isCanceled() && entity.isDeadOrDying())ErosionPossession.deathEffect(level,position);
            });
        }
        if(now<entity.getPersistentData().getLong(REVIVE))return;
        event.setCanceled(true);entity.getPersistentData().putLong(REVIVE,now+REVIVE_COOLDOWN);
        entity.setHealth(entity.getMaxHealth()*.5f);
    }
    private static final class ErodedAvoid extends Goal {
        private final Mob mob;
        private LivingEntity threat;
        private int repath;
        ErodedAvoid(Mob mob) {this.mob=mob;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {return !mob.isNoAi() && points(mob)>0 && (threat=threat(mob))!=null;}
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {repath=0;mob.setTarget(null);mob.getNavigation().stop();}
        @Override public void stop() {threat=null;mob.getNavigation().stop();}
        @Override public void tick() {
            mob.setTarget(null);
            if(--repath<=0) {
                repath=10;var destination=escape(mob,threat);
                if(destination!=null)mob.getNavigation().moveTo(destination.x,destination.y,destination.z,1.2);
            }
        }
    }
    private static final class ErodedAttack extends Goal {
        private final Mob mob;
        private LivingEntity target;
        private int cooldown,repath;
        ErodedAttack(Mob mob) {this.mob=mob;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        private int stage() {return aggression(points(mob),mob instanceof NeutralMob,mob instanceof Enemy);}
        private boolean valid(LivingEntity entity) {
            return entity!=null && entity!=mob && entity.isAlive() && !entity.isSpectator() && !entity.isInvulnerable()
                && (!(entity instanceof Player player) || !player.isCreative()) && mob.distanceToSqr(entity)<=256 && canAttack(mob,entity);
        }
        @Override public boolean canUse() {
            int stage=stage();if(stage==0 || mob.isNoAi())return false;
            if(stage==3)target=mob.getLastHurtByMob();
            else target=mob.level().getEntitiesOfClass(LivingEntity.class,mob.getBoundingBox().inflate(16),entity -> valid(entity)
                && (stage==2 || entity instanceof Player) && mob.hasLineOfSight(entity)).stream().min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
            return valid(target);
        }
        @Override public boolean canContinueToUse() {return stage()!=0 && !mob.isNoAi() && valid(target);}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {repath=0;mob.setTarget(target);}
        @Override public void stop() {if(mob.getTarget()==target)mob.setTarget(null);mob.getNavigation().stop();target=null;}
        @Override public void tick() {
            if(!valid(target))return;
            mob.setTarget(target);mob.getLookControl().setLookAt(target,30,30);
            if(--repath<=0) {repath=10;mob.getNavigation().moveTo(target,1);}
            if(cooldown>0)cooldown--;
            double reach=Math.max(1.5,mob.getBbWidth()+target.getBbWidth()*.5);
            if(cooldown==0 && mob.distanceToSqr(target)<=reach*reach && mob.hasLineOfSight(target)) {
                cooldown=20;mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                if(mob.getAttribute(Attributes.ATTACK_DAMAGE)!=null)mob.doHurtTarget(target);
                else target.hurt(mob.damageSources().mobAttack(mob),(float)(2*(1+AbundanceErosion.curve(points(mob)).attackBonus())));
            }
        }
    }
}
