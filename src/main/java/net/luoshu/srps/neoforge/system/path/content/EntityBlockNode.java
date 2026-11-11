package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.MapCodec;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

// 按实体逐个取得相对方块，为每个目标生成独立下游上下文。
public final class EntityBlockNode extends PathGraphNode<EntityBlockNode.Mode> {
    public enum Mode implements StringRepresentable {
        BELOW("below","脚下"),ABOVE("above","头顶"),LOOK("look","看向"),FRONT("front","前方"),BACK("back","后方"),LEFT("left","左方"),RIGHT("right","右方");
        private final String id,label;
        Mode(String id,String label) {this.id=id;this.label=label;}
        @Override public String getSerializedName() {return id;}
    }
    private static final MapCodec<Mode> FIELDS=StringRepresentable.fromEnum(Mode::values).optionalFieldOf("side",Mode.BELOW);
    public EntityBlockNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:entity_block"),PathNodeType.Role.REGISTRAR,FIELDS.codec(),Mode.BELOW,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,true)),
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.POSITION,false),new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false))),
            FIELDS,"获取任何生物的方块","逐个获取目标附近的方块，未选择时取自己",Category.TARGET);
    }
    public static BlockPos resolve(Entity target,Mode mode) {
        var box=target.getBoundingBox();
        if(mode==Mode.LOOK) {
            var hit=target.pick(5,1,false);
            return hit.getType()==HitResult.Type.BLOCK?((BlockHitResult)hit).getBlockPos():null;
        }
        if(mode==Mode.BELOW)return BlockPos.containing(target.getX(),box.minY-.001,target.getZ());
        if(mode==Mode.ABOVE)return BlockPos.containing(target.getX(),Math.ceil(box.maxY),target.getZ());
        Direction front=target.getDirection();
        Direction direction=switch(mode) {case FRONT -> front;case BACK -> front.getOpposite();case LEFT -> front.getCounterClockWise();case RIGHT -> front.getClockWise();default -> throw new IllegalArgumentException("方块方向无效");};
        return BlockPos.containing(direction==Direction.EAST?Math.ceil(box.maxX):direction==Direction.WEST?Math.floor(box.minX)-1:target.getX(),
            box.minY,direction==Direction.SOUTH?Math.ceil(box.maxZ):direction==Direction.NORTH?Math.floor(box.minZ)-1:target.getZ());
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(flow.target==null)flow.target=net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.SELF;
        flow.position=true;flow.block=true;
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(input.targets().size()>1)throw new IllegalArgumentException("多个目标须逐个执行");
        var target=input.targets().isEmpty()?context.player():input.targets().getFirst();
        if(!target.isAlive() || target.level()!=context.player().level())return null;
        var pos=resolve(target,parameters(node));
        if(pos==null || !target.level().isInWorldBounds(pos) || !target.level().hasChunkAt(pos))return null;
        return input.withTargets(List.of(target)).withBlock(new PathBlockParameter(pos,Optional.of(target)));
    }
    @Override public Iterable<PathAbilityExecution.Frame> executeFrames(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(input.targets().isEmpty())return super.executeFrames(context,node,input);
        return () -> input.targets().stream().map(target -> execute(context,node,input.withTargets(List.of(target)))).filter(java.util.Objects::nonNull).iterator();
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("触发",connected,false),new Requirement("任何生物",flow.target!=null,true));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("位置","方块");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("任何生物");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("位置") || parameter.equals("方块");}
    @Override public String parameterText(PathAbilityDesign.Node node) {return parameters(node).label;}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("每个目标分别执行下游，保留对应目标","前后左右随目标朝向变化","看向取视线5格内方块，未命中跳过");
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(Arrays.stream(Mode.values()).map(mode -> new Option("side-"+mode.id,mode.label,n -> parameters(n)==mode,n -> configure(n,mode))).toList()));
    }
}
