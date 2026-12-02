package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.network.chat.Component;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Predicate;
import net.luoshu.srps.neoforge.entity.misc.HuntArrow;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.abundance.MobErosion;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.monster.Enemy;

public final class PreciseSelectionNode extends EntityFilterNode {
    private static final List<Component> DETAILS = NodeExamples.details("srps.node.precise_selection.usage",
        NodeExamples.chain(
            Texts.component("srps.builtin_node.text_24"),
            NodeExamples.setting("srps.node.precise_selection.name", "srps.node.precise_selection.hunt_arrows"),
            Texts.component("srps.direction_node.text_11"),
            Texts.component("srps.builtin_node.text_22")));

    private static final TagKey<EntityType<?>> NEUTRAL_MOBS = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse("srps:neutral_mobs"));
    private record Filter(String label, Predicate<Entity> matches) {}
    private static final List<Filter> FILTERS = List.of(
        new Filter("srps.node.precise_selection.eroded", e -> e instanceof LivingEntity living && MobErosion.stage(living) > 0),
        new Filter("srps.node.precise_selection.hunt_arrows", HuntArrow.class::isInstance),
        new Filter("srps.node.precise_selection.hostile", e -> e instanceof Mob && !neutral(e) && hostile(e)),
        new Filter("srps.node.precise_selection.neutral", PreciseSelectionNode::neutral),
        new Filter("srps.node.precise_selection.passive", e -> e instanceof Mob && !neutral(e) && !hostile(e)),
        new Filter("srps.node.precise_selection.undead", e -> e.getType().is(EntityTypeTags.UNDEAD)),
        new Filter("srps.node.precise_selection.arthropod", e -> e.getType().is(EntityTypeTags.ARTHROPOD)),
        new Filter("srps.node.precise_selection.aquatic", e -> e.getType().is(EntityTypeTags.AQUATIC)),
        new Filter("srps.node.precise_selection.illager", e -> e.getType().is(EntityTypeTags.ILLAGER))
    );

    public PreciseSelectionNode() {
        super(ResourceLocation.parse("srps:precise_selection"), SrpsPaths.ERUDITION, Codec.intRange(0, FILTERS.size() - 1).optionalFieldOf("filter", 0),
            "srps.node.precise_selection.name", "srps.node.precise_selection.summary",
            FILTERS.stream().map(Filter::label).toList());
    }

    private static boolean neutral(Entity entity) {
        return entity instanceof Mob && (entity instanceof NeutralMob || entity.getType().is(NEUTRAL_MOBS));
    }

    private static boolean hostile(Entity entity) {
        return entity instanceof Enemy || entity instanceof Rabbit rabbit && rabbit.getVariant() == Rabbit.Variant.EVIL;
    }

    @Override protected boolean retains(Entity entity, int selection) {
        return FILTERS.get(selection).matches().test(entity);
    }

    @Override public List<Component> details(PathAbilityDesign.Node node) {
        return DETAILS;
    }
}
