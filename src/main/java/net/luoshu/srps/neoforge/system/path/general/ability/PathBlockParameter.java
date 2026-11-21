package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.i18n.Texts;

public record PathBlockParameter(List<BlockPos> positions,Optional<Entity> owner,List<TransfiguredBlockEntity> entities,Generation generation) {
    public static final class Generation {
        private final String producer;
        public final BlockPos origin;
        public boolean growthStarted;
        public boolean movingGrowth;
        private final Map<UUID,BlockPos> relocations=new HashMap<>();
        public BlockPos relocation(UUID id) {return relocations.get(id);}
        public void markRelocated(Collection<UUID> ids,BlockPos offset) {for(var id:ids)relocations.putIfAbsent(id,offset);}
        private final List<Map<UUID,BlockPos>> selections=new ArrayList<>();
        public boolean selected() {return !selections.isEmpty();}
        public void select(Map<UUID,BlockPos> members) {
            confirm();
            for(var existing:selections)if(existing==members)return;
            selections.add(members);
        }
        public void grew(UUID parent,UUID child,BlockPos pos) {
            for(var members:selections)if(members.containsKey(parent))members.put(child,pos);
        }
        private final List<Runnable> renewals=new ArrayList<>();
        public Generation(String producer,BlockPos origin) {
            this.producer=Objects.requireNonNull(producer);
            this.origin=origin.immutable();
        }
        public String producer() {return producer;}
        public void onUse(Runnable renewal) {renewals.add(renewal);}
        public void confirm() {renewals.forEach(Runnable::run);renewals.clear();}
    }
    public void confirmGeneration() {if(generation!=null)generation.confirm();}
    public PathBlockParameter {
        positions=positions.size()==1?List.of(positions.getFirst().immutable()):positions.stream().map(pos -> Objects.requireNonNull(pos).immutable()).distinct().toList();
        entities=List.copyOf(entities);
        if(positions.isEmpty() && entities.isEmpty())throw Texts.error("srps.parameter.empty_blocks");
        Objects.requireNonNull(owner);
    }
    public PathBlockParameter(List<BlockPos> positions,Optional<Entity> owner,List<TransfiguredBlockEntity> entities) {this(positions,owner,entities,null);}
    public PathBlockParameter(List<BlockPos> positions,Optional<Entity> owner) {this(positions,owner,List.of());}
    public PathBlockParameter(BlockPos pos,Optional<Entity> owner) {this(List.of(pos),owner);}
    public PathBlockParameter(BlockPos pos) {this(pos,Optional.empty());}
    public BlockPos pos() {return positions.isEmpty()?entities.getFirst().blockPosition():positions.getFirst();}
}
