package net.luoshu.srps.neoforge.path.propagation;

import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsInheritanceData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.gameplay.PathTasks;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.frog.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.*;

// 处理真实繁殖子代、卵孵化遗传与非玩家永久被动。
@EventBusSubscriber(modid="srps")
public final class PropagationExclusiveTalents {
    private static final Map<LivingEntity,Long> DAMAGE_CD=new WeakHashMap<>(),HEAL_CD=new WeakHashMap<>();
    private record Hatch(ServerLevel level,BlockPos pos,EggInheritanceStore.Brood brood) {}
    private static final ThreadLocal<Hatch> HATCH=new ThreadLocal<>();
    private static final ResourceLocation SPEED_ID=ResourceLocation.fromNamespaceAndPath("srps","inherited_speed");
    private PropagationExclusiveTalents() {}
    public static InheritedGenes genes(LivingEntity entity) {return entity.getData(SrpsInheritanceData.GENES);}
    public static void apply(LivingEntity entity,InheritedGenes value) {
        entity.setData(SrpsInheritanceData.GENES,value);refresh(entity);
    }
    private static void refresh(LivingEntity entity) {
        var speed=entity.getAttribute(Attributes.MOVEMENT_SPEED);if(speed==null)return;
        int tier=genes(entity).tier(AffixType.SPEED);double amount=tier<0?0:tier*.5;
        var previous=speed.getModifier(SPEED_ID);
        if(previous!=null && previous.amount()==amount)return;
        if(previous!=null)speed.removeModifier(SPEED_ID);
        if(amount>0)speed.addTransientModifier(new AttributeModifier(SPEED_ID,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    public static InheritedGenes choose(Mob first,Mob second,ServerPlayer player) {
        var pool=new EnumMap<AffixType,Integer>(AffixType.class);pool.putAll(genes(first).tiers());genes(second).tiers().forEach((a,t) -> pool.merge(a,t,Math::max));
        var inherited=new EnumMap<AffixType,Integer>(pool);
        int cap=Math.min(3,Math.max(genes(first).tiers().size(),genes(second).tiers().size()));
        int level=player==null?0:ExclusiveTalents.level(player,AffixType.INHERITANCE);
        if(level>0) {
            PathDetectorTalents.detected(player,PathType.PROPAGATION);cap=Math.max(cap,level);
            for(var a:InheritedGenes.POOL) {
                int tier=-1;for(var path:PathDetectorTalents.SUPPORTED_PATHS)tier=Math.max(tier,PathDetectorTalents.activeTier(player,path,a));
                if(tier>=0 && tier>pool.getOrDefault(a,-1))pool.put(a,tier);
            }
        }
        var keys=new ArrayList<>(pool.keySet());
        for(int i=keys.size()-1;i>0;i--)Collections.swap(keys,i,first.getRandom().nextInt(i+1));
        var selected=new EnumMap<AffixType,Integer>(AffixType.class);
        for(int i=0;i<Math.min(cap,keys.size());i++) {
            var affix=keys.get(i);int tier=pool.get(affix),parent=inherited.getOrDefault(affix,-1);
            if(tier>parent && (player==null || !ExclusiveTalents.spend(player,2)))tier=parent;
            if(tier>=0)selected.put(affix,tier);
        }
        return new InheritedGenes(selected);
    }
    private static boolean extra(ServerPlayer player) {
        int level=player==null?0:ExclusiveTalents.level(player,AffixType.TWINS);
        return level>0 && player.getRandom().nextFloat()<level*.1f && ExclusiveTalents.spend(player,5);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void born(BabyEntitySpawnEvent event) {
        PathTasks.later(() -> {
            if(event.isCanceled() || event.getChild()==null || !event.getChild().isAddedToLevel() || !(event.getChild().level() instanceof ServerLevel level))return;
            ServerPlayer player=event.getCausedByPlayer() instanceof ServerPlayer p?p:null;
            var selected=choose(event.getParentA(),event.getParentB(),player);apply(event.getChild(),selected);
            if(!(event.getParentA() instanceof Animal first) || !(event.getParentB() instanceof Animal second) || !extra(player))return;
            var twin=first.getBreedOffspring(level,second);if(twin==null)return;
            twin.setBaby(true);twin.moveTo(event.getChild().position());apply(twin,selected);level.addFreshEntity(twin);
        });
    }
    public static void pregnant(Animal first,Animal second,ServerPlayer player) {
        first.setData(SrpsInheritanceData.BROOD,choose(first,second,player));first.setData(SrpsInheritanceData.EXTRA_EGG,extra(player));
    }
    public static void placed(ServerLevel level,net.minecraft.core.Holder<GameEvent> event,Vec3 location,GameEvent.Context context) {
        if(!event.is(GameEvent.BLOCK_PLACE.key()) || !(context.sourceEntity() instanceof Animal parent))return;
        var pos=BlockPos.containing(location);var state=level.getBlockState(pos);
        if(!state.is(Blocks.FROGSPAWN) && !state.is(Blocks.TURTLE_EGG))return;
        EggInheritanceStore.get(level).put(pos,parent.getData(SrpsInheritanceData.BROOD),parent.getData(SrpsInheritanceData.EXTRA_EGG));
        parent.removeData(SrpsInheritanceData.BROOD);parent.removeData(SrpsInheritanceData.EXTRA_EGG);
    }
    public static void beginHatch(ServerLevel level,BlockPos pos) {HATCH.set(new Hatch(level,pos.immutable(),EggInheritanceStore.get(level).get(pos)));}
    public static void endHatch(ServerLevel level,BlockPos pos) {
        HATCH.remove();var state=level.getBlockState(pos);
        if(!state.is(Blocks.FROGSPAWN) && !state.is(Blocks.TURTLE_EGG))EggInheritanceStore.get(level).remove(pos);
    }
    public static boolean hatch(ServerLevel level,BlockPos pos,Entity child) {
        var store=EggInheritanceStore.get(level);var brood=store.get(pos);
        var context=HATCH.get();if(brood==null && context!=null && context.level()==level && context.pos().equals(pos))brood=context.brood();
        if(brood!=null && child instanceof LivingEntity living)apply(living,brood.genes());
        boolean added=level.addFreshEntity(child);
        if(added && brood!=null && brood.extra()) {
            store.put(pos,brood.genes(),false);
            var twin=child.getType().create(level);
            if(twin instanceof LivingEntity living) {
                if(twin instanceof AgeableMob baby)baby.setBaby(true);
                if(twin instanceof Turtle turtle)turtle.setHomePos(pos);
                twin.moveTo(child.position());apply(living,brood.genes());level.addFreshEntity(twin);
            }
        }
        return added;
    }
    @SubscribeEvent public static void joined(EntityJoinLevelEvent event) {
        if(!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity entity && !(entity instanceof net.minecraft.world.entity.player.Player))refresh(entity);
    }
    @SubscribeEvent public static void converted(LivingConversionEvent.Post event) {apply(event.getOutcome(),genes(event.getEntity()));}
    @SubscribeEvent(priority=EventPriority.LOW) public static void damage(LivingIncomingDamageEvent event) {
        if(ExclusiveTalents.isSecondary())return;
        if(event.getSource().getEntity() instanceof LivingEntity attacker && !(attacker instanceof net.minecraft.world.entity.player.Player)) {
            int tier=genes(attacker).tier(AffixType.DAMAGE);long now=attacker.level().getGameTime();
            if(tier>=0 && now>=DAMAGE_CD.getOrDefault(attacker,Long.MIN_VALUE)) {event.setAmount((float)(event.getAmount()*AffixType.DAMAGE.value(tier)));DAMAGE_CD.put(attacker,now+20);}
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void defense(LivingDamageEvent.Pre event) {
        if(event.getEntity() instanceof net.minecraft.world.entity.player.Player)return;
        int tier=genes(event.getEntity()).tier(AffixType.DEFENSE);
        if(tier>=0)event.setNewDamage((float)(event.getNewDamage()/AffixType.DEFENSE.value(tier)));
    }
    @SubscribeEvent(priority=EventPriority.LOW) public static void heal(LivingHealEvent event) {
        var entity=event.getEntity();if(entity instanceof net.minecraft.world.entity.player.Player || ExclusiveTalents.isSecondary() || event.getAmount()<=0)return;
        int tier=genes(entity).tier(AffixType.HEALING);long now=entity.level().getGameTime();
        if(tier>=0 && now>=HEAL_CD.getOrDefault(entity,Long.MIN_VALUE)) {event.setAmount((float)(event.getAmount()*AffixType.HEALING.value(tier)));HEAL_CD.put(entity,now+20);}
    }
}
