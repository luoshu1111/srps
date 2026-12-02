package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.MapCodec;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.*;

public final class EntityBlockNode extends PathGraphNode<EntityBlockNode.Mode> {
    private static final List<Component> DETAILS = NodeExamples.details("srps.node.entity_block.usage",
        NodeExamples.chain(
            NodeExamples.setting("srps.entity_block_node.text_7", "srps.entity_block_node.text_14"),
            Texts.component("srps.transfigure_node.text_8")));

    public enum Mode implements StringRepresentable {
        BELOW("below","srps.entity_block_node.text_14"),ABOVE("above","srps.entity_block_node.text_13"),LOOK("look","srps.entity_block_node.text_12"),FRONT("front","srps.entity_block_node.text_11"),BACK("back","srps.entity_block_node.text_10"),LEFT("left","srps.entity_block_node.text_9"),RIGHT("right","srps.entity_block_node.text_8"),
        FRONT_BELOW("front_below","srps.node.entity_block.front_below");
        private final String id,label;
        Mode(String id,String label) {this.id=id;this.label=label;}
        @Override public String getSerializedName() {return id;}
    }
    private static final MapCodec<Mode> FIELDS=StringRepresentable.fromEnum(Mode::values).optionalFieldOf("side",Mode.BELOW);
    public EntityBlockNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:entity_block"),PathNodeType.Role.REGISTRAR,FIELDS.codec(),Mode.BELOW,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true)),
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false),new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false))),
            FIELDS,"srps.entity_block_node.text_7","srps.entity_block_node.text_6",Category.TARGET, DETAILS);
    }
    public static BlockPos resolve(Entity target,Mode mode) {
        var box=target.getBoundingBox();
        if(mode==Mode.LOOK) {
            var hit=target.pick(5,1,false);
            return hit.getType()==HitResult.Type.BLOCK?((BlockHitResult)hit).getBlockPos():null;
        }
        if(mode==Mode.BELOW)return BlockPos.containing(target.getX(),box.minY-.001,target.getZ());
        if(mode==Mode.ABOVE)return BlockPos.containing(target.getX(),Math.ceil(box.maxY),target.getZ());
        if(mode==Mode.FRONT_BELOW)return resolve(target,Mode.FRONT).below();
        Direction front=target.getDirection();
        Direction direction=switch(mode) {case FRONT -> front;case BACK -> front.getOpposite();case LEFT -> front.getCounterClockWise();case RIGHT -> front.getClockWise();default -> throw Texts.error("srps.entity_block_node.text_5");};
        return BlockPos.containing(direction==Direction.EAST?Math.ceil(box.maxX):direction==Direction.WEST?Math.floor(box.minX)-1:target.getX(),
            box.minY,direction==Direction.SOUTH?Math.ceil(box.maxZ):direction==Direction.NORTH?Math.floor(box.minZ)-1:target.getZ());
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        flow.captureTarget(node);
        flow.position=true;flow.block=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(input.targets().size()>1)throw Texts.error("srps.entity_block_node.text_4");
        var target=context.targetOrSelf(input);
        if(target==null || !target.isAlive() || target.level()!=context.player().level())return null;
        var pos=resolve(target,parameters(node));
        if(pos==null || !target.level().isInWorldBounds(pos) || !target.level().hasChunkAt(pos))return null;
        return input.withTargets(List.of(target)).withBlock(new PathBlockParameter(pos,Optional.of(target)));
    }
    @Override public Iterable<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(input.targets().isEmpty())return super.executeFrames(context,node,input);
        return () -> input.targets().stream().map(target -> execute(context,node,input.withTargets(List.of(target)))).filter(Objects::nonNull).iterator();
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),flow.optionalInput(trigger,connected,PathNodeType.ValueType.ENTITY));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.position","srps.parameter.block");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.position") || parameter.equals("srps.parameter.block");}
    @Override public String parameterText(PathAbilityDesign.Node node) {return parameters(node).label;}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(Arrays.stream(Mode.values()).map(mode -> new Option("side-"+mode.id,mode.label,n -> parameters(n)==mode,n -> configure(n,mode))).toList()));
    }
}
