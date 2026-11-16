package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

public final class CrystalShapeNode extends PathGraphNode<Boolean> {
    private static final MapCodec<Boolean> FIELDS=Codec.BOOL.optionalFieldOf("shell",false);
    public CrystalShapeNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:crystal_shape"),PathNodeType.Role.REGISTRAR,FIELDS.codec(),false,
            List.of(new PathNodeType.Port("direction",PathNodeType.ValueType.VECTOR,true)),
            List.of(new PathNodeType.Port("shape",PathNodeType.ValueType.SHAPE,false)),SrpsPaths.PRESERVATION),FIELDS,
            "srps.node.crystal_shape.name","srps.node.crystal_shape.summary",Category.TARGET);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.shape=true;}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var vector=input.hasDirection()?input.motionDirection().resolve(context.player().position()):context.player().getLookAngle();
        var facing=Math.abs(vector.x)>Math.abs(vector.z)?(vector.x<0?Direction.WEST:Direction.EAST):(vector.z<0?Direction.NORTH:Direction.SOUTH);
        return input.withShape(new PathShapeParameter(parameters(node)?PathShapeParameter.Form.SHELL:PathShapeParameter.Form.WALL,facing));
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.direction",flow.direction,true));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.shape");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.direction");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.shape");}
    @Override public String parameterText(PathAbilityDesign.Node node) {return parameters(node)?"srps.shape.shell":"srps.shape.wall";}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(List.of(new Option("wall","srps.shape.wall",n -> !parameters(n),n -> configure(n,false)),
            new Option("shell","srps.shape.shell",this::parameters,n -> configure(n,true)))));
    }
    @Override public ResourceLocation icon() {return ResourceLocation.parse("srps:textures/ui/ability_nodes/block_range.png");}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("srps.node.crystal_shape.usage","srps.node.crystal_shape.example");}
}
