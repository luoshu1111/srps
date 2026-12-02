package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCoating;
import net.minecraft.resources.ResourceLocation;

public final class AmberCoatingNode extends PathGraphNode<Integer> {
    private static final List<Component> DETAILS = NodeExamples.details("srps.node.amber_coating.usage", Texts.component("srps.node.amber_coating.example",
        NodeExamples.chain(
            NodeExamples.setting("srps.builtin_node.text_25", 2),
            Texts.component("srps.builtin_node.text_28"),
            NodeExamples.setting("srps.node.amber_coating.name", Texts.component("srps.node_unlock.tier", 4)))));

    private static final MapCodec<Integer> FIELDS = Codec.intRange(1, 8).optionalFieldOf("tier", 1);

    public AmberCoatingNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:amber_coating"), PathNodeType.Role.RESULT, FIELDS.codec(), 1,
            List.of(new PathNodeType.Port("targets", PathNodeType.ValueType.ENTITIES, true),
                new PathNodeType.Port("blocks", PathNodeType.ValueType.BLOCK, true),
                new PathNodeType.Port("duration_bonus", PathNodeType.ValueType.NUMBER, true)), List.of(), SrpsPaths.PRESERVATION),
            FIELDS, "srps.node.amber_coating.name", "srps.node.amber_coating.summary", Category.ACTION, DETAILS);
    }

    @Override public void advance(PathAbilityDesign.Node node, PathNodeFlow flow) {}

    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context, PathAbilityDesign.Node node, PathAbilityExecution.Frame input) {
        var targets = context.optionalTargets(input, input.block() == null ? context.player() : null);
        var blocks = input.position() == null || input.position().isIn(context.player().level()) ? input.block() : null;
        double extraSeconds = context.optionalNumber(input, initialValue());
        return AmberCoating.apply(context.player(), targets, blocks, parameters(node), extraSeconds) ? input : null;
    }

    @Override public List<Requirement> requirements(PathAbilityDesign.Node node, PathNodeFlow flow, PathAbilityRule.Trigger<?> trigger, boolean connected, boolean energy) {
        return List.of(new Requirement("srps.parameter.flow", connected, false),
            flow.optionalInput(trigger, connected, PathNodeType.ValueType.ENTITY),
            flow.optionalInput(trigger, connected, PathNodeType.ValueType.BLOCK),
            flow.optionalInput(trigger, connected, PathNodeType.ValueType.NUMBER));
    }
    @Override public boolean consumes(PathAbilityDesign.Node node, String parameter) {
        return super.consumes(node, parameter) || parameter.equals("srps.parameter.entities") || parameter.equals("srps.parameter.block")
            || parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");
    }
    @Override public double initialValue() {return 0;}
    @Override public PathAbilityDesign.Kind initialTarget() {return SrpsAbilityNodes.SELF;}
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node), 1, 1);}
    @Override public int actionTier(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node, int tier) {return configure(node, tier);}
    @Override public int defaultCost() {return 4;}
    @Override public double parameterExtraCost(PathAbilityDesign.Node node) {return 2 * (parameters(node) - 1);}
    @Override public double cost(PathAbilityDesign.Node node) {return defaultCost() + parameterExtraCost(node);}
    @Override public double setting(PathAbilityDesign.Node node) {return AmberCoating.bonus(parameters(node));}
    @Override public String presetLabel(PathAbilityDesign.Node node) {
        return Texts.format("srps.node.amber_coating.bonus", PathAbilityDesign.Node.number(setting(node) * 100));
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("amber-coating-tier", 1, 8, 1, this::actionTier,
            (n, value) -> withActionTier(n, Math.round(value)), new float[]{1,2,3,4,5,6,7,8}, new String[]{"1","2","3","4","5","6","7","8"}));
    }
    @Override public List<PathAbilityDesign.Node> paletteVariants(PathAbilityDesign.Node node) {
        return IntStream.rangeClosed(1, 8).mapToObj(node::withActionTier).toList();
    }
}
