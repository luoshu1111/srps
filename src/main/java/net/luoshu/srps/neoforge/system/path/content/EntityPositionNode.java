package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Optional;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;

// 将可选目标的位置写入分支，缺省读取自身。
public final class EntityPositionNode extends PathGraphNode<Boolean> {
    private static final MapCodec<Boolean> FIELDS=Codec.BOOL.optionalFieldOf("self",false);
    public EntityPositionNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:entity_position"),PathNodeType.Role.REGISTRAR,FIELDS.codec(),false,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true)),
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false))),FIELDS,
            "获取任何生物位置","读取目标位置，未选择时取自己",Category.TARGET);
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.position=true;}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var target=parameters(node) || input.targets().isEmpty()?context.player():input.targets().getFirst();
        if(!target.isAlive() || target.level()!=context.player().level())return null;
        return input.withPosition(new PathPositionParameter(target.position(),Optional.of(target)));
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("触发",connected,false),new Requirement("任何生物",flow.target!=null,true));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("位置");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("任何生物") && !parameters(node);}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("位置");}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("多个目标时取第一个");}
    @Override public String parameterText(PathAbilityDesign.Node node) {return parameters(node)?"自身":"目标优先";}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(List.of(new Option("target","目标优先",n -> !parameters(n),n -> configure(n,false)),
            new Option("self","自身",this::parameters,n -> configure(n,true)))));
    }
}
