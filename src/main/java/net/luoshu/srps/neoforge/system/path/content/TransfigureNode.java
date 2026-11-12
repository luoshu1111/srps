package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;

// 将合法方块暂时转为下落实体，并传给后续动作。
public final class TransfigureNode extends PathGraphNode<Unit> {
    private static final MapCodec<Unit> FIELDS=MapCodec.unit(Unit.INSTANCE);
    public TransfigureNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:transfigure"),PathNodeType.Role.RESULT,FIELDS.codec(),Unit.INSTANCE,
            List.of(new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false),new PathNodeType.Port("duration",PathNodeType.ValueType.NUMBER,true)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false))),FIELDS,"幻化","将方块暂时变为下落方块",Category.ACTION);
    }
    private static boolean hasBlock(PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        return flow.block || trigger.outputs().stream().anyMatch(p -> p.type()==PathNodeType.ValueType.BLOCK);
    }
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(!hasBlock(flow,trigger))throw new IllegalArgumentException("幻化需要方块");
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.target=node.kind();}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(input.block()==null)return null;
        var entity=TransfiguredBlocks.create(context.player(),input.block().pos(),input.value()==null?1:input.value());
        if(entity==null)return null;
        context.state().status("幻化已生效");
        return input.withTargets(List.of(entity)).withFilters(0);
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("触发",connected,false),new Requirement("方块",connected && hasBlock(flow,trigger),false),new Requirement("数字",flow.value,true));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("任何生物");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("方块") || parameter.equals("数字") || parameter.equals("实际效果数字");
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("任何生物");}
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return !flow.block && parameter.type()==PathNodeType.ValueType.BLOCK;
    }
    @Override public boolean configurable() {return false;}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("数字为持续秒数，默认1秒","传递生成的下落方块实体，不掉落物品","保留方块实体数据，还原时恢复","到期尝试原地及相邻6格放置，失败则消失","不可破坏或受保护的方块无法幻化");
    }
}
