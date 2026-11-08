package net.luoshu.srps.neoforge.path.abundance;

import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsParticles;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BonemealableBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 丰饶以实际治疗触发额外恢复与队伍扩散，并在检测窗口内催化植物生长。
// @EventBusSubscriber(modid="srps")
public final class AbundanceExclusiveTalents {
    private static final Map<ServerPlayer,Long> NEXT_GROWTH=new WeakHashMap<>();
    private AbundanceExclusiveTalents() {}
    public static void healed(ServerPlayer player,float actual) {
        if(ExclusiveTalents.isSecondary() || !Float.isFinite(actual) || actual<=0)return;
        PathDetectorTalents.detected(player,PathType.ABUNDANCE);
        int heal=ExclusiveTalents.level(player,AffixType.ABUNDANCE_HEAL);
        if(heal>0 && player.getHealth()<player.getMaxHealth() && player.getRandom().nextFloat()<0.1f*heal)
            bonusHeal(player,heal);
        int spread=ExclusiveTalents.level(player,AffixType.HEAL_SPREAD);
        if(spread>0)spread(player,actual,spread);
    }
    public static boolean bonusHeal(ServerPlayer player,int rank) {
        if(player.getHealth()>=player.getMaxHealth() || !ExclusiveTalents.spend(player,3))return false;
        float before=player.getHealth();
        ExclusiveTalents.secondary(() -> player.heal((float)(rank+0.1*rank*player.getMaxHealth())));
        if(player.getHealth()<=before) {PathData.addImaginaryEnergy(player,3);return false;}
        particles(player);return true;
    }
    public static boolean teamTarget(ServerPlayer source,LivingEntity target) {
        if(target==source || !target.isAlive() || source.getTeam()==null)return false;
        if(target instanceof ServerPlayer player)return !player.isSpectator() && source.isAlliedTo(player);
        return target instanceof OwnableEntity pet && pet.getOwner() instanceof ServerPlayer owner && source.isAlliedTo(owner);
    }
    public static int spread(ServerPlayer player,float actual,int rank) {
        double radius=2*rank;
        var targets=player.serverLevel().getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(radius),
            target -> teamTarget(player,target) && target.distanceToSqr(player)<=radius*radius && target.getHealth()<target.getMaxHealth());
        if(targets.isEmpty() || !ExclusiveTalents.spend(player,2))return 0;
        int[] healed={0};
        ExclusiveTalents.secondary(() -> {
            for(var target:targets) {
                float before=target.getHealth();
                target.heal((float)(actual*0.1*rank*(1-0.5*target.distanceTo(player)/radius)));
                if(target.getHealth()>before) {healed[0]++;particles(target);}
            }
        });
        if(healed[0]==0)PathData.addImaginaryEnergy(player,2);
        return healed[0];
    }
    private static void particles(LivingEntity target) {
        if(target.level() instanceof net.minecraft.server.level.ServerLevel level)
            level.sendParticles(SrpsParticles.HEAL.get(),target.getX(),target.getY()+target.getBbHeight()*0.6,target.getZ(),8,
                target.getBbWidth()*0.4,target.getBbHeight()*0.3,target.getBbWidth()*0.4,0.025);
    }
    public static boolean legalGrowth(ServerPlayer player,BlockPos pos) {
        var level=player.serverLevel();
        if(!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)
            || !level.hasChunksAt(pos.offset(-32,-32,-32),pos.offset(32,32,32))
            || !level.mayInteract(player,pos) || !player.mayUseItemAt(pos,Direction.UP,new ItemStack(Items.BONE_MEAL)))return false;
        var state=level.getBlockState(pos);
        return state.getBlock() instanceof BonemealableBlock plant && plant.isValidBonemealTarget(level,pos,state);
    }
    public static boolean grow(ServerPlayer player,BlockPos pos) {
        var level=player.serverLevel();
        if(PathData.getImaginaryEnergy(player)<3 || level.captureBlockSnapshots || !legalGrowth(player,pos))return false;
        int start=level.capturedBlockSnapshots.size();
        List<BlockSnapshot> snapshots;
        level.captureBlockSnapshots=true;
        try {BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL),level,pos,player);}
        finally {
            level.captureBlockSnapshots=false;
            snapshots=new ArrayList<>(level.capturedBlockSnapshots.subList(start,level.capturedBlockSnapshots.size()));
            level.capturedBlockSnapshots.subList(start,level.capturedBlockSnapshots.size()).clear();
        }
        boolean changed=snapshots.stream().anyMatch(snapshot -> !snapshot.getState().equals(level.getBlockState(snapshot.getPos())));
        if(!changed)return false;
        boolean denied=snapshots.stream().anyMatch(snapshot -> !level.mayInteract(player,snapshot.getPos())
            || !level.getWorldBorder().isWithinBounds(snapshot.getPos()));
        if(!denied)denied=snapshots.size()==1?EventHooks.onBlockPlace(player,snapshots.getFirst(),Direction.UP)
            :EventHooks.onMultiBlockPlace(player,snapshots,Direction.UP);
        if(denied || !ExclusiveTalents.spend(player,3)) {
            level.restoringBlockSnapshots=true;
            try {for(int i=snapshots.size()-1;i>=0;i--)snapshots.get(i).restore(snapshots.get(i).getFlags()|2);}
            finally {level.restoringBlockSnapshots=false;}
            return false;
        }
        for(var snapshot:snapshots) {
            var state=level.getBlockState(snapshot.getPos());state.onPlace(level,snapshot.getPos(),snapshot.getState(),false);
            level.markAndNotifyBlock(snapshot.getPos(),level.getChunkAt(snapshot.getPos()),snapshot.getState(),state,snapshot.getFlags(),512);
        }
        level.levelEvent(1505,pos,15);return true;
    }
    public static void catalyze(ServerPlayer player,int rank) {
        int radius=2*rank;Set<BlockPos> chosen=new HashSet<>();int attempts=Math.min(160,rank*16);
        for(int attempt=0;attempt<attempts && chosen.size()<rank;attempt++) {
            if(PathData.getImaginaryEnergy(player)<3)break;
            var random=player.getRandom();
            int x=player.blockPosition().getX()+random.nextInt(2*radius+1)-radius;
            int z=player.blockPosition().getZ()+random.nextInt(2*radius+1)-radius;
            if(!player.serverLevel().hasChunk(x>>4,z>>4))continue;
            int y=attempt%2==0?player.serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,x,z)-1
                :player.blockPosition().getY()+random.nextInt(2*radius+1)-radius;
            BlockPos pos=new BlockPos(x,y,z);
            if(attempt%2==0 && !legalGrowth(player,pos))pos=pos.above();
            if(pos.distSqr(player.blockPosition())>radius*radius || chosen.contains(pos) || !legalGrowth(player,pos))continue;
            chosen.add(pos);if(random.nextFloat()<0.05f*rank)grow(player,pos);
        }
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        int rank=ExclusiveTalents.activeLevel(player,AffixType.GROWTH);
        if(rank<=0) {NEXT_GROWTH.remove(player);return;}
        long now=player.serverLevel().getGameTime(),next=NEXT_GROWTH.computeIfAbsent(player,p -> now+40);
        if(now<next)return;NEXT_GROWTH.put(player,now+40);catalyze(player,rank);
    }
}
