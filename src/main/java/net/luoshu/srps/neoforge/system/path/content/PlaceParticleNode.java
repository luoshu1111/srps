package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.network.NodeParticlePayload;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class PlaceParticleNode extends MediaResultNode<PlaceParticleNode.Settings> {
    public record Settings(ResourceValue particle, int count, int size, int ticks) {
        private static final MapCodec<ResourceValue> PARTICLE = RecordCodecBuilder.mapCodec(i -> i.group(
            RESOURCE.fieldOf("particle").forGetter(ResourceValue::id),
            Codec.string(0, 1024).optionalFieldOf("options", "").forGetter(ResourceValue::options)).apply(i, ResourceValue::new));
        public static final MapCodec<Settings> FIELDS = RecordCodecBuilder.mapCodec(i -> i.group(
            PARTICLE.forGetter(Settings::particle), Codec.intRange(1, 10).fieldOf("count").forGetter(Settings::count),
            Codec.intRange(25, 300).fieldOf("size").forGetter(Settings::size),
            Codec.intRange(1, 100).fieldOf("ticks").forGetter(Settings::ticks)).apply(i, Settings::new));
    }
    public PlaceParticleNode() {
        super("place_particle", Settings.FIELDS, new Settings(new ResourceValue(ResourceLocation.withDefaultNamespace("end_rod"), ""), 1, 100, 20),
            List.of(new PathNodeType.Port("in", PathNodeType.ValueType.FLOW, false), new PathNodeType.Port("position", PathNodeType.ValueType.POSITION, true),
                new PathNodeType.Port("block", PathNodeType.ValueType.BLOCK, true), new PathNodeType.Port("targets", PathNodeType.ValueType.ENTITIES, true)));
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new ResourceChoice(ResourceKind.PARTICLE, n -> parameters(n).particle,
                (n, r) -> configure(n, new Settings(r, parameters(n).count, parameters(n).size, parameters(n).ticks))),
            new Adjustment("srps.media.count", 1, 10, n -> parameters(n).count,
                (n, v) -> configure(n, new Settings(parameters(n).particle, v, parameters(n).size, parameters(n).ticks))),
            new Adjustment("srps.media.size", 25, 300, n -> parameters(n).size,
                (n, v) -> configure(n, new Settings(parameters(n).particle, parameters(n).count, v, parameters(n).ticks))),
            new Adjustment("srps.media.duration", 1, 100, n -> parameters(n).ticks,
                (n, v) -> configure(n, new Settings(parameters(n).particle, parameters(n).count, parameters(n).size, v))));
    }
    @Override public String parameterText(PathAbilityDesign.Node node) { return parameters(node).particle.id().toString(); }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node, PathNodeFlow flow, PathAbilityRule.Trigger<?> trigger, boolean connected, boolean energy) {
        return List.of(new Requirement("srps.parameter.flow", connected, false), flow.optionalInput(trigger, connected, PathNodeType.ValueType.POSITION),
            flow.optionalInput(trigger, connected, PathNodeType.ValueType.BLOCK), flow.optionalInput(trigger, connected, PathNodeType.ValueType.ENTITY));
    }
    @Override public boolean consumes(PathAbilityDesign.Node node, String parameter) {
        return super.consumes(node, parameter) || parameter.equals("srps.parameter.position") || parameter.equals("srps.parameter.block") || parameter.equals("srps.parameter.entities");
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context, PathAbilityDesign.Node node, PathAbilityExecution.Frame input) {
        var settings = parameters(node);
        var player = context.player();
        var position = input.position();
        if (position != null && !position.isIn(player.level())) return null;
        var eye = player.getEyePosition();
        var level = player.serverLevel();
        if (!canReserve(context,node,settings.count,40) || !BuiltInRegistries.PARTICLE_TYPE.containsKey(settings.particle.id())) return null;
        var area = input.area();
        if (area != null) {
            double reach = 64 + area.radius();
            if (area.center().distanceToSqr(player.position()) > reach * reach) return null;
        }
        var fallback = position == null ? eye.add(player.getLookAngle().scale(1.5)) : position.pos();
        var points = new ArrayList<Vec3>(settings.count);
        var random = level.random;
        double phase = random.nextDouble() * Math.TAU;
        for (int i = 0; i < settings.count; i++) {
            Vec3 point = sample(input,fallback,i,settings.count,phase,random);
            if (!(point.distanceToSqr(player.position()) <= 64 * 64)) continue;
            var cell = BlockPos.containing(point);
            if (!level.isInWorldBounds(cell) || !level.hasChunkAt(cell)) continue;
            var shape = level.getBlockState(cell).getCollisionShape(level,cell);
            var requested = point;
            if (shape.toAabbs().stream().anyMatch(box -> box.move(cell).contains(requested))) {
                var face = shape.clip(eye,requested,cell);
                if (face != null) point = face.getLocation().relative(face.getDirection(),.14);
            }
            points.add(point);
        }
        if (points.isEmpty() || !reserve(context,node,points.size(),40)) return null;
        var packet = new NodeParticlePayload(player.getId(),level.dimension(),List.copyOf(points),settings);
        PacketDistributor.sendToPlayer(player,packet);
        for (var observer : level.players()) {
            if (observer != player && points.stream().anyMatch(p -> p.distanceToSqr(observer.position()) <= 64 * 64))
                PacketDistributor.sendToPlayer(observer,packet);
        }
        return input;
    }

    static Vec3 sample(PathAbilityExecution.Frame input, Vec3 fallback, int index, int count, double phase, RandomSource random) {
        var area = input.area();
        if (area != null) {
            double y = 1 - 2 * (index + random.nextDouble()) / count;
            double horizontal = Math.sqrt(1 - y*y);
            double angle = phase + index * Math.PI * (3 - Math.sqrt(5));
            double radius = area.radius() * Math.cbrt(random.nextDouble());
            return area.center().add(radius * horizontal * Math.cos(angle), radius * y, radius * horizontal * Math.sin(angle));
        }
        var block = input.block();
        if (block != null && (block.positions().size() + block.entities().size() > 1 || input.position() == null)) {
            int size = block.positions().size() + block.entities().size();
            int slot = (int)((index + random.nextDouble()) * size / count);
            fallback = slot < block.positions().size() ? block.positions().get(slot).getCenter()
                : block.entities().get(slot-block.positions().size()).getBoundingBox().getCenter();
        } else if (input.position() == null && !input.targets().isEmpty()) {
            int slot = (int)((index + random.nextDouble()) * input.targets().size() / count);
            fallback = input.targets().get(slot).getBoundingBox().getCenter();
        }
        return count == 1 ? fallback : fallback.add((random.nextDouble()-.5)*.4,(random.nextDouble()-.5)*.4,(random.nextDouble()-.5)*.4);
    }
}
