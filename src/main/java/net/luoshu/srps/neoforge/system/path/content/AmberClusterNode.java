package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;
import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyImpact;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.Vec3;

public final class AmberClusterNode extends PathGraphNode<AmberClusterNode.Mode> {
    public enum Mode implements StringRepresentable {
        ALL("all", "srps.cluster.all"), HORIZONTAL("horizontal", "srps.cluster.horizontal"), VERTICAL("vertical", "srps.cluster.vertical");
        private final String id, label;
        Mode(String id, String label) {this.id = id; this.label = label;}
        @Override public String getSerializedName() {return id;}
    }
    private static final MapCodec<Mode> FIELDS = StringRepresentable.fromEnum(Mode::values).optionalFieldOf("spread_mode", Mode.ALL);
    private static final PathShapeParameter SEED = new PathShapeParameter(PathShapeParameter.Form.WALL, Direction.NORTH);

    public AmberClusterNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:amber_cluster"), PathNodeType.Role.RESULT, FIELDS.codec(), Mode.ALL,
            List.of(new PathNodeType.Port("imaginary_energy", PathNodeType.ValueType.NUMBER, false)),
            List.of(new PathNodeType.Port("crystals", PathNodeType.ValueType.CRYSTALS, false),
                new PathNodeType.Port("blocks", PathNodeType.ValueType.BLOCK, false)), SrpsPaths.PRESERVATION), FIELDS,
            "srps.node.amber_cluster.name", "srps.node.amber_cluster.summary", Category.ACTION);
    }

    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(Arrays.stream(Mode.values()).map(mode -> new Option(mode.id, mode.label,
            n -> parameters(n) == mode, n -> configure(n, mode))).toList()));
    }
    @Override public boolean showsAmbientPathParameters() {return false;}
    @Override public boolean usesResultCooldown(PathAbilityRule.Trigger<?> trigger) {return false;}
    @Override public int defaultCost() {return 3;}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.cluster.energy_usage");}
    @Override public String parameterText(PathAbilityDesign.Node node) {
        return Texts.format("srps.node.amber_cluster.settings", PathAbilityConfig.clusterValue(PathAbilityConfig.CLUSTER_PER_HIT),
            PathAbilityConfig.clusterValue(PathAbilityConfig.CLUSTER_RADIUS), PathAbilityConfig.clusterValue(PathAbilityConfig.CLUSTER_SECONDS),
            PathAbilityConfig.clusterValue(PathAbilityConfig.CLUSTER_SEARCH),
            Texts.resolve(parameters(node).label));
    }
    @Override public void validateSource(PathAbilityDesign.Node node, PathNodeFlow flow, PathAbilityRule.Trigger<?> trigger) {
        if (trigger != SrpsTriggers.NONE && trigger != SrpsTriggers.IMAGINARY_ENERGY_HIT)
            throw Texts.error("srps.node.amber_cluster.requires_particle");
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node, PathNodeFlow flow, PathAbilityRule.Trigger<?> trigger, boolean connected, boolean energy) {
        boolean particle = trigger == SrpsTriggers.IMAGINARY_ENERGY_HIT;
        return List.of(new Requirement("srps.parameter.energy", connected && particle, false));
    }
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node, PathNodeFlow flow, PathAbilityRule.Trigger.Parameter parameter) {
        return parameter.id().equals("event_value");
    }
    @Override public void advance(PathAbilityDesign.Node node, PathNodeFlow flow) {
        flow.block = flow.position = flow.crystals = true;
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {
        return List.of("srps.parameter.block", "srps.parameter.position", "srps.parameter.crystals");
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node, String parameter) {return provided(node).contains(parameter);}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context, PathAbilityDesign.Node node, PathAbilityExecution.Frame input) {
        var impact = context.particleImpact();
        var player = context.player();
        if (impact == null || impact.dimension() != player.level().dimension()) return null;
        var cell = impact.cell();
        if (!AmberCrystals.valid(player, cell)) return null;
        int energy = (int)Math.floor(Math.clamp(context.eventValue(), 0, 40));
        int count = PathAbilityConfig.CLUSTER_PER_HIT.get() + energy;
        int seconds = Math.min(10, PathAbilityConfig.CLUSTER_SECONDS.get() + energy);
        if (impact.amber()) AmberCrystals.extendWall(player.serverLevel(), cell, seconds, 1 + energy);
        AmberCrystals.refreshNearby(player.serverLevel(), cell, PathAbilityConfig.CLUSTER_RADIUS.get(), seconds);
        if (impact.entityHit() && !impact.amber() && !AmberCrystals.placeable(player, cell)) {
            for (var direction : Direction.values()) {
                var adjacent = cell.relative(direction);
                if (AmberCrystals.placeable(player, adjacent)) {cell = adjacent; break;}
            }
        }
        var cells = impact.amber() ? spread(player, cell, impact.facing(), parameters(node)) : List.of(cell);
        var created = new ArrayList<AmberCrystalBlockEntity>();
        for (var next : cells) {
            created.addAll(AmberCrystals.create(player, next.getCenter(), SEED, 1, seconds));
            if (created.size() >= count) break;
        }
        if (created.isEmpty()) return null;
        return input.withBlock(new PathBlockParameter(created.stream().map(c -> c.getBlockPos()).toList(), Optional.of(player)))
            .withCrystals(created.stream().map(c -> c.id).toList());
    }

    private static List<BlockPos> spread(ServerPlayer player, BlockPos origin, Vec3 normal, Mode mode) {
        var level = player.serverLevel();
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var candidates = new ArrayList<BlockPos>();
        queue.add(origin);
        seen.add(origin);
        var axis = Direction.getNearest(normal.x, normal.y, normal.z).getAxis();
        int visited = 0;
        int limit = PathAbilityConfig.CLUSTER_SEARCH.get();
        while (!queue.isEmpty() && visited++ < limit) {
            var current = queue.remove();
            for (var side : Direction.values()) {
                if (side.getAxis() == axis) continue;
                var next = project(current.relative(side), origin, axis, normal);
                if (!seen.add(next) || !AmberCrystals.valid(player, next)) continue;
                var state = level.getBlockState(next);
                if (ImaginaryEnergyImpact.isAmber(state)) queue.add(next);
                else if (state.isAir() && AmberCrystals.placeable(player, next)) candidates.add(next);
            }
        }
        if (mode == Mode.ALL) net.minecraft.Util.shuffle(candidates, player.getRandom());
        else {
            var right = normal.cross(new Vec3(0, 1, 0));
            if (right.lengthSqr() < 1e-8) right = Vec3.directionFromRotation(0, player.getYRot()+90);
            right = right.normalize();
            var up = right.cross(normal).normalize();
            var priorities = new HashMap<BlockPos, Double>();
            for (var candidate : candidates) {
                var delta = Vec3.atLowerCornerOf(candidate.subtract(origin));
                double horizontal = Math.abs(delta.dot(right)), vertical = Math.abs(delta.dot(up));
                double weight = 1 + 3 * (mode == Mode.HORIZONTAL ? horizontal : vertical) / (horizontal + vertical);
                priorities.put(candidate, -Math.log(1 - player.getRandom().nextDouble()) / weight);
            }
            candidates.sort(Comparator.comparingDouble(priorities::get));
        }
        return candidates;
    }

    private static BlockPos project(BlockPos cell, BlockPos origin, Direction.Axis axis, Vec3 normal) {
        var delta = cell.subtract(origin);
        double distance = normal.dot(Vec3.atLowerCornerOf(delta));
        int correction = (int)Math.round(-distance / axis.choose(normal.x, normal.y, normal.z));
        return cell.relative(axis, correction);
    }
}
