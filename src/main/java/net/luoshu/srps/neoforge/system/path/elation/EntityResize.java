package net.luoshu.srps.neoforge.system.path.elation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityExecution;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid="srps")
public final class EntityResize {
    public static final double GROWTH_PER_TIER = 1.15;
    public record Change(double factor, long expires) {
        public static final Change NONE = new Change(1, 0);
        public static final Codec<Change> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.doubleRange(1.0 / 16, 16).fieldOf("factor").forGetter(Change::factor),
            Codec.LONG.fieldOf("expires").forGetter(Change::expires)
        ).apply(i, Change::new));
    }
    public static final ResourceLocation ID = ResourceLocation.parse("srps:resize");
    private static final List<Holder<Attribute>> ATTRIBUTES = List.of(Attributes.SCALE,
        Attributes.ATTACK_DAMAGE, Attributes.MOVEMENT_SPEED, Attributes.FLYING_SPEED,
        Attributes.ENTITY_INTERACTION_RANGE, Attributes.BLOCK_INTERACTION_RANGE);

    private EntityResize() {}

    public static List<Entity> apply(ServerPlayer owner, List<Entity> targets, double factor, double seconds) {
        long ticks = TransfiguredBlocks.durationTicks(seconds);
        long now = owner.level().getGameTime();
        if (ticks == 0 || ticks > Long.MAX_VALUE - now) return List.of();
        var change = new Change(factor, now + ticks);
        var affected = new ArrayList<Entity>();
        for (var target : targets.stream().map(e -> e instanceof TransfiguredBlockEntity block && block.follower()
            ? TransfiguredBlocks.parent(block) : e).filter(java.util.Objects::nonNull).distinct().toList()) {
            if (!target.isAlive() || target.isSpectator() || target != owner && !PathAbilityExecution.canHarmEntity(owner, target)) continue;
            target.setData(SrpsPathData.RESIZE, change);
            if (target instanceof TransfiguredBlockEntity block) TransfiguredBlocks.trackExpiry(block);
            update(target, factor);
            affected.add(target);
        }
        return affected;
    }

    public static double applied(Entity entity) {
        var factor = entity.getExistingDataOrNull(SrpsPathData.APPLIED_RESIZE);
        return factor == null ? 1 : factor;
    }

    @SubscribeEvent public static void tick(EntityTickEvent.Pre event) {
        var entity = event.getEntity();
        var change = entity.getExistingDataOrNull(SrpsPathData.RESIZE);
        if (change == null && !entity.hasData(SrpsPathData.APPLIED_RESIZE)) return;
        if (change != null && !entity.level().isClientSide() && change.expires() <= entity.level().getGameTime()) {
            entity.removeData(SrpsPathData.RESIZE);
            change = null;
        }
        update(entity, change == null ? 1 : change.factor());
    }

    private static void update(Entity entity, double factor) {
        if (applied(entity) == factor) return;
        if (factor == 1) entity.removeData(SrpsPathData.APPLIED_RESIZE);
        else entity.setData(SrpsPathData.APPLIED_RESIZE, factor);
        if (entity instanceof LivingEntity living) {
            var modifier = new AttributeModifier(ID, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            for (var attribute : ATTRIBUTES) {
                var instance = living.getAttribute(attribute);
                if (instance == null) continue;
                if (factor == 1) instance.removeModifier(ID);
                else instance.addOrUpdateTransientModifier(modifier);
            }
        }
        if (entity instanceof TransfiguredBlockEntity block) block.setResizeScale((float)factor);
        else if (entity instanceof BlockAttachedEntity attached) attached.setPos(Vec3.atCenterOf(attached.getPos()));
        else entity.refreshDimensions();
    }

    public static AABB scaleBounds(Entity entity, AABB bounds) {
        return scaleBounds(entity, bounds, applied(entity));
    }

    public static AABB scaleBounds(Entity entity, AABB bounds, double factor) {
        if (factor == 1) return bounds;
        var origin = entity.position();
        return new AABB(bounds.getMinPosition().subtract(origin).scale(factor).add(origin),
            bounds.getMaxPosition().subtract(origin).scale(factor).add(origin));
    }

    @SubscribeEvent public static void dimensions(EntityEvent.Size event) {
        var entity = event.getEntity();
        if (entity instanceof LivingEntity || !entity.isAddedToLevel()) return;
        float scale = entity instanceof TransfiguredBlockEntity block ? block.resizeScale() : (float)applied(entity);
        if (scale == 1) return;
        var size = event.getNewSize();
        event.setNewSize(new EntityDimensions(size.width() * scale, size.height() * scale, size.eyeHeight() * scale,
            size.attachments().scale(scale, scale, scale), size.fixed()));
    }
}
