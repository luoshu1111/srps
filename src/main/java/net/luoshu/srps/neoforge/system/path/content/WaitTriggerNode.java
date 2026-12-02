package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.*;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;

public final class WaitTriggerNode extends PathGraphNode<Integer> {
    private static final List<Component> DETAILS = NodeExamples.details("srps.node.wait_trigger.usage",
        NodeExamples.chain(
            Texts.component("srps.srps_triggers.text_16"),
            NodeExamples.setting("srps.wait_trigger_node.text_8", Texts.component("srps.unit.seconds", 2)),
            Texts.component("srps.builtin_node.text_28"),
            Texts.component("srps.builtin_node.text_27")));

    private static final MapCodec<Integer> FIELDS=Codec.intRange(1,5).fieldOf("seconds");
    public WaitTriggerNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:wait_trigger"),PathNodeType.Role.MODIFIER,FIELDS.codec(),1,
            List.of(new PathNodeType.Port("in",PathNodeType.ValueType.FLOW,false)),
            List.of(new PathNodeType.Port("next",PathNodeType.ValueType.FLOW,false))),FIELDS,
            "srps.wait_trigger_node.text_8","srps.wait_trigger_node.text_7",Category.OPERATOR, DETAILS);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        context.defer(node,input,parameters(node)*20);return null;
    }
    @Override public String presetLabel(PathAbilityDesign.Node node) {return Texts.format("srps.unit.seconds", parameters(node));}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("wait-seconds",1,5,1,n -> parameters(n),
            (n,value) -> configure(n,Math.round(value)),new float[]{1,2,3,4,5},new String[]{Texts.format("srps.unit.seconds", 1),Texts.format("srps.unit.seconds", 2),Texts.format("srps.unit.seconds", 3),Texts.format("srps.unit.seconds", 4),Texts.format("srps.unit.seconds", 5)}));
    }
}
