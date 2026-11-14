package net.luoshu.srps.neoforge.entity.monster;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.component.ResolvableProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.luoshu.srps.neoforge.system.path.abundance.MobErosion;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.ZombieAttackGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class CondensedZombie extends Zombie {
    public static final int EMERGE_TICKS=40;
    public static final int LIFETIME_TICKS=1200;
    public static final double INITIAL_EROSION=50;
    private static final EntityDataAccessor<Integer> EMERGING=SynchedEntityData.defineId(CondensedZombie.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> PROFILE=SynchedEntityData.defineId(CondensedZombie.class,EntityDataSerializers.COMPOUND_TAG);
    private GameProfile skinProfile;
    private UUID ownerId;
    private long expiresAt;
    private boolean returnsErosion=true;
    public CondensedZombie(EntityType<? extends Zombie> type,Level level) {
        super(type,level);setPersistenceRequired();setCanPickUpLoot(false);
        if(level instanceof ServerLevel server)expiresAt=server.getServer().overworld().getGameTime()+LIFETIME_TICKS;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {super.defineSynchedData(builder);builder.define(EMERGING,0);builder.define(PROFILE,new CompoundTag());}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(2,new ZombieAttackGoal(this,1,false));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    public void skinProfile(GameProfile profile) {
        entityData.set(PROFILE,(CompoundTag)ResolvableProfile.CODEC.encodeStart(NbtOps.INSTANCE,new ResolvableProfile(profile)).getOrThrow());
    }
    public GameProfile skinProfile() {
        if(skinProfile==null)skinProfile=ResolvableProfile.CODEC.parse(NbtOps.INSTANCE,entityData.get(PROFILE)).result().filter(profile -> profile.id().isPresent())
            .map(ResolvableProfile::gameProfile).orElseGet(() -> new GameProfile(getUUID(),""));
        return skinProfile;
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);if(PROFILE.equals(key))skinProfile=null;
    }
    public boolean isRemnant() {return getPersistentData().getBoolean("srps:erosion_remnant");}
    public UUID ownerId() {return ownerId;}
    public ServerPlayer owner() {return ownerId!=null && level().getPlayerByUUID(ownerId) instanceof ServerPlayer player?player:null;}
    public boolean rebellious() {return MobErosion.points(this)>=MobErosion.MAX_POINTS;}
    public int emergingTicks() {return entityData.get(EMERGING);}
    public float emergence(float partialTick) {return 1-Math.clamp((emergingTicks()-partialTick)/EMERGE_TICKS,0,1);}
    public boolean acceptsTarget(LivingEntity target) {
        var owner=owner();
        if(owner==null || !owner.isAlive() || owner.level()!=level() || target==null || target==this || !target.isAlive()
            || target.level()!=level() || target.isSpectator() || target.isInvulnerable())return false;
        if(rebellious())return target==owner && !owner.getAbilities().invulnerable;
        return !(target instanceof CondensedZombie summon && ownerId.equals(summon.ownerId)) && PathAbilityExecution.canHarm(owner,target);
    }
    @Override public boolean canAttack(LivingEntity target) {return emergingTicks()==0 && (isRemnant()?MobErosion.canAttack(this,target):acceptsTarget(target)) && super.canAttack(target);}
    @Override public boolean doHurtTarget(Entity target) {return target instanceof LivingEntity living && canAttack(living) && super.doHurtTarget(target);}
    @Override protected boolean isSunSensitive() {return false;}
    @Override protected SoundEvent getAmbientSound() {return SoundEvents.HUSK_AMBIENT;}
    @Override protected SoundEvent getStepSound() {return SoundEvents.HUSK_STEP;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return random.nextInt(4)==0?SoundEvents.PLAYER_HURT:SoundEvents.HUSK_HURT;}
    @Override protected SoundEvent getDeathSound() {return random.nextInt(4)==0?SoundEvents.PLAYER_DEATH:SoundEvents.HUSK_DEATH;}
    @Override protected boolean shouldDespawnInPeaceful() {return false;}
    @Override protected boolean convertsInWater() {return false;}
    @Override protected boolean shouldDropLoot() {return false;}
    @Override protected int getBaseExperienceReward() {return 0;}
    @Override public boolean killedEntity(ServerLevel level,LivingEntity entity) {return true;}
    @Override public void tick() {
        if(isRemoved())return;
        if(!level().isClientSide() && !isRemnant()) {
            var server=(ServerLevel)level();
            if(server.getServer().overworld().getGameTime()>=expiresAt) {
                if(returnsErosion && ownerId!=null && isAlive())net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion.queueSummonReturn(server,ownerId,
                    Math.max(0,MobErosion.points(this)-INITIAL_EROSION));
                discard();return;
            }
            int remaining=emergingTicks();
            if(remaining>0) {
                setNoAi(true);setTarget(null);getNavigation().stop();setDeltaMovement(0,getDeltaMovement().y,0);
                if(remaining%4==0) {
                    var ground=level().getBlockState(blockPosition().below());
                    ((ServerLevel)level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,ground),getX(),getY()+.1,getZ(),8,.35,.1,.35,.08);
                }
                entityData.set(EMERGING,remaining-1);
                if(remaining==1)setNoAi(false);
            } else {
                var owner=owner();
                LivingEntity desired=owner==null?null:rebellious()?owner:owner.getLastHurtMob();
                if(desired==null && owner!=null && !rebellious())desired=getTarget();
                setTarget(acceptsTarget(desired)?desired:null);
                if(getTarget()==null && owner!=null && owner.isAlive() && owner.level()==level() && !rebellious()) {
                    if(distanceToSqr(owner)>9) {if(tickCount%10==0)getNavigation().moveTo(owner,1);}
                    else getNavigation().stop();
                } else if(getTarget()==null)getNavigation().stop();
            }
        }
        super.tick();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);tag.put("SkinProfile",entityData.get(PROFILE).copy());if(ownerId!=null)tag.putUUID("Summoner",ownerId);tag.putInt("Emerging",emergingTicks());tag.putLong("ExpiresAt",expiresAt);
        tag.putBoolean("ReturnsErosion",returnsErosion);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);entityData.set(PROFILE,tag.getCompound("SkinProfile").copy());ownerId=tag.hasUUID("Summoner")?tag.getUUID("Summoner"):null;
        returnsErosion=!tag.contains("ReturnsErosion") || tag.getBoolean("ReturnsErosion");
        entityData.set(EMERGING,Math.clamp(tag.getInt("Emerging"),0,EMERGE_TICKS));
        if(tag.contains("ExpiresAt",net.minecraft.nbt.Tag.TAG_LONG))expiresAt=Math.max(0,tag.getLong("ExpiresAt"));
    }
    public static List<Entity> summon(ServerPlayer owner,int count) {
        return summon(owner,count,null);
    }
    public static List<Entity> summon(ServerPlayer owner,int count,Vec3 position) {
        return summon(owner,count,position,true);
    }
    public static List<Entity> summon(ServerPlayer owner,int count,Vec3 position,boolean returnsErosion) {
        if(count<1 || count>5)throw Texts.error("srps.condensed_zombie.text_2");
        var center=position==null?owner.position():position;
        if(!net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityMovement.finite(center))throw Texts.error("srps.condensed_zombie.text_1");
        var level=owner.serverLevel();var result=new ArrayList<Entity>();
        if(!owner.isAlive() || owner.isSpectator())return result;
        for(int radius=position==null?2:0;radius<=5 && result.size()<count;radius++)for(int step=0;step<(radius==0?1:16) && result.size()<count;step++) {
            double angle=step*Math.PI/8+Math.toRadians(owner.getYRot());
            var column=BlockPos.containing(center.x+Math.cos(angle)*radius,center.y,center.z+Math.sin(angle)*radius);
            for(int dy=2;dy>=-3;dy--) {
                var feet=column.offset(0,dy,0);var ground=feet.below();
                if(!level.isInWorldBounds(feet.above()) || !level.hasChunkAt(feet) || !level.getWorldBorder().isWithinBounds(feet)
                    || !level.getBlockState(ground).isFaceSturdy(level,ground,Direction.UP))continue;
                var zombie=SrpsEntities.CONDENSED_ZOMBIE.get().create(level);
                if(zombie==null)return result;
                zombie.moveTo(feet.getX()+.5,feet.getY(),feet.getZ()+.5,owner.getYRot(),0);
                if(!level.noCollision(zombie) || level.containsAnyLiquid(zombie.getBoundingBox())
                    || result.stream().anyMatch(other -> other.getBoundingBox().intersects(zombie.getBoundingBox())))continue;
                zombie.ownerId=owner.getUUID();zombie.skinProfile(owner.getGameProfile());zombie.returnsErosion=returnsErosion;zombie.entityData.set(EMERGING,EMERGE_TICKS);zombie.setNoAi(true);
                MobErosion.replace(zombie,INITIAL_EROSION);zombie.setHealth(zombie.getMaxHealth());
                if(level.addFreshEntity(zombie)) {
                    level.playSound(null,zombie.blockPosition(),SoundEvents.WARDEN_EMERGE,zombie.getSoundSource(),.1F,1);
                    result.add(zombie);
                }
                break;
            }
        }
        return List.copyOf(result);
    }
}
