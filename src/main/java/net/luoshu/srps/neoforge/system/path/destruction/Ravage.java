package net.luoshu.srps.neoforge.system.path.destruction;

import java.util.*;
import java.util.function.Supplier;
import java.util.function.BooleanSupplier;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.bus.api.EventPriority;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid="srps")
public final class Ravage {
    private static final String OWNER="srps:ravage_source", HITS="srps:ravage_hits", LAST_HITS="srps:ravage_damage";
    private static final String OWNER_SCORE="srps:ravage_source_entry";
    private static final String PERSONAL_TEAM="srps:ravage_team";
    private static final ResourceKey<DamageType> DAMAGE=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.parse("srps:reprisal"));
    private Ravage() {}

    public static final class Hit {
        private final double damage;
        private final Set<UUID> recordedOn=new HashSet<>();

        public Hit(double damage) {this.damage=damage;}
    }

    private record HitCapture(ServerPlayer player,List<Hit> hits,Map<LivingEntity,Float> before) {
        boolean matches(LivingEntity target,DamageSource source) {return target==player || source.getEntity()==player;}
    }
    private static final ThreadLocal<HitCapture> CAPTURE=new ThreadLocal<>();
    private record AttackOrder(UUID target,int tick) {}
    private static final Map<LivingEntity,AttackOrder> ORDERS=new WeakHashMap<>();

    public static PathAbilityExecution.Frame recordHits(ServerPlayer player,Supplier<PathAbilityExecution.Frame> run) {
        var previous=CAPTURE.get();
        var capture=new HitCapture(player,new ArrayList<>(),new IdentityHashMap<>());
        CAPTURE.set(capture);
        try {
            var frame=run.get();
            if(frame==null || capture.hits.isEmpty())return frame;
            var hits=new ArrayList<>(frame.hits());
            hits.addAll(capture.hits);
            return frame.withHits(hits);
        } finally {
            if(previous==null)CAPTURE.remove();else CAPTURE.set(previous);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void beforeHit(LivingDamageEvent.Pre event) {
        var capture=CAPTURE.get();
        if(capture!=null && capture.matches(event.getEntity(),event.getSource()))
            capture.before.put(event.getEntity(),event.getEntity().getHealth());
    }
    @SubscribeEvent public static void afterHit(LivingDamageEvent.Post event) {
        var capture=CAPTURE.get();
        if(capture!=null && capture.matches(event.getEntity(),event.getSource())) {
            var health=capture.before.remove(event.getEntity());
            if(health!=null) {
                double lost=Math.min(event.getNewDamage(),health-event.getEntity().getHealth());
                if(lost>0)capture.hits.add(new Hit(lost));
            }
        }
        var source=event.getSource();
        if(event.getNewDamage()>0 && !PathAbilityEffects.isSecondary() && source.getEntity() instanceof ServerPlayer attacker
            && !source.is(DamageTypes.THORNS) && (source.getDirectEntity()==attacker || source.getDirectEntity() instanceof Projectile))
            ORDERS.put(attacker,new AttackOrder(event.getEntity().getUUID(),attacker.tickCount));
    }
    public static List<Hit> reflect(ServerPlayer source,LivingEntity target,List<Hit> hits,double ratio,BooleanSupplier budget) {
        if(hits.isEmpty() || !PathAbilityExecution.canHarm(source,target))return List.of();
        var damage=new DamageSource(source.registryAccess().holderOrThrow(DAMAGE),source);
        var actual=new ArrayList<Hit>();
        for(var hit:hits) {
            if(!target.isAlive() || !budget.getAsBoolean())break;
            double amount=hit.damage*ratio;
            if(!Double.isFinite(amount) || amount<=0)continue;
            float before=target.getHealth();
            PathAbilityEffects.secondary(() -> target.hurt(damage,(float)amount));
            double lost=before-target.getHealth();
            if(lost>0)actual.add(new Hit(lost));
        }
        if(actual.isEmpty() || !target.isAlive())return List.of();
        recordOn(source,target,actual);
        return actual;
    }
    private static void recordOn(ServerPlayer source,LivingEntity target,List<Hit> hits) {
        var stored=new ListTag();
        for(var hit:hits)if(hit.recordedOn.add(target.getUUID()))stored.add(DoubleTag.valueOf(hit.damage));
        if(stored.isEmpty())return;
        var data=target.getPersistentData();
        if(!isVoidranger(target)) {
            data.putUUID(OWNER,source.getUUID());
            data.putString(OWNER_SCORE,source.getScoreboardName());
        }
        data.putInt(HITS,(int)Math.min(Integer.MAX_VALUE,(long)data.getInt(HITS)+stored.size()));
        data.put(LAST_HITS,stored);
    }
    public static boolean isVoidranger(LivingEntity entity) {
        return entity.hasData(SrpsPathData.VOIDRANGER) && entity.getData(SrpsPathData.VOIDRANGER);
    }
    private static LivingEntity owner(Mob mob) {
        var id=mob.getPersistentData().getUUID(OWNER);
        return ((ServerLevel)mob.level()).getEntity(id) instanceof LivingEntity living?living:null;
    }
    public static boolean assimilate(ServerPlayer source,Mob mob,List<Hit> hits) {
        if(!PathAbilityExecution.canHarm(source,mob) || isVoidranger(mob))return false;
        recordOn(source,mob,hits);
        return assimilate(mob);
    }
    public static boolean assimilate(Mob mob) {
        if(!mob.isAlive() || isVoidranger(mob) || !mob.getPersistentData().hasUUID(OWNER)
            || mob.getPersistentData().getInt(HITS)<=mob.getMaxHealth()/2)return false;
        var owner=owner(mob);
        mob.setData(SrpsPathData.VOIDRANGER,true);
        mob.setPersistenceRequired();
        mob.setTarget(null);
        bindTeam(mob,owner);
        return true;
    }
    private static void bindTeam(Mob mob,LivingEntity owner) {
        var board=mob.level().getScoreboard();
        String entry=owner==null?mob.getPersistentData().getString(OWNER_SCORE):owner.getScoreboardName();
        PlayerTeam team=board.getPlayersTeam(entry);
        if(team==null) {
            String base="srps_"+mob.getPersistentData().getUUID(OWNER).toString().substring(0,8);
            var saved=owner==null?"":owner.getPersistentData().getString(PERSONAL_TEAM);
            team=saved.isEmpty()?null:board.getPlayerTeam(saved);
            if(team==null) {
                String name=base;
                for(int i=1;board.getPlayerTeam(name)!=null;i++)name=base+Integer.toString(i,36);
                team=board.addPlayerTeam(name);
                if(owner!=null)owner.getPersistentData().putString(PERSONAL_TEAM,name);
            }
            board.addPlayerToTeam(entry,team);
        }
        if(mob.getTeam()!=team)board.addPlayerToTeam(mob.getScoreboardName(),team);
    }
    private static boolean valid(Mob mob,LivingEntity target,LivingEntity owner,LivingEntity command) {
        if(target==null || target==mob || !target.isAlive() || target.isSpectator() || target.isInvulnerable()
            || target.level()!=mob.level()
            || target instanceof Player player && player.getAbilities().invulnerable)return false;
        if(target==owner)return !isVoidranger(mob) && !mob.isAlliedTo(owner);
        if(target instanceof Player player && owner instanceof ServerPlayer serverOwner && !PathAbilityExecution.canHarm(serverOwner,player))return false;
        boolean order=command==target;
        if(mob.isAlliedTo(target) || owner!=null && owner.isAlliedTo(target))
            return order && isVoidranger(target) && (mob.getTeam()==null || mob.getTeam().isAllowFriendlyFire());
        return !isVoidranger(target) || order;
    }
    private static LivingEntity commanded(LivingEntity owner) {
        if(owner==null)return null;
        var order=ORDERS.get(owner);
        return order!=null && owner.tickCount-order.tick<100 && ((ServerLevel)owner.level()).getEntity(order.target) instanceof LivingEntity target
            ?target:null;
    }
    private static boolean valid(Mob mob,LivingEntity target) {
        var owner=owner(mob);
        return valid(mob,target,owner,commanded(owner));
    }
    @SubscribeEvent public static void targeting(LivingChangeTargetEvent event) {
        if(event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel && mob.getPersistentData().hasUUID(OWNER)
            && event.getNewAboutToBeSetTarget()!=null && !valid(mob,event.getNewAboutToBeSetTarget()))
            event.setNewAboutToBeSetTarget(null);
    }
    @SubscribeEvent public static void preventFriendlyHit(LivingIncomingDamageEvent event) {
        if(event.getSource().getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel && mob.getPersistentData().hasUUID(OWNER)
            && !valid(mob,event.getEntity()))event.setCanceled(true);
    }
    @SubscribeEvent public static void tick(EntityTickEvent.Post event) {
        if(!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)
            || !mob.getPersistentData().hasUUID(OWNER) || mob.isNoAi() || !mob.isAlive() || mob.tickCount%10!=0)return;
        var owner=owner(mob);
        boolean follower=isVoidranger(mob) && owner!=null;
        if(follower)bindTeam(mob,owner);
        var command=commanded(owner);
        var remembered=mob.getBrain().getMemoryInternal(MemoryModuleType.ATTACK_TARGET);
        if(remembered!=null && remembered.isPresent() && !valid(mob,remembered.get(),owner,command))
            mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        var target=command;
        if(!valid(mob,target,owner,command) || mob.distanceToSqr(target)>256)target=null;
        if(target==null && follower && mob.distanceToSqr(owner)>100) {
            mob.setTarget(null);
            mob.getNavigation().moveTo(owner,1.2);
            return;
        }
        if(target==null)target=level.getEntitiesOfClass(LivingEntity.class,mob.getBoundingBox().inflate(16),
            other -> valid(mob,other,owner,command) && mob.distanceToSqr(other)<=256 && mob.hasLineOfSight(other))
            .stream().min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
        mob.setTarget(target);
        if(target==null) {
            if(follower && mob.distanceToSqr(owner)>9)mob.getNavigation().moveTo(owner,1.1);
            return;
        }
        mob.getLookControl().setLookAt(target,30,30);
        mob.getNavigation().moveTo(target,1.1);
        if(mob.tickCount%20==0 && mob.isWithinMeleeAttackRange(target) && mob.hasLineOfSight(target)) {
            if(mob.getAttribute(Attributes.ATTACK_DAMAGE)!=null)mob.doHurtTarget(target);
            else target.hurt(mob.damageSources().mobAttack(mob),2);
        }
    }
}
