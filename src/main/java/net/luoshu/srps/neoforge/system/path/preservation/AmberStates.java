package net.luoshu.srps.neoforge.system.path.preservation;

import java.util.*;
import net.luoshu.srps.neoforge.entity.misc.AmberCrystalEntity;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="srps")
public final class AmberStates {
    private static final Map<ServerLevel,ArrayDeque<Dissolve>> WORK=new HashMap<>();
    private record Dissolve(UUID owner,BlockPos origin,ArrayDeque<BlockPos> queue,Set<BlockPos> seen,Set<UUID> batches) {
        boolean contains(BlockPos pos) {return pos.getX()>=origin.getX()-32 && pos.getX()<origin.getX()+32 && pos.getZ()>=origin.getZ()-32 && pos.getZ()<origin.getZ()+32;}
    }
    private AmberStates() {}
    private static boolean accessible(ServerPlayer player,BlockPos pos) {
        var level=player.serverLevel();return !player.isSpectator() && player.mayBuild() && level.isInWorldBounds(pos)
            && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player,pos);
    }
    private static List<TransfiguredBlockEntity> entities(ServerLevel level,BlockPos pos) {
        return level.getEntitiesOfClass(TransfiguredBlockEntity.class,new AABB(pos),entity -> entity.isAlive()
            && entity.getBlockState().is(SrpsBlocks.AMBER_CRYSTAL.get()) && entity.blockPosition().equals(pos));
    }
    private static boolean amber(ServerLevel level,BlockPos pos) {
        var state=level.getBlockState(pos);
        return state.is(SrpsBlocks.AMBER_CRYSTAL.get()) || state.is(SrpsBlocks.SETTLED_AMBER.get()) || !entities(level,pos).isEmpty() || !AmberCrystalEntity.at(level,pos).isEmpty();
    }
    public static boolean apply(ServerPlayer player,PathAbilityExecution.Frame input,boolean dissolve) {
        var positions=new LinkedHashSet<BlockPos>();
        if(input.block()!=null) {
            positions.addAll(input.block().positions());
            for(var entity:input.block().entities())if(entity.isAlive() && entity.level()==player.level())positions.add(entity.blockPosition());
        }
        boolean marked=false;
        for(var target:input.targets())if(target instanceof AmberCrystalEntity crystal && crystal.isAlive() && crystal.level()==player.level()) {
            for(var offset:crystal.offsets()) {
                var pos=crystal.blockPosition().offset(offset);
                if(dissolve)positions.add(pos);
                else if(AmberCrystals.valid(player,pos) && accessible(player,pos)) {crystal.retain();marked=true;break;}
            }
        }
        if(input.position()!=null)positions.add(BlockPos.containing(input.position().pos()));
        for(var entity:input.targets())if(entity instanceof TransfiguredBlockEntity && entity.isAlive() && entity.level()==player.level())positions.add(entity.blockPosition());
        positions.removeIf(pos -> !AmberCrystals.valid(player,pos) || !accessible(player,pos));
        if(positions.isEmpty())return marked;
        if(dissolve) {
            var job=new Dissolve(player.getUUID(),positions.getFirst(),new ArrayDeque<>(),new HashSet<>(),new HashSet<>());
            for(var pos:positions)for(var near:BlockPos.betweenClosed(pos.offset(-1,-1,-1),pos.offset(1,1,1))) {
                var candidate=near.immutable();
                if(job.contains(candidate) && job.seen().add(candidate) && accessible(player,candidate) && amber(player.serverLevel(),candidate)) {
                    for(var crystal:AmberCrystalEntity.at(player.level(),candidate))crystal.cancelGrowth();
                    job.queue().addLast(candidate);
                }
            }
            if(job.queue().isEmpty())return false;
            WORK.computeIfAbsent(player.serverLevel(),key -> new ArrayDeque<>()).add(job);
        } else {
            positions.removeIf(pos -> !amber(player.serverLevel(),pos));
            if(positions.isEmpty())return marked;
            for(var pos:positions) {
                if(player.level().getBlockState(pos).is(SrpsBlocks.SETTLED_AMBER.get()))SettledAmber.wake(player.serverLevel(),pos);
                if(player.level().getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal) {crystal.retained=true;crystal.setChanged();}
                for(var crystal:AmberCrystalEntity.at(player.level(),pos))crystal.retain();
                for(var entity:entities(player.serverLevel(),pos))if(entity.blockData!=null)entity.blockData.putBoolean("retained",true);
            }
        }
        return true;
    }
    private static void cancel(ServerLevel level,Dissolve job,CompoundTag algorithm) {
        if(algorithm.hasUUID("batch") && job.batches().add(algorithm.getUUID("batch")))AmberCrystalGrowth.cancel(level,algorithm.getUUID("batch"));
    }
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void tick(ServerTickEvent.Post event) {
        for(var entry:WORK.entrySet()) {
            var level=entry.getKey();var jobs=entry.getValue();int budget=128;
            while(budget-->0 && !jobs.isEmpty()) {
                var job=jobs.removeFirst();var player=level.getPlayerByUUID(job.owner());
                if(!(player instanceof ServerPlayer owner) || !owner.isAlive())continue;
                var pos=job.queue().removeFirst();
                if(accessible(owner,pos)) {
                    boolean removed=false;
                    if(level.getBlockState(pos).is(SrpsBlocks.SETTLED_AMBER.get())) {
                        var batch=SettledAmber.batch(level,pos);
                        if(batch!=null && job.batches().add(batch))AmberCrystalGrowth.cancel(level,batch);
                        removed=level.removeBlock(pos,false);
                    }
                    if(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal) {
                        var broken=new BlockEvent.BreakEvent(level,pos,crystal.getBlockState(),owner);
                        PathAbilityEffects.secondary(() -> NeoForge.EVENT_BUS.post(broken));
                        if(!broken.isCanceled() && level.getBlockEntity(pos)==crystal) {
                            cancel(level,job,crystal.algorithm);removed=level.removeBlock(pos,false);
                        }
                    }
                    for(var crystal:AmberCrystalEntity.at(level,pos)) {crystal.dissolve(pos);removed=true;}
                    for(var entity:entities(level,pos)) {
                        if(entity.blockData!=null)cancel(level,job,entity.blockData.getCompound("algorithm"));
                        entity.discard();removed=true;
                    }
                    if(removed)for(var near:BlockPos.betweenClosed(pos.offset(-1,-1,-1),pos.offset(1,1,1))) {
                        var next=near.immutable();if(job.contains(next) && job.seen().add(next))job.queue().addLast(next);
                    }
                }
                if(!job.queue().isEmpty())jobs.addLast(job);
            }
        }
        WORK.values().removeIf(ArrayDeque::isEmpty);
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {WORK.remove(event.getLevel());}
    @SubscribeEvent public static void stop(ServerStoppedEvent event) {WORK.clear();}
}
