package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// 按玩家、非玩家生物或普通实体筛选上游目标。
public final class EntityTypeFilterNode extends PathGraphNode<Integer> {
    private static final MapCodec<Integer> FIELDS=Codec.intRange(0,2).optionalFieldOf("entity_type",0);
    private static final List<String> LABELS=List.of("玩家","生物","普通实体");
    public EntityTypeFilterNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:entity_type_filter"),PathNodeType.Role.MODIFIER,FIELDS.codec(),0,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false))),FIELDS,"筛选生物","按类型保留任何生物",Category.TARGET);
    }
    public static boolean matches(Entity entity,int type) {
        return switch(type) {case 0 -> entity instanceof Player;case 1 -> entity instanceof LivingEntity && !(entity instanceof Player);
            case 2 -> !(entity instanceof LivingEntity);default -> throw new IllegalArgumentException("生物类型无效");};
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(flow.target==null)throw new IllegalArgumentException("筛选前先选择任何生物");
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var targets=input.targets().stream().filter(entity -> matches(entity,parameters(node))).toList();
        return targets.isEmpty()?null:input.withTargets(targets);
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("触发",connected,false),new Requirement("任何生物",flow.target!=null,false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("任何生物");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("任何生物");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("任何生物");}
    @Override public List<String> details(PathAbilityDesign.Node node) {return List.of("生物不含玩家，普通实体不含活体生物","筛选为空时停止分支");}
    @Override public String parameterText(PathAbilityDesign.Node node) {return LABELS.get(parameters(node));}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(IntStream.range(0,3).mapToObj(i -> new Option("type-"+i,LABELS.get(i),n -> parameters(n)==i,n -> configure(n,i))).toList()));
    }
}
