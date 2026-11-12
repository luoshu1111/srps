package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;

// 延后传递触发，并在恢复前锁住源接口一秒。
public final class WaitTriggerNode extends PathGraphNode<Integer> {
    private static final MapCodec<Integer> FIELDS=Codec.intRange(1,5).fieldOf("seconds");
    public WaitTriggerNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:wait_trigger"),PathNodeType.Role.MODIFIER,FIELDS.codec(),1,
            List.of(new PathNodeType.Port("in",PathNodeType.ValueType.FLOW,false)),
            List.of(new PathNodeType.Port("next",PathNodeType.ValueType.FLOW,false))),FIELDS,
            "等待触发","等待后传递触发",Category.OPERATOR);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        context.defer(node,input,parameters(node)*20);return null;
    }
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("等待结束后，源触发器停用1秒");}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameters(node)+"秒";}
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("wait-seconds",1,5,1,n -> parameters(n),
            (n,value) -> configure(n,Math.round(value)),new float[]{1,2,3,4,5},new String[]{"1秒","2秒","3秒","4秒","5秒"}));
    }
}
