package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.luoshu.srps.neoforge.network.NodeParticlePayload;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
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
            List.of(new PathNodeType.Port("in", PathNodeType.ValueType.FLOW, false), new PathNodeType.Port("position", PathNodeType.ValueType.POSITION, true)));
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
        return List.of(new Requirement("srps.parameter.flow", connected, false), flow.optionalInput(trigger, connected, PathNodeType.ValueType.POSITION));
    }
    @Override public boolean consumes(PathAbilityDesign.Node node, String parameter) {
        return super.consumes(node, parameter) || parameter.equals("srps.parameter.position");
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context, PathAbilityDesign.Node node, PathAbilityExecution.Frame input) {
        var settings = parameters(node);
        var player = context.player();
        var position = input.position();
        if (position != null && !position.isIn(player.level())) return null;
        var eye = player.getEyePosition();
        var requested = position == null ? eye.add(player.getLookAngle().scale(1.5)) : position.pos();
        if (!(requested.distanceToSqr(player.position()) <= 64 * 64) || !BuiltInRegistries.PARTICLE_TYPE.containsKey(settings.particle.id())) return null;
        var level = player.serverLevel();
        var cell = BlockPos.containing(requested);
        if (!level.hasChunkAt(cell) || !reserve(context, node, settings.count, 40)) return null;
        var point = requested;
        var shape = level.getBlockState(cell).getCollisionShape(level,cell);
        if (shape.toAabbs().stream().anyMatch(box -> box.move(cell).contains(requested))) {
            var face = shape.clip(eye,requested,cell);
            if (face != null) point = face.getLocation().relative(face.getDirection(),.14);
        }
        var packet = new NodeParticlePayload(player.getId(),level.dimension(),point,settings);
        PacketDistributor.sendToPlayer(player,packet);
        PacketDistributor.sendToPlayersNear(level,player,point.x,point.y,point.z,64,packet);
        return input;
    }
}
