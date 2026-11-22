package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.*;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

public final class BlockRangeNode extends PathGraphNode<Double> {
    private static final Codec<Double> RADIUS=Codec.doubleRange(.01,8).validate(value -> Double.isFinite(value)
        ?DataResult.success(value):DataResult.error(() -> "srps.block_range_node.text_15"));
    private static final MapCodec<Double> FIELDS=RADIUS.fieldOf("radius");
    public BlockRangeNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:block_range"),PathNodeType.Role.REGISTRAR,FIELDS.codec(),3.0,
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false)),
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false),new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false))),
            FIELDS,"srps.block_range_node.text_14","srps.block_range_node.text_13",Category.TARGET);
    }
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(!flow.position && !trigger.hasPosition())throw Texts.error("srps.block_range_node.text_12");
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.position=true;flow.block=true;}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        throw Texts.error("srps.block_range_node.text_11");
    }
    @Override public Iterable<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var level=context.player().level();
        if(input.position()!=null && input.position().dimension().filter(dimension -> !dimension.equals(level.dimension())).isPresent())return List.of();
        return select(input,parameters(node),pos -> level.isInWorldBounds(pos) && level.hasChunkAt(pos));
    }
    public static Iterable<PathAbilityExecution.Frame> select(PathAbilityExecution.Frame input,double radius,Predicate<BlockPos> available) {
        if(!Double.isFinite(radius) || radius<.01 || radius>8)throw Texts.error("srps.block_range_node.text_10");
        if(input.position()==null)return List.of();
        var position=input.position();var center=position.pos();
        var min=BlockPos.containing(center.x-radius,center.y-radius,center.z-radius);
        var max=BlockPos.containing(center.x+radius,center.y+radius,center.z+radius);
        var area = new PathAbilityExecution.Area(center,radius);
        double radiusSquared=radius*radius;
        var extra=position.impactCell().filter(cell -> cell.getCenter().distanceToSqr(center)>radiusSquared);
        return () -> {
            var cells=BlockPos.betweenClosedStream(min,max).filter(pos -> pos.getCenter().distanceToSqr(center)<=radiusSquared);
            if(extra.isPresent())cells=Stream.concat(extra.stream(),cells);
            return cells.filter(available).map(pos -> input.withBlockAt(new PathBlockParameter(pos,position.owner()),position,area)).iterator();
        };
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.position",connected && (flow.position || trigger.hasPosition()),false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.position","srps.parameter.block");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.position");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.block");}
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return !flow.position && parameter.type()==PathNodeType.ValueType.POSITION;
    }
    @Override public double setting(PathAbilityDesign.Node node) {return parameters(node);}
    @Override public int defaultCost() {return 3;}
    @Override public double cost(PathAbilityDesign.Node node) {return Math.round(3*Math.max(.5,parameters(node)/3)*100)/100.0;}
    @Override public String parameterText(PathAbilityDesign.Node node) {return Texts.format("srps.block_range_node.text_9", PathAbilityDesign.Node.number(parameters(node)));}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.node.block_range.usage","srps.node.block_range.example");
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new NumberControl("block-range-radius",.01f,8,.01f,this::parameters,
            (n,value) -> configure(n,Math.round(value*100)/100.0),new float[]{.01f,1,3,5,8},new String[]{Texts.format("srps.unit.blocks", 0.01),Texts.format("srps.unit.blocks", 1),Texts.format("srps.unit.blocks", 3),Texts.format("srps.unit.blocks", 5),Texts.format("srps.unit.blocks", 8)}));
    }
}
