package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;

public final class ExNihiloNode extends PathGraphNode<Unit> {
    private static final MapCodec<Unit> FIELDS=MapCodec.unit(Unit.INSTANCE);
    public ExNihiloNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:ex_nihilo"),PathNodeType.Role.MODIFIER,FIELDS.codec(),Unit.INSTANCE,
            List.of(new PathNodeType.Port("trigger",PathNodeType.ValueType.FLOW,false)),
            List.of(new PathNodeType.Port("erosion",PathNodeType.ValueType.PATH_PARAMETER,false)),SrpsPaths.ERUDITION),FIELDS,
            "srps.srps_paths.text_105","srps.ex_nihilo_node.text_3",Category.OPERATOR);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        return input;
    }
    @Override public List<PathDefinition.Parameter> providedPathParameters(PathAbilityDesign.Node node) {return List.of(SrpsPaths.EROSION);}
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.erosion");}
    @Override public boolean configurable() {return false;}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.node.ex_nihilo.usage","srps.node.ex_nihilo.example");
    }
}
