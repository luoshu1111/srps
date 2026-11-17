package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import java.util.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public record PathPositionParameter(Vec3 pos,Optional<Entity> owner,Optional<ResourceKey<Level>> dimension) {
    public PathPositionParameter(Vec3 pos,Optional<Entity> owner) {this(pos,owner,owner.map(entity -> entity.level().dimension()));}
    public PathPositionParameter {
        Objects.requireNonNull(pos);Objects.requireNonNull(owner);Objects.requireNonNull(dimension);
        if(!PathAbilityMovement.finite(pos))throw Texts.error("srps.path_position_parameter.text_1");
    }
}
