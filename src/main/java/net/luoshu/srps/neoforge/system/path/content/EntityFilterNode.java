package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

abstract class EntityFilterNode extends PathGraphNode<Integer> {
    private static final List<PathNodeType.Port> TARGETS = List.of(new PathNodeType.Port("targets", PathNodeType.ValueType.ENTITIES, false));
    private final List<String> choices;

    protected EntityFilterNode(ResourceLocation id, PathType owner, MapCodec<Integer> fields,
                               String label, String description, List<String> choices) {
        super(new PathNodeType<>(id, PathNodeType.Role.MODIFIER, fields.codec(), 0, TARGETS, TARGETS, owner),
            fields, label, description, Category.TARGET);
        this.choices = List.copyOf(choices);
    }

    protected abstract boolean retains(Entity entity, int selection);

    @Override public void advance(PathAbilityDesign.Node node, PathNodeFlow flow) {
        if (flow.target == null) throw Texts.error("srps.entity_type_filter_node.text_3");
    }

    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context, PathAbilityDesign.Node node, PathAbilityExecution.Frame input) {
        int selection = parameters(node);
        var targets = input.targets().stream().filter(entity -> retains(entity, selection)).toList();
        return targets.isEmpty() ? null : input.withTargets(targets);
    }

    @Override public List<Requirement> requirements(PathAbilityDesign.Node node, PathNodeFlow flow, PathAbilityRule.Trigger<?> trigger, boolean connected, boolean energy) {
        return List.of(new Requirement("srps.parameter.flow", connected, false), new Requirement("srps.parameter.entities", flow.target != null, false));
    }

    @Override public List<String> provided(PathAbilityDesign.Node node) { return List.of("srps.parameter.entities"); }
    @Override public boolean consumes(PathAbilityDesign.Node node, String parameter) { return super.consumes(node, parameter) || parameter.equals("srps.parameter.entities"); }
    @Override public boolean overwrites(PathAbilityDesign.Node node, String parameter) { return parameter.equals("srps.parameter.entities"); }
    @Override public String parameterText(PathAbilityDesign.Node node) { return choices.get(parameters(node)); }

    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(IntStream.range(0, choices.size()).mapToObj(i ->
            new Option("type-" + i, choices.get(i), n -> parameters(n) == i, n -> configure(n, i))).toList()));
    }
}
