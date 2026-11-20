package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import net.minecraft.world.entity.Entity;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;

public final class BoxSelection {
    private final Map<UUID,BlockPos> generated=new LinkedHashMap<>();
    private final Map<BlockPos,Block> terrain=new LinkedHashMap<>();
    private String producer;
    private BlockPos anchor;
    private long activation;
    private boolean collecting;

    public void previousCrystals(String source,long next,Set<UUID> ids) {
        if(next>activation && source.equals(producer))ids.addAll(generated.keySet());
    }

    public PathAbilityExecution.Frame apply(ServerPlayer player,long next,PathAbilityExecution.Frame input) {
        if(next<activation)return null;
        var blocks=input.block();
        if(blocks.generation()!=null)return generated(player,next,input);
        var position=BlockPos.containing(input.position().pos());
        if(next!=activation) {
            activation=next;
            collecting=terrain.isEmpty();
            if(!collecting) {
                if(!SelectedTerrain.move(player,terrain,position.subtract(anchor)))return null;
                collecting=terrain.isEmpty();
                if(!collecting) {
                    anchor=position;
                    var moved=new PathBlockParameter(List.copyOf(terrain.keySet()),blocks.owner());
                    return input.withBlock(moved).withPosition(input.position());
                }
            }
            anchor=position;
        }
        if(!collecting)return null;
        var captured=new LinkedHashSet<BlockPos>();
        for(var pos:blocks.positions())SelectedTerrain.capture(player,pos,terrain,captured);
        if(captured.isEmpty())return null;
        return input.withBlock(new PathBlockParameter(List.copyOf(captured),blocks.owner())).withPosition(input.position());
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
            generated.forEach((id,pos) -> {
                if(!selected.containsKey(id))AmberCrystals.removeSelected(player,pos,id);
            });
            generated.clear();
            activation=next;
        }
        input.block().generation().select();
        producer=input.block().generation().producer();
        generated.putAll(selected);
        return input;
    }
}
