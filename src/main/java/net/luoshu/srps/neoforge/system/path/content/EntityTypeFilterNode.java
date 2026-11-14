package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class EntityTypeFilterNode extends PathGraphNode<Integer> {
    private static final MapCodec<Integer> FIELDS=Codec.intRange(0,2).optionalFieldOf("entity_type",0);
    private static final List<String> LABELS=List.of("srps.entity_type_filter_node.text_9","srps.entity_type_filter_node.text_8","srps.entity_type_filter_node.text_7");
    public EntityTypeFilterNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:entity_type_filter"),PathNodeType.Role.MODIFIER,FIELDS.codec(),0,
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false))),FIELDS,"srps.entity_type_filter_node.text_6","srps.entity_type_filter_node.text_5",Category.TARGET);
    }
    public static boolean matches(Entity entity,int type) {
        return switch(type) {case 0 -> entity instanceof Player;case 1 -> entity instanceof LivingEntity && !(entity instanceof Player);
            case 2 -> !(entity instanceof LivingEntity);default -> throw Texts.error("srps.entity_type_filter_node.text_4");};
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {
        if(flow.target==null)throw Texts.error("srps.entity_type_filter_node.text_3");
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        var targets=input.targets().stream().filter(entity -> matches(entity,parameters(node))).toList();
        return targets.isEmpty()?null:input.withTargets(targets);
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.entities",flow.target!=null,false));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.entities");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {return super.consumes(node,parameter) || parameter.equals("srps.parameter.entities");}
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.entities");}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.node.entity_type_filter.usage","srps.node.entity_type_filter.example");
    }
    @Override public String parameterText(PathAbilityDesign.Node node) {return LABELS.get(parameters(node));}
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(IntStream.range(0,3).mapToObj(i -> new Option("type-"+i,LABELS.get(i),n -> parameters(n)==i,n -> configure(n,i))).toList()));
    }
}
