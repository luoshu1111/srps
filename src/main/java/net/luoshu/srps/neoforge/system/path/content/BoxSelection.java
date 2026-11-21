package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.LivingEntity;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.CompoundTag;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystalGrowth;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

public final class BoxSelection {
    private Map<UUID,BlockPos> generated=new LinkedHashMap<>();
    private final Map<BlockPos,Block> terrain=new LinkedHashMap<>();
    private final Set<BlockPos> captured=new LinkedHashSet<>();
    private PathBlockParameter.Generation previous;
    private BlockPos anchor;
    private long activation;
    private boolean collecting;
    private Component terrainResult,lastNotice;
    private long lastNoticeTime;

    public void showTerrainResult(ServerPlayer player,long next) {
        if(next!=activation)return;
        var result=collecting?(terrain.isEmpty()?Texts.component("srps.node.box_select.empty"):
            Texts.component("srps.node.box_select.captured",terrain.size())):terrainResult;
        if(result==null)return;
        long now=player.level().getGameTime();
        if(result.equals(lastNotice) && now-lastNoticeTime<30)return;
        player.displayClientMessage(result,true);
        lastNotice=result;lastNoticeTime=now;
    }

    public boolean matches(String producer,long next) {
        return previous!=null && producer.equals(previous.producer()) && (next>activation || next==activation && previous.movingGrowth);
    }

    public Set<UUID> crystalIds() {return generated.keySet();}
    public boolean hasSelection() {return !terrain.isEmpty() || !generated.isEmpty();}
    public boolean collecting() {return collecting;}
    public boolean finishedTerrainMove(long next) {return activation==next && !collecting;}

    public static Set<BlockPos> previewCapture(ServerPlayer player,HitResult hit,PathAbilityDesign.Node producer) {
        var level=player.serverLevel();
        var dest=BlockPos.containing(hit.getLocation());
        var cells=new LinkedHashSet<BlockPos>();
        if(producer.kind().definition() instanceof BlockRangeNode range) {
            if(hit instanceof BlockHitResult block)dest=block.getBlockPos();
            var position=new PathPositionParameter(hit.getLocation(),Optional.empty(),Optional.of(level.dimension()),Optional.of(dest));
            var input=PathAbilityExecution.Frame.empty().withPosition(position);
            var scratch=new HashMap<BlockPos,Block>();
            for(var frame:BlockRangeNode.select(input,range.setting(producer),level::hasChunkAt))
                SelectedTerrain.capture(player,frame.block().pos(),scratch,cells);
        } else if(producer.kind().definition() instanceof AmberCrystalNode amber) {
            var target=hit instanceof EntityHitResult entity?entity.getEntity():player;
            var shape=amber.parameters(producer);
            var direction=shape.shape()==PathShapeParameter.Form.WALL?target.getLookAngle().multiply(1,0,1):new Vec3(0,1,0);
            int count=AmberCrystalNode.count(AmberCrystals.capacity(PathData.getLevel(player,SrpsPaths.PRESERVATION)),shape.tier());
            for(var offset:new PathShapeParameter(shape.shape(),direction).offsets(count)) {
                var pos=dest.offset(offset);
                if(TransfiguredBlocks.accessible(player,pos) && level.isEmptyBlock(pos)
                    && level.getEntitiesOfClass(LivingEntity.class,new AABB(pos)).isEmpty())cells.add(pos);
            }
        }
        return cells;
    }

    public PathAbilityExecution.Frame previousGrowth(ServerPlayer player,PathBlockParameter.Generation generation,PathAbilityExecution.Frame input) {
        if(!previous.growthStarted && !previous.movingGrowth)return null;
        var positions=new ArrayList<BlockPos>();
        var entities=new ArrayList<TransfiguredBlockEntity>();
        var ids=new ArrayList<UUID>();
        for(var entry:generated.entrySet()) {
            var id=entry.getKey();
            var mobile=AmberCrystals.selectedEntity(player,id);
            if(mobile!=null)entities.add(mobile);
            else {
                var crystal=AmberCrystals.selectedBlock(player,entry.getValue(),id);
                if(crystal!=null)positions.add(crystal.getBlockPos());
                else if(!player.serverLevel().hasChunkAt(entry.getValue()))positions.add(entry.getValue());
                else continue;
            }
            ids.add(id);
        }
        if(ids.isEmpty())return null;
        generation.movingGrowth=true;
        var owner=Optional.<Entity>of(player);
        return input.withBlock(new PathBlockParameter(positions,owner,entities,generation)).withCrystals(ids)
            .withPosition(new PathPositionParameter(generation.origin.getCenter(),owner));
    }

    public PathAbilityExecution.Frame apply(ServerPlayer player,long next,PathAbilityExecution.Frame input) {
        if(next<activation)return null;
        var blocks=input.block();
        if(blocks.generation()!=null) {
            if(blocks.generation().movingGrowth && previous!=null && blocks.generation().producer().equals(previous.producer()))
                return next==activation?null:moveGrowth(player,next,input);
            return generated(player,next,input);
        }
        var position=input.position().impactCell().orElseGet(() -> BlockPos.containing(input.position().pos()));
        if(next!=activation) {
            activation=next;
            collecting=terrain.isEmpty();
            terrainResult=null;
            if(!collecting) {
                var move=SelectedTerrain.move(player,terrain,Set.of(),position.subtract(anchor),true);
                if(move.failure()!=null) {
                    terrainResult=Texts.component("srps.node.box_select.kept",terrain.size(),move.failure());
                    return null;
                }
                collecting=move.count()==0;
                if(!collecting) {
                    if(!move.offset().equals(BlockPos.ZERO))terrainResult=Texts.component("srps.node.box_select.moved",move.count());
                    anchor=anchor.offset(move.offset());
                    if(terrain.isEmpty())return null;
                    var moved=new PathBlockParameter(List.copyOf(terrain.keySet()),blocks.owner());
                    return input.withBlock(moved).withPosition(landingPosition(input.position(),anchor.subtract(position)));
                }
            }
            anchor=position;
        }
        if(!collecting)return null;
        captured.clear();
        for(var pos:blocks.positions())SelectedTerrain.capture(player,pos,terrain,captured);
        if(captured.isEmpty())return null;
        if(captured.size()==1 && blocks.positions().size()==1 && blocks.entities().isEmpty())return input;
        return input.withBlockAt(new PathBlockParameter(List.copyOf(captured),blocks.owner()),input.position());
    }

    private static PathPositionParameter landingPosition(PathPositionParameter input,BlockPos correction) {
        if(correction.equals(BlockPos.ZERO))return input;
        return new PathPositionParameter(input.pos().add(Vec3.atLowerCornerOf(correction)),input.owner(),input.dimension(),
            input.impactCell().map(pos -> pos.offset(correction)));
    }

    private PathAbilityExecution.Frame moveGrowth(ServerPlayer player,long next,PathAbilityExecution.Frame input) {
        var level=player.serverLevel();
        var generation=input.block().generation();
        var destination=BlockPos.containing(input.position().pos());
        var cells=new LinkedHashMap<BlockPos,Block>();
        var mobileCells=new HashSet<BlockPos>();
        var entities=new ArrayList<TransfiguredBlockEntity>();
        var moved=new LinkedHashMap<UUID,BlockPos>();
        var batches=new HashSet<UUID>();
        var solidIds=new ArrayList<UUID>();
        BlockPos sharedOffset=null;
        for(var entry:generated.entrySet()) {
            var id=entry.getKey();
            var relocation=generation.relocation(id);
            var mobile=AmberCrystals.selectedEntity(player,id);
            BlockPos pos;
            CompoundTag algorithm;
            if(mobile!=null) {
                pos=mobile.blockPosition();
                entities.add(mobile);
                if(relocation==null)mobileCells.add(pos);
                algorithm=mobile.blockData.getCompound("algorithm");
            } else {
                var crystal=AmberCrystals.selectedBlock(player,entry.getValue(),id);
                if(crystal==null) {
                    if(!level.hasChunkAt(entry.getValue()))return null;
                    continue;
                }
                pos=crystal.getBlockPos();
                solidIds.add(id);
                if(relocation==null)cells.put(pos,crystal.getBlockState().getBlock());
                algorithm=crystal.algorithm;
            }
            if(!TransfiguredBlocks.accessible(player,pos))return null;
            if(relocation!=null) {
                if(sharedOffset!=null && !sharedOffset.equals(relocation))return null;
                sharedOffset=relocation;
            }
            moved.put(id,pos);
            if(algorithm.hasUUID("batch"))batches.add(algorithm.getUUID("batch"));
        }
        if(moved.isEmpty())return null;
        var move=SelectedTerrain.move(player,cells,mobileCells,sharedOffset==null?destination.subtract(anchor):sharedOffset,sharedOffset==null);
        if(move.failure()!=null)return null;
        var offset=move.offset();
        moved.replaceAll((id,pos) -> generation.relocation(id)==null?pos.offset(offset):pos);
        for(var mobile:entities)if(generation.relocation(mobile.blockData.getUUID("crystal_id"))==null)
            mobile.setPos(mobile.position().add(Vec3.atLowerCornerOf(offset)));
        generation.markRelocated(moved.keySet(),offset);
        for(var batch:batches)AmberCrystalGrowth.cancel(level,batch);
        collecting=false;
        generated=moved;
        activation=next;
        anchor=anchor.offset(offset);
        previous=generation;
        var blocks=new PathBlockParameter(solidIds.stream().map(moved::get).toList(),input.block().owner(),entities,generation);
        var ids=List.copyOf(generated.keySet());
        return input.withBlock(blocks).withPosition(landingPosition(input.position(),anchor.subtract(destination))).withCrystals(ids).withGrowth(ids);
    }

    private PathAbilityExecution.Frame generated(ServerPlayer player,long next,PathAbilityExecution.Frame input) {
        var selected=new LinkedHashMap<UUID,BlockPos>();
        var ids=new HashSet<>(input.crystals());
        var level=player.serverLevel();
        for(var pos:input.block().positions()) {
            if(level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal
                && ids.contains(crystal.id) && player.getUUID().equals(crystal.owner))selected.put(crystal.id,pos);
        }
        var entities=new ArrayList<Entity>(input.block().entities());
        entities.addAll(input.targets());
        for(var target:entities) {
            if(target instanceof TransfiguredBlockEntity entity && entity.level()==level && entity.isAlive() && entity.blockData!=null
                && entity.blockData.hasUUID("crystal_id")) {
                var id=entity.blockData.getUUID("crystal_id");
                if(ids.contains(id))selected.put(id,entity.blockPosition());
            }
        }
        if(selected.isEmpty())return null;
        if(next!=activation) {
            collecting=generated.entrySet().stream().noneMatch(entry ->
                !level.hasChunkAt(entry.getValue()) || AmberCrystals.selectedBlock(player,entry.getValue(),entry.getKey())!=null
                    || AmberCrystals.selectedEntity(player,entry.getKey())!=null);
            generated.forEach((id,pos) -> {
                if(!selected.containsKey(id))AmberCrystals.removeSelected(player,pos,id);
            });
            anchor=input.block().generation().origin;
            generated=new LinkedHashMap<>();
            activation=next;
        }
        input.block().generation().select(generated);
        previous=input.block().generation();
        generated.putAll(selected);
        return input;
    }
}
