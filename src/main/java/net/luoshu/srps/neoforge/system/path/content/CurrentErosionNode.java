package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;

// 读取玩家当前累计侵蚀的十分之一，作为后续节点的数字参数。
public final class CurrentErosionNode extends PathGraphNode<Unit> {
    private static final MapCodec<Unit> FIELDS=MapCodec.unit(Unit.INSTANCE);
    public CurrentErosionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:current_erosion"),PathNodeType.Role.REGISTRAR,FIELDS.codec(),Unit.INSTANCE,List.of(),
            List.of(new PathNodeType.Port("amount",PathNodeType.ValueType.NUMBER,false)),SrpsPaths.ABUNDANCE),FIELDS,
            "获取10%当前侵蚀","输出自身当前侵蚀的10%",Category.NUMBER);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.value=true;flow.stores=0;}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        return input.withValue(AbundanceErosion.syncLevel(context.player()).points()*.1).withCharge(null);
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("数字");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("数字") || parameter.equals("实际效果数字");}
    @Override public boolean configurable() {return false;}
    @Override public int defaultCost() {return 2;}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("读取自身累计侵蚀，包含等级底值","侵蚀380点时输出38，不扣除侵蚀");}
}
