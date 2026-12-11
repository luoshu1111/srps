package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.world.entity.*;
import net.luoshu.srps.neoforge.system.path.destruction.Ravage;
import net.minecraft.util.Unit;

public final class AssimilateNode extends DestructionNode<Unit> {
    public AssimilateNode() {
        super("assimilate",MapCodec.unit(Unit.INSTANCE),Unit.INSTANCE,PathNodeType.Role.RESULT,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false),new PathNodeType.Port("ravage",PathNodeType.ValueType.PATH_PARAMETER,false)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),Category.ACTION);
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var affected=context.optionalTargets(input,null).stream().distinct().filter(target -> target instanceof Mob mob
            && Ravage.assimilate(context.player(),mob,input.hits())).toList();
        return affected.isEmpty()?null:input.withTargets(affected);
    }
    @Override public int defaultCost() {return 4;}
}
