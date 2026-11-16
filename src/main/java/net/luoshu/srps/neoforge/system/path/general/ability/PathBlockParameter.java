package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

public record PathBlockParameter(List<BlockPos> positions,Optional<Entity> owner,List<net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity> entities) {
    public PathBlockParameter {
        positions=positions.stream().map(pos -> Objects.requireNonNull(pos).immutable()).distinct().toList();
        entities=List.copyOf(entities);
        if(positions.isEmpty() && entities.isEmpty())throw net.luoshu.srps.neoforge.i18n.Texts.error("srps.parameter.empty_blocks");
        Objects.requireNonNull(owner);
    }
    public PathBlockParameter(List<BlockPos> positions,Optional<Entity> owner) {this(positions,owner,List.of());}
    public PathBlockParameter(BlockPos pos,Optional<Entity> owner) {this(List.of(pos),owner);}
    public PathBlockParameter(BlockPos pos) {this(pos,Optional.empty());}
    public BlockPos pos() {return positions.isEmpty()?entities.getFirst().blockPosition():positions.getFirst();}
}
