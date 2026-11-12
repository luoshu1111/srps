package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.function.Predicate;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

// 围绕输入位置逐个输出球形范围内的方块，保留范围中心。
public final class BlockRangeNode extends PathGraphNode<Double> {
    private static final Codec<Double> RADIUS=Codec.doubleRange(.01,8).validate(value -> Double.isFinite(value)
        ?DataResult.success(value):DataResult.error(() -> "范围半径无效"));
    private static final MapCodec<Double> FIELDS=RADIUS.fieldOf("radius");
    public BlockRangeNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:block_range"),PathNodeType.Role.REGISTRAR,FIELDS.codec(),3.0,
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false)),
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false),new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false))),
            FIELDS,"范围选择方块","选取给定位置周围的所有方块",Category.TARGET);
    }
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(!flow.position && !trigger.hasPosition())throw new IllegalArgumentException("范围选择方块需要位置");
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.position=true;flow.block=true;}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        throw new IllegalArgumentException("范围方块须逐个执行");
    }
    @Override public Iterable<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var level=context.player().level();
        return select(input,parameters(node),pos -> level.isInWorldBounds(pos) && level.hasChunkAt(pos));
    }
    public static Iterable<PathAbilityExecution.Frame> select(PathAbilityExecution.Frame input,double radius,Predicate<BlockPos> available) {
        if(!Double.isFinite(radius) || radius<.01 || radius>8)throw new IllegalArgumentException("范围半径必须为0.01至8格");
        if(input.position()==null)return List.of();
        var position=input.position();var center=position.pos();
        var min=BlockPos.containing(center.x-radius,center.y-radius,center.z-radius);
        var max=BlockPos.containing(center.x+radius,center.y+radius,center.z+radius);
        return () -> BlockPos.betweenClosedStream(min,max)
            .filter(pos -> Vec3.atCenterOf(pos).distanceToSqr(center)<=radius*radius && available.test(pos))
            .map(pos -> input.withBlock(new PathBlockParameter(pos,position.owner())).withPosition(position)).iterator();
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("触发",connected,false),new Requirement("位置",connected && (flow.position || trigger.hasPosition()),false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("位置","方块");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("位置");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("方块");}
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return !flow.position && parameter.type()==PathNodeType.ValueType.POSITION;
    }
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public int defaultCost() {return 3;}
    @Override public double cost(PathAbilityDesign.Node node) {return Math.round(3*Math.max(.5,parameters(node)/3)*100)/100.0;}
    @Override public String parameterText(PathAbilityDesign.Node node) {return "范围半径 "+PathAbilityDesign.Node.number(parameters(node))+"格";}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("按方块中心距选取球形范围，包含空气","逐个传递方块，位置保持为范围中心","跳过未加载和世界高度外的位置");
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("block-range-radius",.01f,8,.01f,this::parameters,
            (n,value) -> configure(n,Math.round(value*100)/100.0),new float[]{.01f,1,3,5,8},new String[]{"0.01格","1格","3格","5格","8格"}));
    }
}
