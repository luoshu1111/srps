package net.luoshu.srps.neoforge.path.propagation;

import java.util.Map;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.mixin.TurtleBreedingAccess;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathTasks;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 繁育以玩家生命换取非玩家子代，并识别玩家促成的普通繁殖。
// @EventBusSubscriber(modid="srps")
public final class PropagationTalents {
    private static final Map<ServerPlayer,Integer> BRED_COUNTS=new WeakHashMap<>();
    private PropagationTalents() {}
    public static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && PathData.getLevel(player,PathType.PROPAGATION)>=10
            && PathGrowth.isActive(PathData.get(player),PathType.PROPAGATION);
    }
    @SubscribeEvent public static void interact(PlayerInteractEvent.EntityInteract event) {
        if(!(event.getEntity() instanceof ServerPlayer player) || !eligible(player) || event.getHand()!=InteractionHand.MAIN_HAND
            || !player.getMainHandItem().isEmpty() || !(event.getTarget() instanceof Animal animal))return;
        event.setCanceled(true);
        event.setCancellationResult(breed(player,animal)?InteractionResult.SUCCESS:InteractionResult.FAIL);
    }
    public static boolean breed(ServerPlayer player,Animal animal) {
        if(!eligible(player) || !animal.isAlive() || animal.level()!=player.level())return false;
        if(animal.getAge()!=0) {warn(player,"目标须成年且不在繁殖冷却中");return false;}
        float cost=animal.getMaxHealth()*.5f;
        if(!Float.isFinite(cost) || cost<=0 || player.getHealth()<=cost) {warn(player,"生命不足，繁殖后必须仍然存活");return false;}
        if(animal instanceof Frog frog) {
            if(frog.getBrain().hasMemoryValue(MemoryModuleType.IS_PREGNANT)) {warn(player,"目标已怀孕，须先完成产卵");return false;}
            frog.setInLove(player);frog.spawnChildFromBreeding(player.serverLevel(),frog);
            if(!frog.getBrain().hasMemoryValue(MemoryModuleType.IS_PREGNANT))return false;
            player.setHealth(player.getHealth()-cost);PropagationRewards.born(player);detected(player);return true;
        }
        if(animal instanceof Turtle turtle) {
            if(turtle.hasEgg()) {warn(player,"目标已有蛋，须先完成产卵");return false;}
            turtle.setInLove(player);PropagationExclusiveTalents.pregnant(turtle,turtle,player);((TurtleBreedingAccess)turtle).srps$setHasEgg(true);
            turtle.finalizeSpawnChildFromBreeding(player.serverLevel(),turtle,null);
            player.setHealth(player.getHealth()-cost);PropagationRewards.born(player);detected(player);return true;
        }
        var child=animal.getBreedOffspring(player.serverLevel(),animal);
        if(child==null) {warn(player,"此生物暂不支持直接生成繁殖子代");return false;}
        animal.setInLove(player);
        var birth=new BabyEntitySpawnEvent(animal,animal,child);
        if(NeoForge.EVENT_BUS.post(birth).isCanceled() || birth.getChild()==null) {animal.resetLove();return false;}
        if(player.getHealth()<=cost) {animal.resetLove();warn(player,"生命不足，繁殖后必须仍然存活");return false;}
        child=birth.getChild();
        child.setBaby(true);child.moveTo(animal.getX(),animal.getY(),animal.getZ(),0,0);
        if(!player.serverLevel().addFreshEntity(child)) {animal.resetLove();return false;}
        player.setHealth(player.getHealth()-cost);
        animal.finalizeSpawnChildFromBreeding(player.serverLevel(),animal,child);
        return true;
    }
    private static void warn(ServerPlayer player,String message) {player.displayClientMessage(Component.literal(message),true);}
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void born(BabyEntitySpawnEvent event) {
        if(!(event.getCausedByPlayer() instanceof ServerPlayer player))return;
        PathTasks.later(() -> {
            if(!event.isCanceled() && event.getChild()!=null && event.getChild().isAddedToLevel())
                detected(player);
        });
    }
    private static void detected(ServerPlayer player) {
        BRED_COUNTS.put(player,player.getStats().getValue(Stats.CUSTOM.get(Stats.ANIMALS_BRED)));
        PathDetectorTalents.detected(player,PathType.PROPAGATION);
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        int count=player.getStats().getValue(Stats.CUSTOM.get(Stats.ANIMALS_BRED));
        Integer previous=BRED_COUNTS.put(player,count);
        if(previous!=null && count>previous)detected(player);
    }
}

