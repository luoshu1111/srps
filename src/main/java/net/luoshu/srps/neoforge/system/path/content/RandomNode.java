package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.network.chat.Component;
import com.mojang.serialization.*;
import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

public final class RandomNode extends PathGraphNode<Boolean> {
    private static final MapCodec<Boolean> FIELDS=Codec.BOOL.optionalFieldOf("direction",false);
    private final boolean integer;

    public RandomNode(boolean integer) {
        super(new PathNodeType<>(ResourceLocation.parse(integer?"srps:random_integer":"srps:random_decimal"),PathNodeType.Role.REGISTRAR,
            FIELDS.codec(),false,List.of(new PathNodeType.Port("in",PathNodeType.ValueType.FLOW,false)),
            List.of(new PathNodeType.Port("number",PathNodeType.ValueType.NUMBER,true),new PathNodeType.Port("direction",PathNodeType.ValueType.VECTOR,true)),
            integer?SrpsPaths.ELATION:null),FIELDS,
            integer?"srps.node.random_integer.name":"srps.node.random_decimal.name",
            integer?"srps.node.random_integer.summary":"srps.node.random_decimal.summary",Category.NUMBER);
        this.integer=integer;
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(parameters(node)) {flow.direction=true;flow.positionalDirection=false;}
        else {flow.value=true;flow.stores=0;}
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        return sample(context.player().getRandom(),node,input);
    }
    public PathAbilityExecution.Frame sample(RandomSource random,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(!parameters(node))return input.withValue(integer?(double)(random.nextInt(5)+1):random.nextDouble()).withCharge(null);
        double y=random.nextDouble()*2-1,angle=random.nextDouble()*Math.PI*2,radius=Math.sqrt(1-y*y);
        return input.withDirection(new Vec3(radius*Math.cos(angle),y,radius*Math.sin(angle)));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {
        return List.of(parameters(node)?"srps.parameter.direction":"srps.parameter.number");
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {
        return parameters(node)?parameter.equals("srps.parameter.direction"):
            parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");
    }
    @Override public int defaultCost() {return 2;}
    @Override public String summary(PathAbilityDesign.Node node) {return parameters(node)?"srps.node.random.direction_summary":description();}
    @Override public String presetLabel(PathAbilityDesign.Node node) {return parameters(node)?"srps.parameter.direction":"srps.parameter.number";}
    @Override public List<Component> details(PathAbilityDesign.Node node) {
        return NodeExamples.details("srps.node.random.usage", parameters(node)
            ? Texts.component("srps.node.random.direction_example")
            : Texts.component("srps.node.random.roll_example", integer ? "3" : "0.25", integer ? "5" : "0.8"));
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(List.of(
            new Option("random-number-"+node.id(),"srps.parameter.number",n -> !parameters(n),n -> configure(n,false)),
            new Option("random-direction-"+node.id(),"srps.parameter.direction",this::parameters,n -> configure(n,true)))));
    }
}
