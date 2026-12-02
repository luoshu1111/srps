package net.luoshu.srps.neoforge.system.path.content;

import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.*;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;

public final class EntityTypeFilterNode extends EntityFilterNode {
    private static final List<Component> DETAILS = NodeExamples.details("srps.node.entity_type_filter.usage",
        NodeExamples.chain(
            Texts.component("srps.builtin_node.text_24"),
            NodeExamples.setting("srps.entity_type_filter_node.text_6", "srps.entity_type_filter_node.text_9"),
            Texts.component("srps.builtin_node.text_27")));

    private static final MapCodec<Integer> FIELDS=Codec.intRange(0,2).optionalFieldOf("entity_type",0);
    private static final List<String> LABELS=List.of("srps.entity_type_filter_node.text_9","srps.entity_type_filter_node.text_8","srps.entity_type_filter_node.text_7");
    public EntityTypeFilterNode() {
        super(ResourceLocation.parse("srps:entity_type_filter"),null,FIELDS,"srps.entity_type_filter_node.text_6","srps.entity_type_filter_node.text_5",LABELS);
    }
    public static boolean matches(Entity entity,int type) {
        return switch(type) {case 0 -> entity instanceof Player;case 1 -> entity instanceof LivingEntity && !(entity instanceof Player);
            case 2 -> !(entity instanceof LivingEntity);default -> throw Texts.error("srps.entity_type_filter_node.text_4");};
    }
    @Override protected boolean retains(Entity entity,int selection) {return matches(entity,selection);}
    @Override public List<Component> details(PathAbilityDesign.Node node) {
        return DETAILS;
    }
}
