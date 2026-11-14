package net.luoshu.srps.neoforge.system.path.abundance;

import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.network.ErosionPossessionSync;
import net.luoshu.srps.neoforge.registry.SrpsAttributes;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

// 终末侵蚀以原版寻路驱动玩家身体，服务端控制攻击并在确认死亡后生成遗骸。
@EventBusSubscriber(modid="srps")
public final class ErosionPossession {
    public static final double SPEED=Math.sqrt(.06);
    public static final net.minecraft.resources.ResourceLocation INHERITANCE=net.minecraft.resources.ResourceLocation.parse("srps:erosion_inheritance");
    private static final String REMNANT="srps:erosion_remnant";
    private static final Map<ServerPlayer,Control> CONTROLS=new WeakHashMap<>();
    private static final java.util.Set<ServerPlayer> CONVERTED=java.util.Collections.newSetFromMap(new WeakHashMap<>());
    static final class AttackProgress {
        private final Map<UUID,Long> skipped=new java.util.HashMap<>();
        private UUID target;
        private long ticks,missed;
        private int targetMissed;
        void tick() {
            ticks++;missed++;
            skipped.values().removeIf(until -> until<=ticks);
            if(target!=null && ++targetMissed>=100) {
                skipped.put(target,ticks+200);target=null;targetMissed=0;
            }
        }
        boolean available(UUID candidate) {return !skipped.containsKey(candidate);}
        void target(UUID next) {
            if(!java.util.Objects.equals(target,next)) {target=next;targetMissed=0;}
        }
        void hit() {missed=0;targetMissed=0;}
        boolean decay() {return missed>=200 && (missed-200)%20==0;}
    }
    private static final class Control {
        final Zombie navigator;
        final AttackProgress progress=new AttackProgress();
        Path path;
        int replan,attack,aligned;
        LivingEntity aimedTarget;
        LivingEntity fleeing;
        double vertical;
        Vec3 horizontal=Vec3.ZERO;
        boolean attacking;
        Control(ServerPlayer player) {
            navigator=new Zombie(EntityType.ZOMBIE,player.serverLevel());
            navigator.getNavigation().setCanFloat(true);
        }
    }
    private static final class RemnantTarget extends net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal<LivingEntity> {
        RemnantTarget(Zombie zombie) {super(zombie,LivingEntity.class,10,true,false,entity -> entity!=zombie && !entity.isInvulnerable() && MobErosion.canAttack(zombie,entity));}
    }
    private static final class RemnantAttack extends net.minecraft.world.entity.ai.goal.ZombieAttackGoal {
        RemnantAttack(Zombie zombie) {super(zombie,1,true);}
        private boolean reaches(LivingEntity target) {
            double reach=mob.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
            return target!=null && target.isAlive() && MobErosion.canAttack(mob,target) && target.getBoundingBox().distanceToSqr(mob.getEyePosition())<reach*reach && mob.hasLineOfSight(target);
        }
        @Override public boolean canUse() {return super.canUse() || reaches(mob.getTarget());}
        @Override protected boolean canPerformAttack(LivingEntity target) {return isTimeToAttack() && reaches(target);}
    }
    private ErosionPossession() {}
    static boolean isRemnant(LivingEntity entity) {return entity.getPersistentData().getBoolean(REMNANT);}
    public static boolean inFront(Player player,net.minecraft.world.entity.Entity target) {
        var direction=target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        var look=player.getLookAngle();
        return look.x*direction.x+look.z*direction.z>0;
    }
    public static boolean lookingAt(Player player,LivingEntity target) {
        var eye=player.getEyePosition();var direction=target.getBoundingBox().getCenter().subtract(eye);
        return inFront(player,target) && player.getLookAngle().dot(direction.normalize())>=.999
            && target.getBoundingBox().clip(eye,eye.add(player.getLookAngle().scale(player.entityInteractionRange()))).isPresent();
    }
    private static void face(ServerPlayer player,Vec3 direction) {
        float desiredYaw=(float)(Math.atan2(-direction.x,direction.z)*180/Math.PI);
        float desiredPitch=(float)(-Math.atan2(direction.y,direction.horizontalDistance())*180/Math.PI);
        float yaw=net.minecraft.util.Mth.approachDegrees(player.getYRot(),desiredYaw,12);
        player.setYRot(yaw);player.setYHeadRot(yaw);player.setYBodyRot(yaw);
        player.setXRot(net.minecraft.util.Mth.approachDegrees(player.getXRot(),desiredPitch,12));
    }
    public static void tick(ServerPlayer player) {
        if(!AbundanceErosion.terminal(player)) {CONTROLS.remove(player);return;}
        var control=CONTROLS.computeIfAbsent(player,Control::new);
        if(control.navigator.level()!=player.level()) {CONTROLS.remove(player);control=CONTROLS.computeIfAbsent(player,Control::new);}
        player.stopUsingItem();player.stopRiding();
        if(player.isSleeping())player.stopSleepInBed(true,true);
        if(player.containerMenu!=player.inventoryMenu)player.closeContainer();
        player.setSprinting(false);player.setShiftKeyDown(false);
        if(player.isFallFlying())player.stopFallFlying();
        if(player.getAbilities().flying) {player.getAbilities().flying=false;player.onUpdateAbilities();}
        player.setOnGround(!player.level().noCollision(player,player.getBoundingBox().move(0,-.01,0)));
        var threat=MobErosion.threat(player);
        var progress=control.progress;progress.tick();
        var locked=control.aimedTarget;
        var target=player.level().getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(Math.max(16,player.entityInteractionRange())),entity ->
            entity!=player && entity.isAlive() && !entity.isInvulnerable() && !entity.isSpectator()
                && threat==null && progress.available(entity.getUUID()) && MobErosion.canAttack(player,entity)
                && (!(entity instanceof Player other) || (!other.isCreative() && player.canHarmPlayer(other))))
            .stream().min(Comparator.<LivingEntity>comparingInt(entity -> entity==locked?0:1).thenComparingDouble(player::distanceToSqr)).orElse(null);
        progress.target(target==null?null:target.getUUID());
        if(control.fleeing!=threat || control.aimedTarget!=target)control.replan=0;
        control.fleeing=threat;
        if(--control.replan<=0) {
            control.replan=20;
            control.navigator.setPos(player.position());control.navigator.setOnGround(true);
            BlockPos destination=target==null?player.blockPosition().offset(player.getRandom().nextInt(13)-6,0,player.getRandom().nextInt(13)-6):target.blockPosition();
            if(threat!=null) {
                var escape=MobErosion.escape(control.navigator,threat);
                destination=escape==null?player.blockPosition():BlockPos.containing(escape);
            }
            control.path=player.level().hasChunkAt(destination)?control.navigator.getNavigation().createPath(destination,0):null;
            if(control.path!=null && control.path.getNodeCount()>1 && control.path.getNextNodePos().equals(player.blockPosition()))control.path.advance();
        }
        Vec3 horizontal=Vec3.ZERO;boolean jump=false;
        if(control.path!=null && !(player.onGround() && target!=null && player.canInteractWithEntity(target,0) && Math.abs(player.getY()-target.getY())<.5 && player.hasLineOfSight(target))) {
            while(!control.path.isDone() && player.position().distanceToSqr(control.path.getNextEntityPos(player))<.25)control.path.advance();
            if(!control.path.isDone()) {
                var delta=control.path.getNextEntityPos(player).subtract(player.position());
                horizontal=new Vec3(delta.x,0,delta.z).normalize();
                jump=delta.y>.45 && player.onGround() && (player.horizontalCollision || delta.horizontalDistanceSqr()<.81);
            }
        }
        if(player.onGround() && control.vertical<0)control.vertical=0;
        control.vertical=jump?.42:player.isInWater()?.04:(control.vertical-player.getGravity())*.98;
        var floor=player.getBlockPosBelowThatAffectsMyMovement();
        float friction=player.level().getBlockState(floor).getFriction(player.level(),floor,player);
        double drag=player.onGround()?friction*.91:.91;
        double acceleration=player.onGround()?SPEED*SPEED*.21600002/(friction*friction*friction):.02;
        control.horizontal=control.horizontal.add(horizontal.scale(acceleration*.98));
        player.setDeltaMovement(Vec3.ZERO);
        float previousYaw=player.getYRot(),previousPitch=player.getXRot();
        var before=player.position();
        player.move(MoverType.SELF,control.horizontal.add(0,control.vertical,0));
        var moved=player.position().subtract(before);
        control.horizontal=new Vec3(moved.x,0,moved.z).scale(drag);
        player.doCheckFallDamage(moved.x,moved.y,moved.z,player.onGround());
        if(target!=null)face(player,target.getBoundingBox().getCenter().subtract(player.getEyePosition()));
        else if(horizontal.lengthSqr()>0)face(player,horizontal);
        player.calculateEntityAnimation(false);
        player.serverLevel().getChunkSource().move(player);
        if(player.getYRot()!=previousYaw || player.getXRot()!=previousPitch) {
            player.serverLevel().getChunkSource().broadcast(player,new net.minecraft.network.protocol.game.ClientboundMoveEntityPacket.Rot(player.getId(),
                (byte)net.minecraft.util.Mth.floor(player.getYRot()*256/360),(byte)net.minecraft.util.Mth.floor(player.getXRot()*256/360),player.onGround()));
            player.serverLevel().getChunkSource().broadcast(player,new net.minecraft.network.protocol.game.ClientboundRotateHeadPacket(player,
                (byte)net.minecraft.util.Mth.floor(player.getYHeadRot()*256/360)));
        }
        if(player.connection!=null) {player.connection.resetPosition();ErosionPossessionSync.send(player);}
        if(target!=control.aimedTarget) {control.aimedTarget=target;control.aligned=0;}
        control.aligned=target!=null && lookingAt(player,target)?Math.min(3,control.aligned+1):0;
        if(control.attack>0)control.attack--;
        if(target!=null && control.aligned>=3 && control.attack==0 && player.getAttackStrengthScale(0)>=1 && player.canInteractWithEntity(target,0) && player.hasLineOfSight(target)) {
            control.attack=Math.max(1,(int)Math.ceil(player.getCurrentItemAttackStrengthDelay()));control.attacking=true;
            float health=target.getHealth()+target.getAbsorptionAmount();
            try {player.swing(InteractionHand.MAIN_HAND,true);player.attack(target);}
            finally {control.attacking=false;}
            if(target.getHealth()+target.getAbsorptionAmount()<health)progress.hit();
        }
        if(player.isAlive() && progress.decay()) {
            player.setHealth(Math.max(0,player.getHealth()-1));
            if(!player.isAlive())player.die(player.damageSources().starve());
        }
    }
    @SubscribeEvent public static void attack(AttackEntityEvent event) {
        if(!AbundanceErosion.terminal(event.getEntity()))return;
        var control=CONTROLS.get(event.getEntity());
        if(control==null || !control.attacking || !(event.getTarget() instanceof LivingEntity living) || !lookingAt(event.getEntity(),living))event.setCanceled(true);
    }
    @SubscribeEvent public static void use(LivingEntityUseItemEvent.Start event) {
        if(event.getEntity() instanceof Player player && AbundanceErosion.terminal(player))event.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent event) {
        if(event.getEntity().level() instanceof net.minecraft.server.level.ServerLevel level && isRemnant(event.getEntity())) {
            var entity=event.getEntity();var position=entity.position();
            PathTasks.later(() -> {
                if(!event.isCanceled() && entity.isDeadOrDying()) {
                    deathEffect(level,position);
                    level.playSound(null,position.x,position.y,position.z,net.minecraft.sounds.SoundEvents.TOTEM_USE,entity.getSoundSource(),1,.5f);
                }
            });
            return;
        }
        if(!(event.getEntity() instanceof ServerPlayer player) || !player.hasData(SrpsPathData.EROSION) || !player.getData(SrpsPathData.EROSION).terminal())return;
        var level=player.serverLevel();var position=player.position();float yaw=player.getYRot();
        double attack=player.getAttributeValue(Attributes.ATTACK_DAMAGE),pathAttack=player.getAttributeValue(SrpsAttributes.ATTACK),health=player.getMaxHealth(),reach=player.entityInteractionRange();
        PathTasks.later(() -> {
            if(event.isCanceled() || player.isAlive() || !CONVERTED.add(player))return;
            var zombie=net.luoshu.srps.neoforge.registry.SrpsEntities.CONDENSED_ZOMBIE.get().create(level);
            if(zombie==null)return;
            zombie.skinProfile(player.getGameProfile());
            zombie.moveTo(position.x,position.y,position.z,yaw,0);
            net.neoforged.neoforge.event.EventHooks.finalizeMobSpawn(zombie,level,level.getCurrentDifficultyAt(zombie.blockPosition()),
                net.minecraft.world.entity.MobSpawnType.CONVERSION,new Zombie.ZombieGroupData(false,false));
            if(zombie.isSpawnCancelled())return;
            for(var slot:net.minecraft.world.entity.EquipmentSlot.values())zombie.setItemSlot(slot,net.minecraft.world.item.ItemStack.EMPTY);
            zombie.setBaby(false);zombie.setNoAi(false);zombie.setPersistenceRequired();
            inherit(zombie,Attributes.ATTACK_DAMAGE,attack);
            inherit(zombie,SrpsAttributes.ATTACK,pathAttack);
            inherit(zombie,Attributes.MOVEMENT_SPEED,SPEED);
            inherit(zombie,Attributes.MAX_HEALTH,health);zombie.setHealth(zombie.getMaxHealth());
            inherit(zombie,Attributes.ENTITY_INTERACTION_RANGE,reach);
            zombie.getPersistentData().putBoolean(REMNANT,true);
            zombie.setCustomName(player.getDisplayName());
            if(level.addFreshEntity(zombie)) {
                deathEffect(level,position);
                level.playSound(null,position.x,position.y,position.z,net.minecraft.sounds.SoundEvents.TOTEM_USE,net.minecraft.sounds.SoundSource.PLAYERS,1,1);
            }
            CONTROLS.remove(player);
        });
    }
    static void deathEffect(net.minecraft.server.level.ServerLevel level,Vec3 position) {
        deathParticles(level,position);
        var origin=BlockPos.containing(position);
        var targets=BlockPos.betweenClosedStream(origin.offset(-3,-3,-3),origin.offset(3,3,3))
            .filter(pos -> pos.distSqr(origin)<=9 && level.hasChunkAt(pos)
                && level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock)
            .map(BlockPos::immutable).toList();
        for(var target:targets) {
            if(net.minecraft.world.item.BoneMealItem.growCrop(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE_MEAL),level,target))
                level.levelEvent(1505,target,0);
        }
    }
    private static void deathParticles(net.minecraft.server.level.ServerLevel level,Vec3 position) {
        var origin=BlockPos.containing(position);
        var effect=new com.lowdragmc.photon.command.BlockEffectCommand();
        effect.setLocation(net.minecraft.resources.ResourceLocation.parse("eff_yx_death:eff_yx_death"));
        effect.setPos(origin);
        effect.setOffset(position.add(0,2,0).subtract(Vec3.atCenterOf(origin)));
        effect.setAllowMulti(true);
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(level,new net.minecraft.world.level.ChunkPos(origin),effect);
    }
    private static void inherit(Zombie zombie,net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> type,double value) {
        var attribute=zombie.getAttribute(type);
        attribute.addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(INHERITANCE,value/attribute.getValue()-1,
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    @SubscribeEvent public static void joined(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if(event.getLevel().isClientSide() || !(event.getEntity() instanceof Zombie zombie) || !zombie.getPersistentData().getBoolean(REMNANT))return;
        zombie.getNavigation().setCanFloat(true);
        if(zombie.goalSelector.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof RemnantAttack)) {
            zombie.goalSelector.removeAllGoals(goal -> goal.getClass()==net.minecraft.world.entity.ai.goal.ZombieAttackGoal.class);
            zombie.goalSelector.addGoal(2,new RemnantAttack(zombie));
        }
        if(zombie.targetSelector.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof RemnantTarget))
            zombie.targetSelector.addGoal(2,new RemnantTarget(zombie));
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {CONTROLS.remove(event.getEntity());}
    @SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {CONTROLS.clear();CONVERTED.clear();}
}
