package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

final class SelectedTerrain {
    private static final int LANDING_RADIUS=8;
    private static final List<BlockPos> LANDINGS=BlockPos.withinManhattanStream(BlockPos.ZERO,LANDING_RADIUS,LANDING_RADIUS,LANDING_RADIUS)
        .takeWhile(pos -> pos.distManhattan(BlockPos.ZERO)<=LANDING_RADIUS).map(BlockPos::immutable)
        .sorted(Comparator.comparingInt((BlockPos pos) -> pos.distManhattan(BlockPos.ZERO)).thenComparingInt(pos -> -pos.getY()))
        .toList();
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
            var state=level.getBlockState(pos);
            var entity=state.hasBlockEntity()?level.getBlockEntity(pos):null;
            return new Cell(state,entity==null?null:entity.saveWithoutMetadata(level.registryAccess()));
        }
        boolean write(ServerLevel level,BlockPos pos) {
            int flags=Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
            var old=level.getBlockState(pos);
            if(old!=state) {
                if(old.hasBlockEntity())level.removeBlockEntity(pos);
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

    record Move(int count,BlockPos offset,Component failure) {
        static Move failed(String key,Object... args) {return new Move(0,BlockPos.ZERO,Texts.component(key,args));}
    }

    static Move move(ServerPlayer player,Map<BlockPos,Block> selection,Set<BlockPos> mobile,BlockPos requested,boolean allowNearby) {
        var level=player.serverLevel();
        var sources=new LinkedHashSet<BlockPos>();
        for(var entry:selection.entrySet()) {
            var pos=entry.getKey();
            if(!TransfiguredBlocks.accessible(player,pos))return Move.failed("srps.node.box_select.unavailable");
            if(level.getBlockState(pos).is(entry.getValue()))sources.add(pos);
        }
        if(requested.equals(BlockPos.ZERO) || sources.isEmpty() && mobile.isEmpty()) {
            selection.keySet().retainAll(sources);
            return new Move(sources.size(),requested,null);
        }
        var footprint=new LinkedHashSet<>(sources);
        footprint.addAll(mobile);
        for(var pos:footprint)if(!TransfiguredBlocks.accessible(player,pos.offset(requested)))return Move.failed("srps.node.box_select.unavailable");
        var landing=findLanding(player,sources,footprint,requested,allowNearby);
        if(landing.failure()!=null)return landing;
        var offset=landing.offset();
        var before=new LinkedHashMap<BlockPos,Cell>();
        var after=new LinkedHashMap<BlockPos,Cell>();
        for(var pos:sources) {
            var dest=pos.offset(offset);
            if(!TransfiguredBlocks.accessible(player,dest))return Move.failed("srps.node.box_select.unavailable");
            var cell=Cell.read(level,pos);
            var partner=TransfiguredBlocks.partner(cell.state,pos);
            if(!TransfiguredBlocks.legal(cell.state,level,pos) || cell.state.hasBlockEntity() && cell.data==null
                || partner!=null && !sources.contains(partner))return Move.failed("srps.node.box_select.incomplete",cell.state.getBlock().getName());
            var target=level.getBlockState(dest);
            if(!sources.contains(dest) && !target.isAir() && !target.liquid())return Move.failed("srps.node.box_select.occupied",target.getBlock().getName());
            before.put(pos,cell);
            before.computeIfAbsent(dest,key -> Cell.read(level,key));
            after.put(pos,new Cell(cell.state.getFluidState().createLegacyBlock(),null));
        }
        for(var pos:sources) {
            var cell=before.get(pos);
            var dest=pos.offset(offset);
            if(!permitted(player,pos,dest,cell.state))return Move.failed("srps.node.box_select.denied");
            after.put(dest,cell);
        }
        for(var entry:before.entrySet()) {
            if(!TransfiguredBlocks.accessible(player,entry.getKey()) || !entry.getValue().equals(Cell.read(level,entry.getKey())))return Move.failed("srps.node.box_select.changed");
        }
        Component failure=null;
        for(var entry:after.entrySet())if(!entry.getValue().write(level,entry.getKey())) {
            failure=Texts.component("srps.node.box_select.changed");break;
        }
        if(failure!=null)before.forEach((pos,cell) -> cell.write(level,pos));
        else for(var source:sources) {
            var dest=source.offset(offset);
            var state=level.getBlockState(dest);
            Block.updateOrDestroy(state,Block.updateFromNeighbourShapes(state,level,dest),level,dest,Block.UPDATE_ALL);
        }
        for(var pos:after.keySet()) {
            var state=level.getBlockState(pos);
            level.sendBlockUpdated(pos,before.get(pos).state,state,Block.UPDATE_ALL);
            level.blockUpdated(pos,state.getBlock());
            state.updateNeighbourShapes(level,pos,Block.UPDATE_ALL);
        }
        if(failure==null) {
            selection.clear();
            for(var source:sources) {
                var dest=source.offset(offset);
                var block=before.get(source).state.getBlock();
                if(level.getBlockState(dest).is(block))selection.put(dest,block);
            }
        }
        return new Move(failure==null?sources.size():0,offset,failure);
    }

    private static Move findLanding(ServerPlayer player,Set<BlockPos> sources,Set<BlockPos> footprint,BlockPos requested,boolean allowNearby) {
        var level=player.serverLevel();
        List<LivingEntity> nearby=null;
        if(footprint.size()>=32) {
            AABB bounds=new AABB(footprint.iterator().next());
            for(var pos:footprint)bounds=bounds.minmax(new AABB(pos));
            if(Math.max(bounds.getXsize(),Math.max(bounds.getYsize(),bounds.getZsize()))<=64)
                nearby=level.getEntitiesOfClass(LivingEntity.class,bounds.move(requested).inflate(allowNearby?LANDING_RADIUS:0),
                    entity -> entity.isAlive() && !entity.isSpectator());
        }
        Move blocked=null;
        for(var correction:allowNearby?LANDINGS:List.of(BlockPos.ZERO)) {
            var offset=requested.offset(correction);
            if(offset.equals(BlockPos.ZERO))continue;
            boolean fits=true;
            for(var pos:footprint) {
                var dest=pos.offset(offset);
                if(!correction.equals(BlockPos.ZERO) && !TransfiguredBlocks.accessible(player,dest)) {fits=false;break;}
                var state=level.getBlockState(dest);
                if(!sources.contains(dest) && (sources.contains(pos)?!state.isAir() && !state.liquid():!state.getCollisionShape(level,dest).isEmpty())) {
                    if(blocked==null)blocked=Move.failed("srps.node.box_select.occupied",state.getBlock().getName());
                    fits=false;break;
                }
                if(nearby!=null && nearby.isEmpty())continue;
                var cell=new AABB(dest);
                var occupants=nearby==null?level.getEntitiesOfClass(LivingEntity.class,cell,entity -> entity.isAlive() && !entity.isSpectator()):nearby;
                LivingEntity occupant=null;
                for(var entity:occupants)if(entity.getBoundingBox().intersects(cell)) {occupant=entity;break;}
                if(occupant!=null) {
                    if(blocked==null)blocked=Move.failed("srps.node.box_select.occupied",occupant.getDisplayName());
                    fits=false;break;
                }
            }
            if(fits)return new Move(0,offset,null);
        }
        return blocked;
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
