package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Set;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;

public final class IgnoreCollisionNode extends PathGraphNode<Unit> {
    private static final MapCodec<Unit> FIELDS=MapCodec.unit(Unit.INSTANCE);
    public IgnoreCollisionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:ignore_collision"),PathNodeType.Role.RESULT,FIELDS.codec(),Unit.INSTANCE,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true),new PathNodeType.Port("duration",PathNodeType.ValueType.NUMBER,true)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),SrpsPaths.TRAILBLAZE),FIELDS,
            "srps.ignore_collision_node.text_8","srps.ignore_collision_node.text_7",Category.ACTION);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        flow.target=node.kind();
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var targets=PhasingEntities.apply(context.player(),input.targets().isEmpty()?List.of(context.player()):input.targets(),input.value()==null?1:input.value(),context.path());
        return targets.isEmpty()?null:input.withTargets(targets);
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.entities",flow.target!=null,true),new Requirement("srps.parameter.number",flow.value,true));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.entities");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities") || parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.entities");}
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of(SrpsPaths.TRAILBLAZE);}
    @Override public boolean configurable() {return false;}
    @Override public PathAbilityDesign.Kind initialTarget() {return net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.SELF;}
    @Override public int defaultCost() {return 4;}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.ignore_collision_node.text_6","srps.ignore_collision_node.text_5","srps.ignore_collision_node.text_4","srps.ignore_collision_node.text_3","srps.ignore_collision_node.text_2","srps.ignore_collision_node.text_1");
    }
}
