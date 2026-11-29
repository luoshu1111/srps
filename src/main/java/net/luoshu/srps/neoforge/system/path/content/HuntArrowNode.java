package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.entity.misc.HuntArrow;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsEntities;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class HuntArrowNode extends PathGraphNode<Integer> {
    private static final int[] COUNTS = {1, 2, 4, 6, 10, 14, 19, 24};
    private static final MapCodec<Integer> FIELDS = Codec.intRange(1, COUNTS.length).optionalFieldOf("tier", 1);
    private static final double GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));
    private static final double BASE_SPEED = .75;
    private static final double MAX_LAUNCH_SPEED = 3.9;

    public HuntArrowNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:hunt_arrow"), PathNodeType.Role.RESULT, FIELDS.codec(), 1,
            List.of(new PathNodeType.Port("position", PathNodeType.ValueType.POSITION, true),
                new PathNodeType.Port("direction", PathNodeType.ValueType.VECTOR, true),
                new PathNodeType.Port("strength", PathNodeType.ValueType.NUMBER, true)),
            List.of(new PathNodeType.Port("targets", PathNodeType.ValueType.ENTITIES, false)), SrpsPaths.HUNT),
            FIELDS, "srps.hunt.arrow", "srps.hunt.arrow.summary", Category.ACTION);
    }

    @Override public void advance(PathAbilityDesign.Node node, PathNodeFlow flow) { flow.target = node.kind(); }

    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context, PathAbilityDesign.Node node, PathAbilityExecution.Frame input) {
        var player = context.player();
        var level = player.serverLevel();
        var position = input.position();
        if (!context.ready(node.id()) || position != null && !position.isIn(level)) return null;
        double strength = context.optionalNumber(input, 1);
        if (!Double.isFinite(strength)) return null;
        float speed = (float) Math.clamp(BASE_SPEED * strength, 0, MAX_LAUNCH_SPEED);
        long extraTicks = (long) Math.ceil(Math.max(0, context.optionalNumber(input, 0)) * 20);
        Vec3 look = player.getLookAngle();
        Vec3 center = position == null ? player.getEyePosition().add(look.scale(.8)) : position.pos();
        Vec3 across = Vec3.directionFromRotation(0, player.getYRot() - 90);
        Vec3 up = look.cross(across).normalize();
        var direction = context.optionalDirection(input);
        int count = COUNTS[parameters(node) - 1];
        var arrows = new ArrayList<Entity>(count);
        for (Vec3 origin : spawnPositions(count, center, across, up, level.random)) {
            var cell = BlockPos.containing(origin);
            if (!level.isInWorldBounds(cell) || !level.hasChunkAt(cell)) continue;
            Vec3 aim = direction == null ? look : direction.resolve(origin);
            var arrow = new HuntArrow(SrpsEntities.HUNT_ARROW.get(), level, extraTicks);
            arrow.setOwner(player);
            arrow.setPos(origin);
            arrow.shoot(aim.x, aim.y, aim.z, speed, 0);
            if (level.addFreshEntity(arrow)) arrows.add(arrow);
        }
        if (arrows.isEmpty()) return null;
        context.state().cooldown(node.id(), context.time());
        return input.withTargets(arrows).withFilters(0).withArea(null);
    }

    private static List<Vec3> spawnPositions(int count, Vec3 center, Vec3 across, Vec3 up, RandomSource random) {
        if (count == 1) return List.of(center);
        var offsets = new ArrayList<Vec3>(count);
        Vec3 sum = Vec3.ZERO;
        double rotation = random.nextDouble() * Math.TAU;
        for (int i = 0; i < count; i++) {
            double angle = rotation + i * GOLDEN_ANGLE;
            double radius = Math.sqrt(i + .5);
            double x = .64 * (Math.cos(angle) * radius + random.nextDouble() * .24 - .12);
            double y = .34 * (Math.sin(angle) * radius + random.nextDouble() * .24 - .12);
            Vec3 offset = across.scale(x).add(up.scale(y));
            offsets.add(offset);
            sum = sum.add(offset);
        }
        Vec3 origin = center.subtract(sum.scale(1.0 / count));
        offsets.replaceAll(origin::add);
        return offsets;
    }

    @Override public List<Requirement> requirements(PathAbilityDesign.Node node, PathNodeFlow flow, PathAbilityRule.Trigger<?> trigger, boolean connected, boolean energy) {
        return List.of(new Requirement("srps.parameter.flow", connected, false),
            flow.optionalInput(trigger, connected, PathNodeType.ValueType.POSITION),
            flow.optionalInput(trigger, connected, PathNodeType.ValueType.VECTOR),
            flow.optionalInput(trigger, connected, PathNodeType.ValueType.NUMBER));
    }

    @Override public List<String> provided(PathAbilityDesign.Node node) { return List.of("srps.parameter.entities"); }
    @Override public boolean overwrites(PathAbilityDesign.Node node, String parameter) { return parameter.equals("srps.parameter.entities"); }
    @Override public boolean consumes(PathAbilityDesign.Node node, String parameter) {
        return super.consumes(node, parameter) || parameter.equals("srps.parameter.position") || parameter.equals("srps.parameter.direction")
            || parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");
    }
    @Override public Tier tier(PathAbilityDesign.Node node) { return new Tier(parameters(node), 1, 1); }
    @Override public int actionTier(PathAbilityDesign.Node node) { return parameters(node); }
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node, int tier) { return configure(node, tier); }
    @Override public double setting(PathAbilityDesign.Node node) { return COUNTS[parameters(node) - 1]; }
    @Override public int defaultCost() { return 2; }
    @Override public double cost(PathAbilityDesign.Node node) {
        return Math.round(defaultCost() * Math.pow(1.4, parameters(node) - 1) * 100) / 100.0;
    }
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) { return cost(node) - defaultCost(); }
    @Override public String presetLabel(PathAbilityDesign.Node node) { return Texts.format("srps.hunt.arrow.count", COUNTS[parameters(node) - 1]); }
    @Override public List<String> details(PathAbilityDesign.Node node) { return List.of("srps.hunt.arrow.usage", "srps.hunt.arrow.example"); }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("arrow-tier", 1, COUNTS.length, 1, this::parameters,
            (n, value) -> configure(n, Math.round(value)), new float[]{1,2,3,4,5,6,7,8},
            Arrays.stream(COUNTS).mapToObj(Integer::toString).toArray(String[]::new)));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {
        return IntStream.rangeClosed(1, COUNTS.length).mapToObj(node::withActionTier).toList();
    }
}
