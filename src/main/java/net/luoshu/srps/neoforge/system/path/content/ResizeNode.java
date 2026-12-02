package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.elation.EntityResize;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Node;
import net.minecraft.resources.ResourceLocation;

public final class ResizeNode extends PathGraphNode<ResizeNode.Settings> {
    private static final List<Component> DETAILS = NodeExamples.details("srps.node.resize.usage", Texts.component("srps.node.resize.example",
        NodeExamples.chain(
            Texts.component("srps.srps_triggers.text_26"),
            Texts.component("srps.transfigure_node.text_8"),
            NodeExamples.setting("srps.builtin_node.text_25", 5),
            NodeExamples.setting("srps.node.resize.name", "srps.node.resize.grow"))));

    private static final double BASE_DURATION_SECONDS = 10;

    public record Settings(boolean shrink, int tier) {
        public double factor() { return Math.pow(shrink ? 0.85 : EntityResize.GROWTH_PER_TIER, tier); }
    }
    private static final MapCodec<Settings> FIELDS = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.BOOL.optionalFieldOf("shrink", false).forGetter(Settings::shrink),
        Codec.intRange(1, 10).optionalFieldOf("tier", 1).forGetter(Settings::tier)
    ).apply(i, Settings::new));

    public ResizeNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:resize"), PathNodeType.Role.RESULT, FIELDS.codec(),
            new Settings(false, 1), List.of(new PathNodeType.Port("targets", PathNodeType.ValueType.ENTITIES, false),
                new PathNodeType.Port("duration", PathNodeType.ValueType.NUMBER, true)),
            List.of(new PathNodeType.Port("targets", PathNodeType.ValueType.ENTITIES, false)), SrpsPaths.ELATION),
            FIELDS, "srps.node.resize.name", "srps.node.resize.description", Category.ACTION, DETAILS);
    }

    @Override public void advance(Node node, PathNodeFlow flow) {
        if (!flow.hasEntityInput()) throw Texts.error("srps.node.resize.requires_entity");
        flow.target = node.kind();
    }

    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context, Node node, PathAbilityExecution.Frame input) {
        if (!context.ready(node.id())) return null;
        double durationMultiplier = input.value() == null ? 1 : input.value();
        var targets = EntityResize.apply(context.player(), context.optionalTargets(input, null),
            parameters(node).factor(), BASE_DURATION_SECONDS * durationMultiplier);
        if (targets.isEmpty()) return null;
        context.state().cooldown(node.id(), context.time());
        return input.withTargets(targets);
    }

    @Override public List<Requirement> requirements(Node node, PathNodeFlow flow, PathAbilityRule.Trigger<?> trigger, boolean connected, boolean energy) {
        var entities = flow.optionalInput(trigger, connected, PathNodeType.ValueType.ENTITY);
        return List.of(new Requirement("srps.parameter.flow", connected, false),
            new Requirement(entities.label(), entities.available(), false, entities.triggerInput()),
            new Requirement("srps.parameter.number", connected && flow.value, true));
    }
    @Override public List<String> provided(Node node) { return List.of("srps.parameter.entities"); }
    @Override public boolean consumes(Node node, String parameter) {
        return super.consumes(node, parameter) || parameter.equals("srps.parameter.entities")
            || parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");
    }
    @Override public boolean overwrites(Node node, String parameter) { return parameter.equals("srps.parameter.entities"); }
    @Override public Set<PathType> affinityPaths(Node node) { return Set.of(SrpsPaths.ELATION); }
    @Override public Tier tier(Node node) { return new Tier(actionTier(node), 1, 1); }
    @Override public int actionTier(Node node) { return parameters(node).tier(); }
    @Override public Node withActionTier(Node node, int tier) { return configure(node, new Settings(parameters(node).shrink(), tier)); }
    @Override public double setting(Node node) { return parameters(node).factor(); }
    @Override public int defaultCost() { return 2; }
    @Override public double cost(Node node) { return Math.round(defaultCost() * Math.pow(1.3, actionTier(node) - 1) * 100) / 100.0; }
    @Override public double parameterExtraCost(Node node) { return cost(node) - defaultCost(); }
    @Override public String presetLabel(Node node) {
        return Texts.format("srps.unit.percent", Math.round(setting(node) * 100));
    }
    @Override public List<Control> controls(Node node) {
        return List.of(new Choice(List.of(mode(false, "grow", "srps.node.resize.grow"), mode(true, "shrink", "srps.node.resize.shrink"))),
            new NumberControl("resize-tier", 1, 10, 1, this::actionTier, (n, value) -> withActionTier(n, Math.round(value)),
                new float[]{1,2,3,4,5,6,7,8,9,10}, new String[]{"1","2","3","4","5","6","7","8","9","10"}));
    }
    private Option mode(boolean shrink, String id, String label) {
        return new Option(id, label, n -> parameters(n).shrink() == shrink, n -> configure(n, new Settings(shrink, actionTier(n))));
    }
    @Override public List<Node> paletteVariants(Node node) {
        return IntStream.rangeClosed(1, 10).mapToObj(node::withActionTier).toList();
    }
}
