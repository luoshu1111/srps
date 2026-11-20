package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

final class SelectedTerrain {
    private SelectedTerrain() {}

    static void capture(ServerPlayer player,BlockPos pos,Map<BlockPos,Block> selection,Set<BlockPos> captured) {
        var level=player.serverLevel();
        if(!TransfiguredBlocks.accessible(player,pos))return;
        var state=level.getBlockState(pos);
        if(!TransfiguredBlocks.legal(state,level,pos) || state.is(SrpsBlocks.SETTLED_AMBER.get()))return;
        var partner=TransfiguredBlocks.partner(state,pos);
        if(partner!=null) {
            if(!TransfiguredBlocks.accessible(player,partner) || !level.getBlockState(partner).is(state.getBlock())
                || !pos.equals(TransfiguredBlocks.partner(level.getBlockState(partner),partner)))return;
            selection.put(partner,state.getBlock());captured.add(partner);
        }
        selection.put(pos,state.getBlock());captured.add(pos);
    }

    private record Cell(BlockState state,CompoundTag data) {
        static Cell read(ServerLevel level,BlockPos pos) {
            var entity=level.getBlockEntity(pos);
            return new Cell(level.getBlockState(pos),entity==null?null:entity.saveWithoutMetadata(level.registryAccess()));
        }
        boolean write(ServerLevel level,BlockPos pos) {
            int flags=Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
            if(!level.getBlockState(pos).equals(state)) {
                level.removeBlockEntity(pos);
                if(!level.setBlock(pos,state,flags))return false;
            }
            if(data!=null) {
                var entity=level.getBlockEntity(pos);
                if(entity==null && state.getBlock() instanceof EntityBlock provider) {
                    entity=provider.newBlockEntity(pos,state);
                    if(entity!=null)level.setBlockEntity(entity);
                }
                if(entity==null)return false;
                entity.loadWithComponents(data,level.registryAccess());entity.setChanged();
                if(entity instanceof AmberCrystalBlockEntity crystal)AmberCrystals.register(level,crystal);
            }
            return true;
        }
    }

    static boolean move(ServerPlayer player,Map<BlockPos,Block> selection,BlockPos offset) {
        var level=player.serverLevel();
        var sources=new LinkedHashSet<BlockPos>();
        for(var entry:selection.entrySet()) {
            var pos=entry.getKey();
            if(!TransfiguredBlocks.accessible(player,pos))return false;
            if(level.getBlockState(pos).is(entry.getValue()))sources.add(pos);
        }
        if(offset.equals(BlockPos.ZERO) || sources.isEmpty()) {
            selection.keySet().retainAll(sources);
            return true;
        }
        var before=new LinkedHashMap<BlockPos,Cell>();
        var after=new LinkedHashMap<BlockPos,Cell>();
        for(var pos:sources) {
            var dest=pos.offset(offset);
            if(!TransfiguredBlocks.accessible(player,dest))return false;
            var cell=Cell.read(level,pos);
            var partner=TransfiguredBlocks.partner(cell.state,pos);
            if(!TransfiguredBlocks.legal(cell.state,level,pos) || cell.state.hasBlockEntity() && cell.data==null
                || partner!=null && !sources.contains(partner))return false;
            var target=level.getBlockState(dest);
            if(!sources.contains(dest) && !target.isAir() && !target.liquid())return false;
            before.put(pos,cell);
            before.computeIfAbsent(dest,key -> Cell.read(level,key));
            after.put(pos,new Cell(cell.state.getFluidState().createLegacyBlock(),null));
        }
        for(var pos:sources) {
            var cell=before.get(pos);
            var dest=pos.offset(offset);
            if(!permitted(player,pos,dest,cell.state))return false;
            after.put(dest,cell);
        }
        for(var entry:before.entrySet()) {
            if(!TransfiguredBlocks.accessible(player,entry.getKey()) || !entry.getValue().equals(Cell.read(level,entry.getKey())))return false;
        }
        boolean success=true;
        for(var entry:after.entrySet())if(!entry.getValue().write(level,entry.getKey())) {success=false;break;}
        if(success)for(var pos:sources) {
            var dest=pos.offset(offset);
            if(!before.get(pos).state.canSurvive(level,dest)) {success=false;break;}
        }
        if(!success)before.forEach((pos,cell) -> cell.write(level,pos));
        for(var pos:after.keySet()) {
            var state=level.getBlockState(pos);
            level.sendBlockUpdated(pos,before.get(pos).state,state,Block.UPDATE_ALL);
            level.blockUpdated(pos,state.getBlock());
            state.updateNeighbourShapes(level,pos,Block.UPDATE_ALL);
        }
        if(success) {
            selection.clear();
            for(var pos:sources)selection.put(pos.offset(offset),before.get(pos).state.getBlock());
        }
        return success;
    }

    private static boolean permitted(ServerPlayer player,BlockPos source,BlockPos dest,BlockState state) {
        var level=player.serverLevel();
        var breaking=new BlockEvent.BreakEvent(level,source,state,player);
        PathAbilityEffects.secondary(() -> NeoForge.EVENT_BUS.post(breaking));
        if(breaking.isCanceled())return false;
        var placing=new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(),level,dest),level.getBlockState(dest.below()),player) {
            @Override public BlockState getPlacedBlock() {return state;}
            @Override public BlockState getState() {return state;}
        };
        PathAbilityEffects.secondary(() -> NeoForge.EVENT_BUS.post(placing));
        return !placing.isCanceled();
    }
}
