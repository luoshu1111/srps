package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;

public final class CurrentErosionNode extends PathGraphNode<Unit> {
    private static final MapCodec<Unit> FIELDS=MapCodec.unit(Unit.INSTANCE);
    public CurrentErosionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:current_erosion"),PathNodeType.Role.REGISTRAR,FIELDS.codec(),Unit.INSTANCE,List.of(),
            List.of(new PathNodeType.Port("amount",PathNodeType.ValueType.NUMBER,false)),SrpsPaths.ABUNDANCE),FIELDS,
            "srps.current_erosion_node.text_4","srps.current_erosion_node.text_3",Category.NUMBER);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.value=true;flow.stores=0;}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        return input.withValue(AbundanceErosion.syncLevel(context.player()).points()*.1).withCharge(null);
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.number");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");}
    @Override public boolean configurable() {return false;}
    @Override public int defaultCost() {return 2;}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.node.current_erosion.usage","srps.node.current_erosion.example");
    }
}
