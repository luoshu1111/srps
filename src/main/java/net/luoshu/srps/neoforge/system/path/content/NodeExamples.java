package net.luoshu.srps.neoforge.system.path.content;

import java.util.List;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;

public final class NodeExamples {
    private static final String MOVE = "srps.srps_triggers.text_11";
    private static final String HURT = "srps.srps_triggers.text_16";
    private static final String OTHER = "srps.srps_triggers.text_14";
    private static final String UP = "srps.direction_node.text_11";

    public static final Component LIFT = chain(UP, BuiltinNode.MOTION.label());
    public static final Component RETALIATE = chain(Texts.component(HURT), setting(BuiltinNode.CONSTANT.label(), 2),
        Texts.component(OTHER), Texts.component(BuiltinNode.HARM.label()));
    public static final Component HEAL_SELF = chain(setting(BuiltinNode.CONSTANT.label(), 2),
        Texts.component(BuiltinNode.SELF.label()), Texts.component(BuiltinNode.HEAL.label()));
    public static final Component LIFE_STEAL = chain("srps.srps_triggers.text_18", "srps.srps_triggers.text_15",
        BuiltinNode.RATIO.label(), BuiltinNode.SELF.label(), BuiltinNode.HEAL.label());
    public static final Component WALK_ON_WATER = chain(Texts.component(MOVE), Texts.component(BuiltinNode.SELF.label()),
        setting(BuiltinNode.FILTER.label(), "srps.builtin_node.text_5"), Texts.component(BuiltinNode.SUPPORT.label()));
    public static final Component SUMMON_ON_HEAL = chain("srps.srps_paths.text_73", "srps.condensation_node.text_12");
    public static final Component DROP_BLOCK = chain("srps.srps_triggers.text_26", "srps.transfigure_node.text_8");
    public static final Component SELECT_BLOCKS = chain("srps.entity_position_node.text_4",
        "srps.block_range_node.text_14", "srps.transfigure_node.text_8");

    public static final Component GROW_SHELL = Texts.component("srps.node.amber_create.example",
        NodeExamples.chain(NodeExamples.setting("srps.node.amber_create.name", "srps.shape.shell"), NodeExamples.setting("srps.node.amber_growth.name", Texts.component("srps.node_unlock.tier", 2))));

    private NodeExamples() {}

    public static List<Component> details(String usage, Component example) {
        return List.of(Texts.component(usage), example);
    }

    public static Component chain(String... labels) {
        return example(Texts.lines(labels));
    }

    public static Component movement(BuiltinNode condition) {
        var required = setting(condition.label(), "srps.builtin_node.text_17");
        var move = Texts.component(MOVE);
        return condition == BuiltinNode.SPRINTING
            ? chain(move, required, Texts.component(BuiltinNode.SUPPORT.label()))
            : chain(move, required, Texts.component(UP), Texts.component(BuiltinNode.MOTION.label()));
    }

    public static Component setting(String label, Object value) {
        return Texts.component("srps.node.configured_label", label, value);
    }

    public static Component chain(Component... steps) {
        return example(List.of(steps));
    }

    private static Component example(List<Component> steps) {
        return Texts.component("srps.node.example.chain", ComponentUtils.formatList(steps, Component.literal(" → ")));
    }
}
