package net.luoshu.srps.neoforge.path.voracity;

import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsDevourData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 空主手持续右键吞食实体、方块或副手物品，服务端独立验证全过程。
// @EventBusSubscriber(modid="srps")
public final class VoracityExclusiveTalents {
    private static final Map<ServerPlayer,Long> HELD=new WeakHashMap<>(),LAST_PACKET=new WeakHashMap<>();
    private static final Set<ServerPlayer> INTERRUPTED=Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<ServerPlayer,Meal> MEALS=new WeakHashMap<>();
    private static final TagKey<Item> INGOTS=TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath("c","ingots"));
    private record Target(AffixType type,LivingEntity entity,BlockPos pos,BlockState block,ItemStack item,int ticks,int level) {}
    private static final class Meal {
        final ServerLevel world;final Target target;int elapsed;float progress;
        Meal(ServerLevel world,Target target) {this.world=world;this.target=target;}
    }
    private VoracityExclusiveTalents() {}
    public static double entityRange(int level) {return 1+4*(level-1)/9.0;}
    public static int entityTicks(int level) {return (int)Math.round((6-5*(level-1)/9.0)*20);}
    public static double cost(AffixType type,int level) {return type==AffixType.DEVOUR_ENTITY?level:2;}
    public static boolean available(Player player) {
        return player.isAlive() && !player.isSpectator() && player.getMainHandItem().isEmpty()
            && net.luoshu.srps.neoforge.path.general.progression.PathGrowth.isActive(PathData.get(player),PathType.VORACITY)
            && PathData.getLevel(player,PathType.VORACITY)>=40;
    }
    public static void hold(ServerPlayer player,boolean held) {
        long now=player.serverLevel().getGameTime();
        if(!held) {HELD.remove(player);LAST_PACKET.remove(player);INTERRUPTED.remove(player);stop(player);return;}
        if(INTERRUPTED.contains(player))return;
        if(!available(player)) {stop(player);return;}
        long last=LAST_PACKET.getOrDefault(player,Long.MIN_VALUE);
        if(last!=Long.MIN_VALUE && now-last<2)return;
        LAST_PACKET.put(player,now);HELD.put(player,now);
    }
    public static void stop(ServerPlayer player) {
        MEALS.remove(player);if(player.getData(SrpsDevourData.ACTIVITY)!=0)player.setData(SrpsDevourData.ACTIVITY,0);
    }
    public static boolean hasContainer(ItemStack stack) {
        if(stack.has(DataComponents.CONTAINER) || stack.has(DataComponents.BUNDLE_CONTENTS) || stack.has(DataComponents.CONTAINER_LOOT)
            || stack.has(DataComponents.BLOCK_ENTITY_DATA) || stack.getCapability(Capabilities.ItemHandler.ITEM)!=null)return true;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return id.contains("backpack") || id.contains("bundle") || id.contains("shulker_box") || id.contains("satchel")
            || stack.getItem() instanceof BlockItem block && block.getBlock().defaultBlockState().hasBlockEntity();
    }
    public static boolean edible(ItemStack stack,Player player) {
        return !stack.isEmpty() && !hasContainer(stack) && (stack.getFoodProperties(player)!=null || stack.is(INGOTS)
            || stack.getItem() instanceof ArmorItem || stack.getItem() instanceof BlockItem || weapon(stack));
    }
    private static boolean weapon(ItemStack stack) {
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.getItem() instanceof ProjectileWeaponItem
            || stack.getItem() instanceof TridentItem || stack.getItem() instanceof MaceItem;
    }
    public static boolean blockAllowed(ServerPlayer player,BlockPos pos,BlockState state) {
        return !state.isAir() && state.getDestroySpeed(player.level(),pos)>=0 && !state.hasBlockEntity()
            && player.gameMode.getGameModeForPlayer()!=GameType.ADVENTURE && player.gameMode.getGameModeForPlayer()!=GameType.SPECTATOR
            && player.level().mayInteract(player,pos) && player.getServer()!=null && !player.getServer().isUnderSpawnProtection(player.serverLevel(),pos,player);
    }
    private static Target target(ServerPlayer player) {
        int items=ExclusiveTalents.level(player,AffixType.DEVOUR_ITEM);
        var offhand=player.getOffhandItem();
        if(items>0 && !offhand.isEmpty()) {
            if(!edible(offhand,player))return null;
            int ticks=offhand.getFoodProperties(player)==null?100:offhand.getUseDuration(player);
            return new Target(AffixType.DEVOUR_ITEM,null,null,null,offhand.copy(),Math.max(1,ticks),items);
        }
        int entities=ExclusiveTalents.level(player,AffixType.DEVOUR_ENTITY);
        if(entities>0) {
            double range=entityRange(entities);Vec3 start=player.getEyePosition(),end=start.add(player.getLookAngle().scale(range));
            var block=player.level().clip(new net.minecraft.world.level.ClipContext(start,end,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,player));
            double distance=block.getType()==HitResult.Type.MISS?range*range:start.distanceToSqr(block.getLocation());
            var hit=ProjectileUtil.getEntityHitResult(player,start,end,player.getBoundingBox().expandTowards(player.getLookAngle().scale(range)).inflate(1),
                e -> e instanceof LivingEntity && e!=player && e.isAlive() && !e.isSpectator() && e.isPickable(),distance);
            if(hit!=null && hit.getEntity() instanceof LivingEntity victim && (!(victim instanceof Player other) || player.canHarmPlayer(other)))
                return new Target(AffixType.DEVOUR_ENTITY,victim,null,null,ItemStack.EMPTY,entityTicks(entities),entities);
        }
        int blocks=ExclusiveTalents.level(player,AffixType.DEVOUR_BLOCK);
        if(blocks>0 && player.pick(5,0,false) instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK) {
            var pos=hit.getBlockPos();var state=player.level().getBlockState(pos);
            if(state.getDestroySpeed(player.level(),pos)<0) {player.displayClientMessage(Component.literal("有些东西，永远不要吃~"),true);return null;}
            if(blockAllowed(player,pos,state))return new Target(AffixType.DEVOUR_BLOCK,null,pos.immutable(),state,ItemStack.EMPTY,1,blocks);
        }
        return null;
    }
    private static boolean same(Target a,Target b) {
        return b!=null && a.type()==b.type() && a.level()==b.level() && a.entity()==b.entity() && Objects.equals(a.pos(),b.pos())
            && Objects.equals(a.block(),b.block()) && ItemStack.isSameItemSameComponents(a.item(),b.item()) && a.item().getCount()==b.item().getCount();
    }
    public static float progress(ServerPlayer player) {var meal=MEALS.get(player);return meal==null?0:meal.progress;}
    @SubscribeEvent public static void damaged(LivingDamageEvent.Post event) {
        if(event.getNewDamage()>0 && event.getEntity() instanceof ServerPlayer player && (MEALS.containsKey(player) || HELD.containsKey(player))) {HELD.remove(player);INTERRUPTED.add(player);stop(player);}
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        long now=player.serverLevel().getGameTime();
        if(!available(player) || now-HELD.getOrDefault(player,now-100)>12) {stop(player);return;}
        var target=target(player);var meal=MEALS.get(player);
        if(meal!=null && meal.world!=player.serverLevel()) {HELD.remove(player);INTERRUPTED.add(player);stop(player);return;}
        if(target==null || PathData.getImaginaryEnergy(player)<cost(target.type(),target.level())) {stop(player);return;}
        if(meal==null || meal.world!=player.serverLevel() || !same(meal.target,target)) {stop(player);meal=new Meal(player.serverLevel(),target);MEALS.put(player,meal);}
        meal.elapsed++;
        if(target.type()==AffixType.DEVOUR_BLOCK) {
            float hardness=target.block().getDestroySpeed(player.level(),target.pos());
            meal.progress+=hardness==0?1:blockSpeed(target.level())/hardness/(target.block().requiresCorrectToolForDrops()?100f:30f);
        } else meal.progress=meal.elapsed/(float)target.ticks();
        int encoded=(target.type().ordinal()+1)*1001+(int)(Math.clamp(meal.progress,0,1)*1000);
        if(now%2==0 || meal.progress>=1)player.setData(SrpsDevourData.ACTIVITY,encoded);
        if(meal.elapsed%8==0) {
            player.serverLevel().playSound(null,player.blockPosition(),SoundEvents.GENERIC_EAT,SoundSource.PLAYERS,.5f,1);
            player.swing(InteractionHand.MAIN_HAND,true);
            var bite=target.item().isEmpty()?new ItemStack(Items.COOKED_BEEF):target.item();
            var mouth=player.getEyePosition().add(player.getLookAngle().scale(.3));
            player.serverLevel().sendParticles(new net.minecraft.core.particles.ItemParticleOption(net.minecraft.core.particles.ParticleTypes.ITEM,bite),mouth.x,mouth.y-.2,mouth.z,3,.08,.08,.08,.01);
        }
        if(meal.progress>=1) {finish(player,target);stop(player);}
    }
    private static void finish(ServerPlayer player,Target target) {
        if(!same(target,target(player)))return;
        double cost=cost(target.type(),target.level());if(PathData.getImaginaryEnergy(player)<cost)return;
        if(target.type()==AffixType.DEVOUR_ENTITY) {
            var victim=target.entity();if(!net.neoforged.neoforge.common.CommonHooks.onPlayerAttackTarget(player,victim))return;float before=victim.getHealth();
            ExclusiveTalents.secondary(() -> victim.hurt(player.damageSources().playerAttack(player),2*target.level()));
            float lost=Math.clamp(before-victim.getHealth(),0,2*target.level());
            if(lost<=0)return;
            if(!ExclusiveTalents.spend(player,cost))return;
            ExclusiveTalents.secondary(() -> player.heal(lost));
        } else if(target.type()==AffixType.DEVOUR_BLOCK) {
            if(!blockAllowed(player,target.pos(),target.block()))return;
            var event=new BlockEvent.BreakEvent(player.level(),target.pos(),target.block(),player);
            if(NeoForge.EVENT_BUS.post(event).isCanceled())return;
            if(!player.serverLevel().removeBlock(target.pos(),false))return;
            ExclusiveTalents.spend(player,cost);shield(player,target.level());
        } else {
            var stack=player.getOffhandItem();if(!edible(stack,player) || !ExclusiveTalents.spend(player,cost))return;
            if(stack.getFoodProperties(player)!=null) {
                var original=stack.copy();
                var result=stack.finishUsingItem(player.level(),player);
                if(player.hasInfiniteMaterials() && result==stack)stack.shrink(1);
                result=net.neoforged.neoforge.event.EventHooks.onItemUseFinish(player,original,0,result);
                player.setItemInHand(InteractionHand.OFF_HAND,result);
                reward(player,target.level(),player.getRandom().nextInt(4));
            } else {
                int kind=weapon(stack)?0:stack.getItem() instanceof ArmorItem?1:stack.is(INGOTS)?2:3;
                stack.shrink(1);reward(player,target.level(),kind);
            }
        }
        PathDetectorTalents.detected(player,PathType.VORACITY);
        player.serverLevel().playSound(null,player.blockPosition(),SoundEvents.PLAYER_BURP,SoundSource.PLAYERS,.5f,1);
    }
    public static float blockSpeed(int level) {return 1+4*(Math.clamp(level,1,10)-1)/9f;}
    public static void shield(LivingEntity player,float amount) {
        float cap=player.getMaxHealth()*.2f;
        var maximum=player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_ABSORPTION);
        if(maximum==null)return;
        var id=ResourceLocation.fromNamespaceAndPath("srps","devour_shield_capacity");
        maximum.removeModifier(id);
        double extra=Math.max(0,cap-maximum.getValue());
        if(extra>0)maximum.addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id,extra,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        player.setAbsorptionAmount(Math.min(cap,player.getAbsorptionAmount()+amount));
    }
    private static void reward(ServerPlayer player,int level,int kind) {
        if(kind==0)effect(player,MobEffects.DAMAGE_BOOST,level);
        else if(kind==1)effect(player,MobEffects.DAMAGE_RESISTANCE,level);
        else if(kind==2)ExclusiveTalents.secondary(() -> player.heal(player.getMaxHealth()*(.1f+player.getRandom().nextFloat()*.2f)));
        else shield(player,level);
    }
    private static void effect(ServerPlayer player,Holder<MobEffect> effect,int level) {
        var previous=player.getEffect(effect);if(previous!=null && previous.getAmplifier()>level-1)return;
        player.addEffect(new MobEffectInstance(effect,20*20*level,level-1));
    }
}
