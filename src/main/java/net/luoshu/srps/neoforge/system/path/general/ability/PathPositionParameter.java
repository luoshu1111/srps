package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// 传递本次执行所在维度的精确位置与可选归属。
public record PathPositionParameter(Vec3 pos,Optional<Entity> owner) {
    public PathPositionParameter {
        Objects.requireNonNull(pos);Objects.requireNonNull(owner);
        if(!PathAbilityMovement.finite(pos))throw new IllegalArgumentException("位置无效");
    }
}
