package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Set;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;

// 暂时关闭目标碰撞，保留承托并向后传递实体。
public final class IgnoreCollisionNode extends PathGraphNode<Unit> {
    private static final MapCodec<Unit> FIELDS=MapCodec.unit(Unit.INSTANCE);
    public IgnoreCollisionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:ignore_collision"),PathNodeType.Role.RESULT,FIELDS.codec(),Unit.INSTANCE,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true),new PathNodeType.Port("duration",PathNodeType.ValueType.NUMBER,true)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),SrpsPaths.TRAILBLAZE),FIELDS,
            "无视碰撞","穿过方块与实体，仍受承托",Category.ACTION);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        flow.target=node.kind();
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var targets=PhasingEntities.apply(context.player(),input.targets().isEmpty()?List.of(context.player()):input.targets(),input.value()==null?1:input.value(),context.path());
        return targets.isEmpty()?null:input.withTargets(targets);
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("触发",connected,false),new Requirement("任何生物",flow.target!=null,true),new Requirement("数字",flow.value,true));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("任何生物");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("任何生物") || parameter.equals("数字") || parameter.equals("实际效果数字");
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("任何生物");}
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of(SrpsPaths.TRAILBLAZE);}
    @Override public boolean configurable() {return false;}
    @Override public PathAbilityDesign.Kind initialTarget() {return net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.SELF;}
    @Override public int defaultCost() {return 4;}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("未提供实体时作用于自己","数字为持续秒数，默认1秒","不可穿过基岩、屏障等不可破坏方块","仅免疫墙内窒息与实体挤压伤害","保留重力，不提供透视","传递生效实体");
    }
}
