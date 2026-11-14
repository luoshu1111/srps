package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

public record PathBlockParameter(BlockPos pos,Optional<Entity> owner) {
    public PathBlockParameter {
        pos=Objects.requireNonNull(pos).immutable();
        Objects.requireNonNull(owner);
    }
    public PathBlockParameter(BlockPos pos) {this(pos,Optional.empty());}
}
